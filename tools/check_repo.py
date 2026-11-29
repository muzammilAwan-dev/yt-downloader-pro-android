#!/usr/bin/env python3
"""Repo self-check, stdlib only. Run before every delivery:  python3 tools/check_repo.py
  --next [--have none,toolchain] [--phase P0]   also print the next 3 `todo` slices whose `needs` you can satisfy
Checks: line budgets (AGENTS.md <= 40, docs/STATE.md <= 60), features.json schema and the
"device_green needs an existing evidence file" rule, required files, README lists every docs/*.md."""
import json, pathlib, sys

BUDGETS = {"AGENTS.md": 40, "docs/STATE.md": 60}
STATUSES = {"todo", "host_green", "device_green"}
NEEDS = {"none", "toolchain", "new-deps", "owner"}
REQUIRED = ["AGENTS.md", "README.md", "features.json", "docs/STATE.md", "docs/PLAN-v2.md",
            "docs/WORKFLOW-CLAUDE-WEB.md", "docs/phases/README.md"]


def check(root):
    root = pathlib.Path(root)
    errors = []
    for rel in REQUIRED:
        if not (root / rel).is_file():
            errors.append(f"missing required file {rel}")
    for rel, limit in BUDGETS.items():
        p = root / rel
        if p.is_file():
            n = len(p.read_text(encoding="utf-8").splitlines())
            if n > limit:
                errors.append(f"{rel} has {n} lines, budget is {limit}")
    features = []
    fp = root / "features.json"
    if fp.is_file():
        try:
            features = json.loads(fp.read_text(encoding="utf-8")).get("features", [])
        except Exception as e:
            errors.append(f"features.json invalid: {e}")
        seen = set()
        for f in features:
            fid = f.get("id", "?")
            if fid in seen:
                errors.append(f"duplicate feature id {fid}")
            seen.add(fid)
            if f.get("status") not in STATUSES:
                errors.append(f"{fid}: bad status {f.get('status')!r}")
            if f.get("needs") not in NEEDS:
                errors.append(f"{fid}: bad needs {f.get('needs')!r}")
            if f.get("phase") != fid.split("-")[0]:
                errors.append(f"{fid}: phase {f.get('phase')!r} does not match the id")
            if f.get("status") == "device_green":
                ev = f.get("evidence")
                if not ev or not (root / ev).is_file():
                    errors.append(f"{fid}: device_green needs an existing evidence file (got {ev!r})")
    docs = root / "docs"
    readme = (root / "README.md").read_text(encoding="utf-8") if (root / "README.md").is_file() else ""
    if docs.is_dir():
        for d in sorted(docs.glob("*.md")):
            if f"docs/{d.name}" not in readme:
                errors.append(f"README does not list docs/{d.name}")
    return errors, features


def main(argv, root=None):
    root = pathlib.Path(root) if root else pathlib.Path(__file__).resolve().parent.parent
    errors, features = check(root)
    for e in errors:
        print("FAIL:", e)
    counts = {s: sum(1 for f in features if f.get("status") == s) for s in sorted(STATUSES)}
    print(f"{'FAIL' if errors else 'OK'}: {len(errors)} problem(s); features {counts}")
    if "--next" in argv:
        have = {"none"}
        if "--have" in argv:
            have = set(argv[argv.index("--have") + 1].split(","))
        phase = argv[argv.index("--phase") + 1] if "--phase" in argv else None
        todo = [f for f in features if f.get("status") == "todo" and f.get("needs") in have and (phase is None or f.get("phase") == phase)][:3]
        for f in todo:
            print(f"NEXT {f['id']} [{f['needs']}] {f['title']} | verify: {f.get('verify')}")
        if not todo:
            print("NEXT: nothing doable with", sorted(have))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
