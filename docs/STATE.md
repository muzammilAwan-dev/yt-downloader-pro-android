# STATE: read first (budget: 60 lines; history lives in docs/archive/)

Updated 17 Dec 2026. Plan of record: `docs/PLAN-v2.md`. Machine state: `features.json` (agents set `host_green` only; the owner sets `device_green`).
Process (Claude web chat): `docs/WORKFLOW-CLAUDE-WEB.md`. Decisions DR-000..009: `docs/ROADMAP.md` §1. Old long STATE/PROGRESS: `docs/archive/`.

## Product
- YTDLP: unofficial, free, GPL-3.0 Android front end for yt-dlp; package `io.github.muzammilawan.clipharbor`. Desktop sibling (MIT): `muzammilAwan-dev/yt-downloader-pro`.
- Kotlin + Compose M3, single activity, Room queue, foreground service (`dataSync`) owns long downloads (DR-005). Engine `youtubedl-android` 0.18.1 behind `Engine`.
- Bundled in the APK, no runtime engine download (DR-008): yt-dlp 2026.10.26, EJS 0.8.0, Python 3.12.11, QuickJS 2025-04-26, ffmpeg 7.1.1.
- minSdk 24, target/compile 37, arm64-only for now. Permissions: INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC.

## Delivered and verified (host = JVM tests/lint; device = real phone)
- Phase 0 engine spike: PASSED on device 15 Nov (Infinix X682B, Android 10, arm64). `docs/evidence/phase0.md`.
- Phase 1 MVP (picker, Room queue, foreground ownership, recovery, storage, publication, full-session log): host-tested; device acceptance NOT PASSED.
- Phase 2A shell (Home / Downloads / Library, link canonicalisation): host-tested; screenshots and device NOT PASSED. `docs/evidence/phase2a-delivery.md`.
- Phase 2B (partial): Wi-Fi-only + `ACCESS_NETWORK_STATE`, startup sweep of `IS_PENDING`/staging, batch queue actions, `-N` setting, capped retry backoff.
  Host-tested; measurement table and stamped APK still missing.
- Last host checks: sandbox 17 Dec `testDebugUnitTest` BUILD SUCCESSFUL, 379 tests, 0 failures, 0 skipped; owner PC 17 Nov lint 0 errors / 7 warnings (not re-run).
- Device evidence that exists: engine run and saves on Android 10 (`docs/evidence/phase1-owner-feedback.md`, `engine-refresh-2026.10.26.md`).
  Earlier `6bb477b` failed with media 403s after backgrounding (`foreground-6bb477b.md`); the engine refresh is not a proven general fix.

## Current phase: P0 Foundations (see `docs/phases/P0.md`)
- Zip 1 delivered 17 Dec: P0-0 sandbox baseline (379 tests, 0 failures), P0-7 ADR 0002, P0-5 R8 + keep rules (sandbox R8 and unsigned `assembleRelease` succeed; launch untested), and the **dependency wave** (AGP 9.5.3, Gradle 9.9.4, Spotless, detekt, Robolectric/Roborazzi, Actions by SHA). The wave is NOT verified: the toolchain parts lack these deps.
- Next (owner): `tools\sandbox\prefetch-toolchain.bat -ExtraTasks spotlessCheck,detekt`, upload the new parts, start P0b. P0b: verify P0-6, P0-3 (format + detekt baseline), P0-4 (screenshot tests).
- Open owner decision: Compose BOM 2026.11.01 reportedly needs compileSdk 37.1+; kept at 2026.09.00 (R84).
- Owner-requested core flow: share from any app -> quick sheet -> background download with progress notification = phase P3b (`docs/17-UX-SPEC.md`, `docs/phases/P3b.md`).
- Device tests are batched: one session T1 after P3b (workflow doc §7). Backlog: `docs/evidence/device-backlog.md`.
- After P0: P1 device gate (owner), P2 engine resilience, P3 reliability finish, P4 multi-site, P5 release, P6 media tools, P7 self-update, P8 1.0.

## Open owner checks (cannot be automated; list lives in P1)
Sound on new files, second preset, long download backgrounded/locked, Cancel cleanup, process kill, low space, share targets, Gallery/Files visibility,
light theme, large text, TalkBack, Wi-Fi-only override, batch buttons, parallel chips, startup sweep, minified release launch.

## Risks to keep visible
- YouTube extraction is the first thing to break (SABR, PO tokens, JS runtime). Mitigation: P2, multi-site breadth (P4).
- Unverified layers stack up: no new feature before the P1 device gate passes for the previous layers.
- Clean-room: never read decompiled Snaptube source (REA folder); use `docs/03-*` and `docs/16-*`.
- Name: display name `YTDLP` only, no expansion (DR-006). Developer verification and ABI splits: owner decisions deferred to P5.

## Environment
- Owner PC: Windows, PowerShell 5.1, JDK 17.0.21, Android SDK platform 37.0, build-tools 37.0.0, AGP 9.5.1, Gradle 9.6.0 (wrapper). `docs/dev-setup.md`.
- Claude web sandbox: no internet in bash; needs the owner's toolchain parts (workflow doc §4). Verifies compile + unit tests only; lint/APK/R8/device = owner PC or CI.
