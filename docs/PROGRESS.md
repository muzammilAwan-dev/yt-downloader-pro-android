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

## 2026-11-30 lean sandbox (process tooling, no app code changed)
- Prefetch now caches only what `testDebugUnitTest` needs (lint and release opt-in via `-WithLint` / `-WithRelease`, `-ExtraTasks` for dependency waves), trims build-tools, frees scratch space. Reason: first run grew past 1.7 GB of scratch.
- Sandbox = compile + unit tests only; lint/APK/R8/device are owner-side. P0-5 now `needs=owner`. Docs/STATE/features updated.
- Prefetch now always wipes the old work folder, parts and leftover java/Gradle processes first (`-Keep` reuses the download cache).

## 2026-12-01 device-test batching (process, no app code changed)
- Added workflow section 7 (batched device sessions T1/T2/T3), `docs/evidence/device-backlog.md`, AGENTS rule 7.

## 2026-12-02 UX and optimization research, docs updated (no app code changed)
- Added `docs/17-UX-SPEC.md`, `docs/18-OPTIMIZATION-AND-QOL.md`, `docs/phases/P3b.md`; PLAN-v2 phase map (+P3b, §5b), `features.json` (+8 slices), STATE, ROADMAP (DR-010, DR-011), README, docs 11/15, workflow §7, device-backlog seeds.
- Sources: developer.android.com (FGS restrictions, progress-centric notifications, Compose performance and accessibility, Material3 release notes), NN/g response-time and progress-indicator articles, YTDLnis/Seal listings. Nothing built or run.
## 2026-12-17 P0 zip 1: P0-0, P0-5, P0-7, dependency wave (host-verified where stated)
- P0-0: sandbox baseline `testDebugUnitTest` BUILD SUCCESSFUL, 379 tests, 0 failures, 0 skipped (R82). `setup.sh` fixed for build-tools, `dexdump`/`split-select` stubs, missing javac; prefetch keeps those tools and splits `-ExtraTasks a,b`.
- P0-5: `isMinifyEnabled = true` + `app/proguard-rules.pro` (R83). Sandbox: `minifyReleaseWithR8` and `assembleRelease -x lintVital*` BUILD SUCCESSFUL, unsigned APK 59 MB. Launch of the minified build: untested, P1 row. New manual CI job `release-smoke` (owner approved workflow edits).
- P0-7: `docs/decisions/0002-state-holder.md`: keep `HomeController` (it is process-scoped, not Activity-scoped).
- Dependency wave (config only, UNVERIFIED offline): AGP 9.5.3, Gradle 9.9.4 + checksum, Spotless, detekt (report-only), Robolectric/Roborazzi/Compose UI test deps, Actions pinned by SHA (R84). Build wiring checked with `--dry-run` on a copy without the two new plugins. Compose BOM not bumped (R84).
- features.json: P0-0 and P0-7 `host_green`; P0-3/4/5/6 stay `todo`.

## 2026-12-18 P0 zip 2 (P0b): P0-3, P0-4, P0-5, P0-6 host_green; P0 exit gate met
- P0-6: sandbox 379 tests on AGP 9.5.3 / Gradle 9.9.4; owner PC `lintDebug assembleRelease` BUILD SUCCESSFUL (P0-5 confirmed too). Compose BOM stays 2026.09.00 (R84 conflict still open).
- P0-3: Spotless (86 files reformatted, `lineEndings = UNIX`), detekt gate with config + baseline (227 entries); CI step `spotlessCheck detekt`. 379 tests unchanged.
- P0-4: screenshot harness, 21 PNGs in `docs/evidence/screens/` (`./gradlew testDebugUnitTest screenEvidence`). 400 tests, 0 failures.
- Sandbox: `setup.sh` now limits the Gradle daemon to 1.1 GB (3 GB sandbox). Not done: lint in the sandbox, device checks.

## 2026-12-19 P1-1, P2-5, P2-6 (documents only; nothing built or run on a device)
- P1-1: `docs/evidence/device-matrix.md`, 15 rows with exact steps, expected result and the log line to grep, two device columns (Android 10, Android 14+).
- P2-5: `docs/19-WRAPPER-CONTINGENCY.md`. P2-6: `docs/20-PO-TOKEN-SPIKE.md` (R86). README lists both.
- features.json: P1-1, P2-5, P2-6 `host_green`. No code changed, so no new test run; last full run was 18 Dec (400 tests).

## 2026-12-19 P2-1..P2-4 (engine resilience, host-only)
- P2-1 fixtures + 3 mapper fixes. P2-2 floor in header/Diagnostics. P2-3 `tools/refresh-engine.py` (+ runbook in docs/05). P2-4 health store, DB v2 migration, Home banner (ADR 0003).
- Sandbox: `spotlessCheck detekt testDebugUnitTest` BUILD SUCCESSFUL, 426 tests, 0 failures; `tools/test_refresh_engine.py` 14 tests OK. Not done: device runs (matrix rows added), a refresh to 2026.12.12.
