# Workflow: one phase per Claude web chat

Owner = you. Claude = the chat with a sandbox (bash, no internet) plus web search for research. The repo zip is the only shared state.

## 1. The loop
1. New chat. Upload `ytdlp-android-<phase>.zip` (latest delivery) and, when the phase needs it, the `toolchain-NN.zip` parts (section 4). Paste the kickoff prompt (section 2).
2. Claude does the phase in slices, verifies in its sandbox, then delivers: the full repo zip, a one-line git command, a five-line report. It stops.
3. You extract the zip over your repo folder (overwrite; keep `.git`, `local.properties`, `dist/`; delete nothing), paste the git line, run it. Next chat, next phase.
4. Owner-only slices (`needs=owner`: device tests, decisions) are never done by Claude. It prepares the checklist and stops.

## 2. Kickoff prompt (paste as is, change the phase id)
```
Phase: P0. Work on the YTDLP Android repo in the attached zip.
1. Unzip it, cd into the repo, run `bash tools/sandbox/setup.sh`. Read AGENTS.md, docs/STATE.md, features.json, docs/phases/<phase>.md and docs/WORKFLOW-CLAUDE-WEB.md. Open nothing else unless a slice needs it.
2. Run `python3 tools/check_repo.py --next --phase <phase> --have <needs you can satisfy>`. Do the phase's slices in order, one at a time, as AGENTS.md says. Research current versions with web search; never from memory.
3. Verify each slice in the sandbox. Set host_green only after you saw the passing output. If a slice needs tools you lack, say exactly which part is missing and stop that slice.
4. At the end: update docs/STATE.md, features.json and docs/PROGRESS.md, run `bash tools/sandbox/make-delivery.sh <phase> "<conventional commit message>"`, present the zip, print the git line, give a five-line report (done, verified, untested, owner must do, next phase). Then stop.
```

## 3. Claude's rules in this workflow
- Honest labels: `host_green` = verify command passed in the sandbox and quoted in `docs/PROGRESS.md`; anything not run = "untested". Never `device_green`.
- Without toolchain parts only `needs=none` slices are possible. Do them, label the rest untested, list the parts needed.
- Two failed attempts at a slice: stop, note it in `docs/RESEARCH-LOG.md`, ask.
- Do not edit `.github/workflows/` without the owner's explicit approval in the chat.
- Never run `git push`; the owner does. The sandbox `.git` is only a baseline for detecting deleted files.

## 4. Toolchain parts (produced by `tools\sandbox\prefetch-toolchain.bat`)
Owner runs the .bat in the repo (internet, 10-20 min; every run first deletes all old work files, parts and leftover Gradle processes; flags `-Keep` (reuse the download cache), `-ExtraTasks`, `-WithLint`, `-WithRelease`, `-FullBuildTools`), then uploads every `toolchain-NN.zip` from `%USERPROFILE%\ytdlp-toolchain\parts`. Re-run after each dependency wave. Contract:
Needed because the sandbox has no internet: Gradle cannot download anything, so everything must be in an offline cache.
- Files `toolchain-01.zip`, `toolchain-02.zip`, ... each a valid zip, at most 30 MB. Files larger than about 25 MB are split into `<name>.chunk001`, `.chunk002`, ... stored in separate zips; `setup.sh` joins them and verifies `MANIFEST.sha256` (in part 01, hashes of the joined files).
- Lean by design: the sandbox only compiles and runs unit tests (`testDebugUnitTest`). Lint, APK builds, R8 and every device test run on the owner's PC / CI, never in the sandbox; Claude labels them untested.
- The script ships only: platform + Linux build-tools (SDK), `modules-2` dependency cache, the unpacked Gradle distribution. It leaves out transforms, daemon files, the Gradle zip, locks, build cache, sources, JDK.
- Layout after unzip: `android-sdk/` (`platforms/android-37`, `build-tools/37.0.0`, `licenses/`), `gradle-home/` (`wrapper/dists` with Gradle 9.6.0 and `caches/modules-2` with every dependency of a clean `testDebugUnitTest lintDebug assembleDebug assembleRelease` run), optional `jdk17/` (the sandbox has JDK 21, which builds this project; Java target is 17).
- Linux-specific artifacts: a Windows Gradle run caches only Windows binaries (AGP's `aapt2` has per-OS jars). The script must add the Linux variant of every such artifact; the first sandbox run is the proof (`./gradlew --offline ...`). A "missing artifact" error means: tell the owner the exact coordinate.
- Size is unknown until the script runs (expect hundreds of MB, so many parts). If the chat's upload limit is too small, slim it: clean cache only, drop sources/javadoc, skip `jdk17/`. Measure first, decide then.

## 5. Dependency rule (slices with `needs=new-deps`)
A slice that adds or bumps a dependency/plugin/AGP/Gradle cannot be verified in the sandbox, because the offline cache lacks it.
1. Chat A: Claude finds the exact versions by web search, edits `gradle/libs.versions.toml` and build files only, writes the intended usage, delivers the zip and says "dependency wave".
2. Owner extracts, runs the prefetch script with the `-ExtraTasks` Claude names (e.g. `spotlessCheck,detekt`, so those tools get cached; the real run on the PC is the first verification), and uploads the refreshed toolchain parts.
3. Chat B: Claude continues with the slice's code and tests, now verifiable offline.
Batch all new dependencies of a phase into one wave.

## 6. Delivery contract
- `make-delivery.sh` runs `tools/check_repo.py` (must pass), zips the repo (no wrapper folder; excludes `.git`, `build/`, `.gradle/`, `dist/`, `_ds/`, `toolchain/`, `local.properties`, APKs, logs) and prints the git line.
- The git line is PowerShell 5.1 safe (`;`, not `&&`), starts with `git rm` for files Claude deleted, then `git add -A; git commit -m "..."; git push`. Run it in the repo folder after extracting.
- The report states: slices done, verify output summary (BUILD line and counts if run), untested items, what only the owner can test, next phase.

## 7. Device testing is batched (owner tests only when necessary)
- Claude never asks for a device test after small or low-risk changes (UI text, layout, refactors, docs, tests, pure logic). It appends the check it would want to `docs/evidence/device-backlog.md` (one line: slice, what to look at, expected result) and moves on. Host tests are the default proof; unproven items stay `host_green`.
- Claude asks for a device session only when (a) the phase is a gate (P1, P4 site samples, P8), (b) a slice touches foreground service, storage/publication, engine/permissions, recovery or the updater and the backlog now has such an item, or (c) at phase end the backlog holds a risky item. Even then it asks once per phase, as ONE session covering the whole backlog, and says why.
- Planned sessions: T1 = the P1 device gate, run after P3b (covers P0-P3b: existing layers plus the share sheet), T2 = P4 sites (can reuse T1's install), T3 = before 1.0 (P8). Pre-releases from P5 let other people test too.
- Owner session: install the APK (`tools\build-debug.ps1`), run the listed items, send back the in-app session log (Share), screenshots, and anything that felt wrong even if no log shows it. Claude triages with `grep`, turns each defect into one regression-tested slice, and asks before guessing. Cleared items move from the backlog to `docs/evidence/`.
