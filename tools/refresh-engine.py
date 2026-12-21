#!/usr/bin/env python3
"""Refresh the yt-dlp engine bundled in the APK (slice P2-3). Standard library only.

    python3 tools/refresh-engine.py                    # newest stable release, writes into the repo
    python3 tools/refresh-engine.py --version 2026.11.05 --dry-run
    python3 tools/refresh-engine.py --verify-signature # also check SHA2-256SUMS.sig with gpg

What it does: download the official `yt-dlp` zipapp and `SHA2-256SUMS` from the GitHub release, check the SHA-256,
inspect the zip (version, no native binaries, every .py parses), then replace the asset and the pins in YoutubeDlEngine.kt.

Fail closed: if the checksum file is missing, empty, has no `yt-dlp` entry or does not match, nothing in the repo changes.
Rollback is the previous APK (or `git revert`). This script never runs on a phone and no code is downloaded at runtime (DR-008).
Network is used only here, only for https://github.com and https://api.github.com.
"""

import argparse
import ast
import hashlib
import io
import json
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

REPO = "yt-dlp/yt-dlp"
RELEASE_URL = "https://github.com/" + REPO + "/releases/download/{version}/{name}"
LATEST_API = "https://api.github.com/repos/" + REPO + "/releases/latest"
KEY_URL = "https://raw.githubusercontent.com/" + REPO + "/{version}/public.key"
STABLE_VERSION = re.compile(r"^\d{4}\.\d{2}\.\d{2}$")
ENGINE_KT = "app/src/main/java/io/github/muzammilawan/clipharbor/engine/YoutubeDlEngine.kt"
ASSET_DIR = "app/src/main/assets/engine"
NATIVE_SUFFIXES = (".so", ".pyd", ".dll", ".exe", ".dylib")


class RefreshError(Exception):
    """A check failed. The repo has not been changed."""


def fetch(url: str) -> bytes:
    if not url.startswith(("https://github.com/", "https://api.github.com/", "https://raw.githubusercontent.com/")):
        raise RefreshError(f"refusing to fetch {url}")
    request = urllib.request.Request(url, headers={"User-Agent": "ytdlp-android-refresh-engine"})
    with urllib.request.urlopen(request, timeout=120) as response:  # noqa: S310 (https only, host allowlist above)
        return response.read()


def parse_sums(text: str) -> dict:
    """`<64 hex>  <name>` lines (text or binary marker `*`)."""
    sums = {}
    for line in text.splitlines():
        match = re.fullmatch(r"([0-9a-fA-F]{64})\s+\*?(\S+)", line.strip())
        if match:
            sums[match.group(2)] = match.group(1).lower()
    return sums


def verify_checksum(asset: bytes, sums_text: str, name: str = "yt-dlp") -> str:
    expected = parse_sums(sums_text).get(name)
    if expected is None:
        raise RefreshError(f"checksum file has no entry for '{name}'; refusing (fail closed)")
    actual = hashlib.sha256(asset).hexdigest()
    if actual != expected:
        raise RefreshError(f"SHA-256 mismatch: file {actual}, published {expected}; refusing")
    return actual


def verify_signature(sums: bytes, signature: bytes, public_key: bytes) -> None:
    gpg = shutil.which("gpg")
    if gpg is None:
        raise RefreshError("--verify-signature needs gpg on PATH; refusing")
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        (root / "key").write_bytes(public_key)
        (root / "sums").write_bytes(sums)
        (root / "sums.sig").write_bytes(signature)
        keyring = str(root / "ring.gpg")
        base = [gpg, "--batch", "--no-default-keyring", "--keyring", keyring]
        imported = subprocess.run([*base, "--import", str(root / "key")], capture_output=True, text=True)
        if imported.returncode != 0:
            raise RefreshError("could not import the release public key: " + imported.stderr.strip()[-200:])
        checked = subprocess.run([*base, "--status-fd", "1", "--verify", str(root / "sums.sig"), str(root / "sums")],
                                 capture_output=True, text=True)
        if checked.returncode != 0 or "VALIDSIG" not in checked.stdout:
            raise RefreshError("signature check failed: " + (checked.stderr.strip()[-200:] or "no VALIDSIG"))


def inspect_zipapp(data: bytes, version: str, min_py_files: int) -> dict:
    try:
        archive = zipfile.ZipFile(io.BytesIO(data))
    except zipfile.BadZipFile as error:
        raise RefreshError(f"asset is not a zip file: {error}") from error
    names = archive.namelist()
    if archive.testzip() is not None:
        raise RefreshError("zip has a corrupt entry")
    if "__main__.py" not in names:
        raise RefreshError("zipapp has no __main__.py")
    natives = [n for n in names if n.lower().endswith(NATIVE_SUFFIXES)]
    if natives:
        raise RefreshError(f"native binaries inside the zipapp: {natives[:3]}")
    found = re.search(r"__version__\s*=\s*'([^']+)'", archive.read("yt_dlp/version.py").decode("utf-8", "replace")) \
        if "yt_dlp/version.py" in names else None
    if not found or found.group(1) != version:
        raise RefreshError(f"zipapp reports version {found.group(1) if found else 'none'}, expected {version}")
    sources = [n for n in names if n.endswith(".py")]
    if len(sources) < min_py_files:
        raise RefreshError(f"only {len(sources)} .py files (expected at least {min_py_files})")
    for name in sources:
        try:
            ast.parse(archive.read(name), filename=name, feature_version=(3, 11))
        except SyntaxError as error:
            raise RefreshError(f"{name} does not parse as Python 3.11: {error}") from error
    ejs = None
    if "yt_dlp_ejs/_version.py" in names:
        match = re.search(r"__version__\s*=\s*(?:version\s*=\s*)?'([^']+)'", archive.read("yt_dlp_ejs/_version.py").decode())
        ejs = match.group(1) if match else None
    return {"py_files": len(sources), "ejs": ejs, "entries": len(names)}


