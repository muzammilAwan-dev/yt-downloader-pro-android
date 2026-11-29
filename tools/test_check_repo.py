import json, pathlib, sys, tempfile, unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import check_repo


def make_repo(tmp, features, state_lines=5):
    root = pathlib.Path(tmp)
    for rel in check_repo.REQUIRED:
        p = root / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text("x\n", encoding="utf-8")
    (root / "docs/STATE.md").write_text("l\n" * state_lines, encoding="utf-8")
    (root / "README.md").write_text("docs/STATE.md docs/PLAN-v2.md docs/WORKFLOW-CLAUDE-WEB.md", encoding="utf-8")
    (root / "features.json").write_text(json.dumps({"features": features}), encoding="utf-8")
    return root


def feat(**kw):
    base = {"id": "P0-1", "phase": "P0", "title": "t", "status": "todo", "needs": "none", "verify": "v", "evidence": None}
    base.update(kw)
    return base


class CheckRepoTest(unittest.TestCase):
    def run_check(self, features, **kw):
        with tempfile.TemporaryDirectory() as tmp:
            return check_repo.check(make_repo(tmp, features, **kw))[0]

    def test_clean_repo_passes(self):
        self.assertEqual(self.run_check([feat()]), [])

    def test_state_over_budget_fails(self):
        self.assertTrue(any("budget" in e for e in self.run_check([feat()], state_lines=61)))

    def test_device_green_requires_evidence_file(self):
        self.assertTrue(any("device_green" in e for e in self.run_check([feat(status="device_green")])))

    def test_bad_status_needs_and_duplicates(self):
        errs = self.run_check([feat(status="done"), feat(needs="magic")])
        self.assertTrue(any("bad status" in e for e in errs))
        self.assertTrue(any("bad needs" in e for e in errs))
        self.assertTrue(any("duplicate" in e for e in errs))

    def test_phase_must_match_id(self):
        self.assertTrue(any("does not match" in e for e in self.run_check([feat(phase="P1")])))


if __name__ == "__main__":
    unittest.main()
