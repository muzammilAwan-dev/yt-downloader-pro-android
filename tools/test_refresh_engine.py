"""Tests for tools/refresh-engine.py with a fake download. No network."""
import hashlib
import importlib.util
import io
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

SPEC = importlib.util.spec_from_file_location("refresh_engine", Path(__file__).with_name("refresh-engine.py"))
refresh = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(refresh)

KOTLIN = '''object X {
        const val ASSET = "engine/yt-dlp-2026.10.26"
        const val VERSION = "2026.10.26"
        const val EJS_VERSION = "0.8.0"
        const val BYTES = 3_073_072L
        const val SHA256 = "e51e69e89489f199530f13d32a4342da3ddb2cf34842f364603a066db05afbf3"
}
'''


def make_zip(version="2026.11.05", extra=None, py="x = 1\n", count=3):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        archive.writestr("__main__.py", py)
        archive.writestr("yt_dlp/version.py", f"__version__ = '{version}'\n")
        archive.writestr("yt_dlp_ejs/_version.py", "__version__ = version = '0.9.1'\n")
        for i in range(count):
            archive.writestr(f"yt_dlp/mod{i}.py", "y = 2\n")
        for name, data in (extra or {}).items():
            archive.writestr(name, data)
    return buffer.getvalue()


class RefreshEngineTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.repo = Path(self._tmp.name)
        (self.repo / refresh.ENGINE_KT).parent.mkdir(parents=True)
        (self.repo / refresh.ENGINE_KT).write_text(KOTLIN)
        (self.repo / refresh.ASSET_DIR).mkdir(parents=True)
        (self.repo / refresh.ASSET_DIR / "yt-dlp-2026.10.26").write_bytes(b"old")

    def tearDown(self):
        self._tmp.cleanup()

    def run_tool(self, files, *flags):
        def fake(url):
            for suffix, data in files.items():
                if url.endswith("/" + suffix):
                    if isinstance(data, Exception):
                        raise data
                    return data
            raise OSError("404 " + url)

        return refresh.main(["--repo", str(self.repo), "--min-py-files", "3", *flags], fetch_fn=fake)

    def snapshot(self):
        return {str(p.relative_to(self.repo)): p.read_bytes() for p in self.repo.rglob("*") if p.is_file()}

    @staticmethod
    def sums(data, name="yt-dlp"):
        return f"{hashlib.sha256(data).hexdigest()}  {name}\n".encode()

    def good(self, version="2026.11.05"):
        data = make_zip(version)
        return data, {"yt-dlp": data, "SHA2-256SUMS": self.sums(data)}

    def assert_refused(self, code, before):
        self.assertEqual(2, code)
        self.assertEqual(before, self.snapshot(), "a refused run must not change any file")

    def test_happy_path_replaces_asset_and_pins(self):
        data, files = self.good()
        self.assertEqual(0, self.run_tool(files, "--version", "2026.11.05"))
        kotlin = (self.repo / refresh.ENGINE_KT).read_text()
        self.assertIn('const val ASSET = "engine/yt-dlp-2026.11.05"', kotlin)
        self.assertIn('const val VERSION = "2026.11.05"', kotlin)
        self.assertIn('const val EJS_VERSION = "0.9.1"', kotlin)
        self.assertIn(f'const val SHA256 = "{hashlib.sha256(data).hexdigest()}"', kotlin)
        self.assertIn(f"const val BYTES = {len(data):,}L".replace(",", "_"), kotlin)
        self.assertEqual(data, (self.repo / refresh.ASSET_DIR / "yt-dlp-2026.11.05").read_bytes())
        self.assertFalse((self.repo / refresh.ASSET_DIR / "yt-dlp-2026.10.26").exists())

    def test_dry_run_changes_nothing(self):
        before = self.snapshot()
        self.assertEqual(0, self.run_tool(self.good()[1], "--version", "2026.11.05", "--dry-run"))
        self.assertEqual(before, self.snapshot())

    def test_missing_checksum_file_fails_closed(self):
        before = self.snapshot()
        data = make_zip()
        for failure in (OSError("404"), b"", b"\n"):
            code = self.run_tool({"yt-dlp": data, "SHA2-256SUMS": failure}, "--version", "2026.11.05")
            self.assert_refused(code, before)

    def test_checksum_file_without_yt_dlp_entry_fails_closed(self):
        before = self.snapshot()
        data = make_zip()
        files = {"yt-dlp": data, "SHA2-256SUMS": self.sums(data, name="yt-dlp_linux")}
        self.assert_refused(self.run_tool(files, "--version", "2026.11.05"), before)

    def test_checksum_mismatch_fails_closed(self):
        before = self.snapshot()
        data = make_zip()
        files = {"yt-dlp": data + b"x", "SHA2-256SUMS": self.sums(data)}
        self.assert_refused(self.run_tool(files, "--version", "2026.11.05"), before)

    def test_inner_version_must_match_the_tag(self):
        before = self.snapshot()
        data = make_zip(version="2026.10.01")
        files = {"yt-dlp": data, "SHA2-256SUMS": self.sums(data)}
        self.assert_refused(self.run_tool(files, "--version", "2026.11.05"), before)

    def test_native_binary_in_zipapp_is_refused(self):
        before = self.snapshot()
        data = make_zip(extra={"lib/evil.so": b"\x7fELF"})
        files = {"yt-dlp": data, "SHA2-256SUMS": self.sums(data)}
        self.assert_refused(self.run_tool(files, "--version", "2026.11.05"), before)

    def test_syntax_error_and_too_few_sources_are_refused(self):
        before = self.snapshot()
        bad = make_zip(py="def broken(:\n")
        self.assert_refused(self.run_tool({"yt-dlp": bad, "SHA2-256SUMS": self.sums(bad)}, "--version", "2026.11.05"), before)
        few = make_zip(count=0)
        files = {"yt-dlp": few, "SHA2-256SUMS": self.sums(few)}
        self.assertEqual(2, self.run_tool(files, "--version", "2026.11.05", "--min-py-files", "50"))
        self.assertEqual(before, self.snapshot())

    def test_same_version_is_a_no_op_and_downgrade_is_refused(self):
        before = self.snapshot()
        self.assertEqual(0, self.run_tool({}, "--version", "2026.10.26"))
        self.assertEqual(before, self.snapshot())
        self.assert_refused(self.run_tool(self.good("2026.09.01")[1], "--version", "2026.09.01"), before)

    def test_only_stable_versions_are_accepted(self):
        before = self.snapshot()
        self.assert_refused(self.run_tool({}, "--version", "2026.11.05.123456"), before)
        self.assert_refused(self.run_tool({}, "--version", "nightly"), before)

    def test_latest_resolves_from_the_release_api_and_rejects_odd_tags(self):
        data, files = self.good("2026.11.05")
        files["releases/latest"] = b'{"tag_name": "2026.11.05"}'
        self.assertEqual(0, self.run_tool(files, "--dry-run"))
        before = self.snapshot()
        files["releases/latest"] = b'{"tag_name": "nightly-1"}'
        self.assert_refused(self.run_tool(files, "--dry-run"), before)

    def test_signature_flag_needs_gpg_and_refuses_without_it(self):
        before = self.snapshot()
        data, files = self.good()
        files.update({"SHA2-256SUMS.sig": b"sig", "public.key": b"key"})
        with mock.patch.object(refresh.shutil, "which", return_value=None):
            self.assert_refused(self.run_tool(files, "--version", "2026.11.05", "--verify-signature"), before)

    def test_only_allowlisted_hosts_are_fetched(self):
        with self.assertRaises(refresh.RefreshError):
            refresh.fetch("http://github.com/yt-dlp/yt-dlp/releases/download/x/yt-dlp")
        with self.assertRaises(refresh.RefreshError):
            refresh.fetch("https://example.com/yt-dlp")

    def test_pins_in_the_real_repo_are_readable(self):
        real = Path(__file__).resolve().parents[1] / refresh.ENGINE_KT
        pins = refresh.read_pins(real.read_text(encoding="utf-8"))
        self.assertEqual("engine/yt-dlp-" + pins["VERSION"], pins["ASSET"])


if __name__ == "__main__":
    unittest.main()