def read_pins(kotlin: str) -> dict:
    pins = dict(re.findall(r'const val (ASSET|VERSION|EJS_VERSION|SHA256) = "([^"]+)"', kotlin))
    if set(pins) != {"ASSET", "VERSION", "EJS_VERSION", "SHA256"}:
        raise RefreshError("could not find the ASSET/VERSION/EJS_VERSION/SHA256 pins in YoutubeDlEngine.kt")
    return pins


def new_kotlin(kotlin: str, version: str, ejs: str, size: int, sha: str) -> str:
    size_text = f"{size:,}".replace(",", "_") + "L"
    edits = [
        (r'const val ASSET = "[^"]+"', f'const val ASSET = "engine/yt-dlp-{version}"'),
        (r'const val VERSION = "[^"]+"', f'const val VERSION = "{version}"'),
        (r'const val EJS_VERSION = "[^"]+"', f'const val EJS_VERSION = "{ejs}"'),
        (r"const val BYTES = [0-9_]+L", f"const val BYTES = {size_text}"),
        (r'const val SHA256 = "[^"]+"', f'const val SHA256 = "{sha}"'),
    ]
    for pattern, replacement in edits:
        kotlin, count = re.subn(pattern, replacement, kotlin)
        if count != 1:
            raise RefreshError(f"expected exactly one match for {pattern}, found {count}")
    return kotlin


def latest_stable(fetch_fn) -> str:
    tag = json.loads(fetch_fn(LATEST_API)).get("tag_name", "")
    if not STABLE_VERSION.match(tag):
        raise RefreshError(f"latest release tag '{tag}' is not a stable YYYY.MM.DD version")
    return tag


def main(argv=None, fetch_fn=fetch) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", help="stable release tag, e.g. 2026.11.05 (default: latest stable)")
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--dry-run", action="store_true", help="download and check everything, change nothing")
    parser.add_argument("--verify-signature", action="store_true", help="also verify SHA2-256SUMS.sig with gpg")
    parser.add_argument("--allow-downgrade", action="store_true")
    parser.add_argument("--min-py-files", type=int, default=800)
    args = parser.parse_args(argv)
    try:
        return run(args, fetch_fn)
    except RefreshError as error:
        print(f"REFUSED: {error}\nNo files were changed.", file=sys.stderr)
        return 2
    except OSError as error:
        print(f"REFUSED: network or file error: {error}\nNo files were changed.", file=sys.stderr)
        return 2


def run(args, fetch_fn) -> int:
    repo = args.repo
    kotlin_path = repo / ENGINE_KT
    kotlin = kotlin_path.read_text(encoding="utf-8")
    pins = read_pins(kotlin)
    version = args.version or latest_stable(fetch_fn)
    if not STABLE_VERSION.match(version):
        raise RefreshError(f"'{version}' is not a stable YYYY.MM.DD version")
    print(f"current pin {pins['VERSION']}, target {version}")
    if version == pins["VERSION"]:
        print("already current; nothing to do")
        return 0
    if version < pins["VERSION"] and not args.allow_downgrade:
        raise RefreshError(f"{version} is older than the pinned {pins['VERSION']} (use --allow-downgrade)")

    asset = fetch_fn(RELEASE_URL.format(version=version, name="yt-dlp"))
    try:
        sums = fetch_fn(RELEASE_URL.format(version=version, name="SHA2-256SUMS"))
    except Exception as error:  # fail closed on ANY failure to get the checksum file
        raise RefreshError(f"could not fetch SHA2-256SUMS ({error}); refusing to install unverified") from error
    if not sums.strip():
        raise RefreshError("SHA2-256SUMS is empty; refusing to install unverified")
    sha = verify_checksum(asset, sums.decode("utf-8", "replace"))
    print(f"sha256 ok: {sha}")
    if args.verify_signature:
        signature = fetch_fn(RELEASE_URL.format(version=version, name="SHA2-256SUMS.sig"))
        verify_signature(sums, signature, fetch_fn(KEY_URL.format(version=version)))
        print("signature ok (key comes from the same repository; trust is not established out of band)")
    else:
        print("signature: not checked (add --verify-signature)")
    info = inspect_zipapp(asset, version, args.min_py_files)
    if not info["ejs"]:
        raise RefreshError("could not read the bundled EJS version")
    print(f"zip ok: {info['entries']} entries, {info['py_files']} .py files parse, EJS {info['ejs']}")

    updated = new_kotlin(kotlin, version, info["ejs"], len(asset), sha)
    if args.dry_run:
        print("dry run: repo not changed")
        return 0
    target = repo / ASSET_DIR / f"yt-dlp-{version}"
    target.parent.mkdir(parents=True, exist_ok=True)
    old = repo / "app/src/main/assets" / pins["ASSET"]
    target.write_bytes(asset)
    kotlin_path.write_text(updated, encoding="utf-8", newline="\n")
    if old.exists() and old != target:
        old.unlink()
    print(f"updated {ENGINE_KT} and {target.relative_to(repo)}")
    print("next: ./gradlew testDebugUnitTest; python3 tools/check_exact_video_selectors.py; update THIRD_PARTY_NOTICES.md,")
    print("      docs/STATE.md and the EngineFloor.MIN_YTDLP note; add a docs/evidence entry. The previous APK is the rollback.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
