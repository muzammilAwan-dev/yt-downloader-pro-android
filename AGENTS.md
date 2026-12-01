# AGENTS.md: universal rules for AI agents in this repo (budget: 40 lines; phase rules live in `docs/phases/`)

YTDLP: unofficial, free, GPL-3.0 Android front end for yt-dlp. No ads, analytics or accounts. Package `io.github.muzammilawan.clipharbor`.
Read order: this file, `docs/STATE.md`, `features.json`, the one `docs/phases/<id>.md` you were given. Open other docs only when a step needs them.
`grep` `docs/PROGRESS.md`, `docs/archive/` and `docs/RESEARCH-LOG.md`; never read them whole. Plan: `docs/PLAN-v2.md`. Claude web process: `docs/WORKFLOW-CLAUDE-WEB.md`.

## How to work
1. One phase per owner request, done in slices: one concern, at most 5 files, one verify command, one `features.json` entry. State the slice before editing.
2. Tests first for logic (fake `Engine`), smallest change, then `./gradlew --offline testDebugUnitTest --console=plain` in the sandbox (owner PC/CI also run `lintDebug`). Quote the real BUILD line and counts; lint, APK and R8 are untested in the sandbox.
3. Set `host_green` only after the verify command passed and you saw the output. Never set `device_green`. Mark unrun code "untested".
4. Commit each verified slice (Conventional Commits). Keep `docs/STATE.md` within 60 lines; append at most 10 lines per slice to `docs/PROGRESS.md`.
5. Two failed attempts at one slice: stop, write a note in `docs/RESEARCH-LOG.md`, ask the owner. At phase end, deliver and wait for `next`.
6. `python3 tools/check_repo.py` must pass before any delivery.
7. Device checks are batched: append them to `docs/evidence/device-backlog.md`; never ask the owner to test small or low-risk changes; ask only as the workflow doc section 7 allows.

## Always
- Be factual. Never invent versions or APIs: look them up (newest sources first) or mark `TODO(verify)`; log research in `docs/RESEARCH-LOG.md`.
- If research contradicts `docs/`, log the conflict and ask the owner. The repo beats plan text: before building a subsystem, check the tree for an existing one.
- Add a dependency only when a step needs it, through the version catalog, version checked. A dependency change is its own slice (workflow doc §5).

## Never
- Copy code from Snaptube, Seal, YTDLnis or NewPipe, or use those names or "YouTube" in the app name, icon or package id. Never read decompiled third-party source (owner's REA folder); use `docs/03-*` and `docs/16-*`.
- Add ads, analytics, crash-upload SDKs, remote code execution (including runtime engine download, DR-008) or cleartext HTTP.
- Persist cookies in Room, history or logs, or keep a cookie file after its task. Redact cookies, auth headers, PO tokens and signed-URL queries before logging (keep the redactor tests green).
- Request permissions beyond INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC (WAKE_LOCK only if proven), and REQUEST_INSTALL_PACKAGES for the updater only (DR-009).
- Push, force-push, `reset --hard`, or delete files outside the repo. Edit `.github/workflows/` without the owner's approval.
- Claim a build, test or device result you did not see.

## Identity and contracts
Display name `YTDLP` (owner's desktop icon, MIT notice in `app/src/main/assets/licenses/`). Keep the package id. No spaced expansion of the name (DR-006).
Stack: Kotlin, Compose + Material 3, single activity, Room, coroutines; engine `youtubedl-android` behind `Engine` (DR-001); foreground service owns downloads (DR-005).
Default-deny contracts, changed only with tests in the same commit: `contracts/errors.json`, `contracts/allowed-options.json`, `contracts/sites.json`.

## Tests and logging
Every feature ships with tests in the same commit. Live-site tests are never required CI checks. The Diagnostics screen and the rotating redacted log stay working (`docs/12-*`).
