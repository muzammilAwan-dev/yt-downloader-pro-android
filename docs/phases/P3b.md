# Phase P3b: Quick share sheet and progress notification

## Goal
From any app: Share -> YTDLP -> a quick sheet appears over that app -> pick quality/options -> Download -> the download runs in the background with a progress notification and the user is still in the app they were using.

## Inputs (max 5 files)
- `AGENTS.md`, `docs/STATE.md`, `docs/17-UX-SPEC.md` (§2, §4, §9), `docs/18-OPTIMIZATION-AND-QOL.md` §1
- Source: `MainActivity.kt` (current SEND handling), `feature/home/FormatPicker.kt`, `feature/home/TaskQueue.kt`, `service/DownloadService.kt`.

## Do not touch
- Queue, recovery, publication and engine behaviour; allowlist contract (only use options it already allows). No new permission except what DR-003/DR-009 list. No new dependency without a dependency wave.

## Steps (slices P3b-1..P3b-8 in `features.json`)
1. ShareActivity shell: translucent theme, own task, SEND filter moved from MainActivity, link parsing via the existing canonicaliser.
2. Instant presets sheet (no network on open), remembered last choice, More-options expander filled when extraction returns.
3. Enqueue path: reuse the queue; resolve presets at task start; finish activity; Toast.
4. Foreground start from the visible sheet; in-context notification permission (ask once, proceed either way).
5. Notification: stage, percent, speed, time left, +N queued, Pause/Cancel; completion Open/Share; failure Retry; 1/s throttle; ProgressStyle behind an API check (verify the API first).
6. Edge states: no link, multi-link, duplicate, offline.
7. State saving (rotation, process death) and Home Downloads card parity.
8. Device backlog rows (already seeded in `docs/evidence/device-backlog.md`); owner runs them in T1.

## Tests
Unit: intent parsing, preset resolution, enqueue-and-finish (no MainActivity start), throttle, state restore. Screenshot tests for sheet states (default, loading details, multi-link, duplicate, offline, large font). Offline sandbox: `./gradlew --offline testDebugUnitTest`.

## Exit gate (objective)
U1-U4 and the unit part of U8 green on host. U5-U8 device rows written in the backlog, not claimed passed.

## Owner-only checks
Share from Chrome, YouTube, Instagram, Telegram; Back/Home/recents while the sheet is open; notification permission denied; Pause/Cancel from the notification; no ghost task in Recents; OEM behaviour on the Infinix.

## Stop point
Stop after the zip; wait for `next`. Device checks wait for T1.
