# PROGRESS: append-only, newest last. Max 10 lines per slice. `grep` it; do not read it whole.
Older history (to 29 Nov 2026, 123 KB): `docs/archive/PROGRESS-to-2026-11-29.md`. Old long STATE: `docs/archive/STATE-2026-11-28.md`.

## 2026-11-29 P0-1, P0-2 (process refinement, no app code changed)
- P0-1: `AGENTS.md` 62 -> 34 lines (universal rules only), `docs/STATE.md` 210 -> 39 lines; old files archived; `docs/01-PLAN.md` marked superseded; README index updated.
- P0-2: `features.json` (46 slices, `needs` field), `tools/check_repo.py`, `tools/test_check_repo.py`.
- Added `docs/PLAN-v2.md`, `docs/WORKFLOW-CLAUDE-WEB.md`, `docs/phases/P0.md`, `tools/sandbox/setup.sh`, `tools/sandbox/make-delivery.sh`.
- Verified (sandbox, stdlib only): `python3 tools/test_check_repo.py` 5 tests OK; `python3 tools/check_repo.py` OK. setup.sh and make-delivery.sh tested on synthetic data only.
- NOT run: Gradle build/tests (no toolchain in the sandbox). The 353-test figure in STATE is the owner's 17 Nov Windows run.

## 2026-11-29 toolchain prefetch (process tooling, no app code changed)
- Added `tools/sandbox/prefetch-toolchain.ps1` + `.bat` (clean-cache build, Linux aapt2 fetch, Linux build-tools, trimmed staging, parts <= 28 MB with 25 MB chunking); `setup.sh` now also puts the shipped Gradle distribution on PATH as a fallback.
- NOT run: the PowerShell script was written without a PowerShell/Windows available (static review only). First owner run and the first offline sandbox build are the proof.

