# Device matrix (P1-1, prepared 2026-12-19)

One install, all rows, one shared log. Turns "implemented" into "accepted" (PLAN-v2 P1). Claude triages the log by `grep` only.
Rows come from the open checks in `docs/STATE.md` plus `docs/evidence/device-backlog.md`. P3b rows are added when those slices land.
Run it on two devices: **A** = Android 10 (Infinix X682B) and **B** = Android 14 or newer.

## How to run (about 45 minutes per device)
1. Install ONE build. Note the stamp from Diagnostics: `gitSha=`, `versionName=`, `ytdlp=`, `device=` (the first lines of every shared log).
2. Use a long public video (at least 300 MB at 1080p) and a short one (under 20 MB). Do not paste private links into notes.
3. Go top to bottom. **The kill row (M5) comes last**: the session journal restarts with a new process.
4. Diagnostics -> **Share session log** once before M5, and once at the very end. Send both files.
5. Fill the result columns: `pass`, `fail`, or `untested` (never leave blank). One short note per fail.

Log lines look like `2026-12-19T10:00:00.000Z I task=<id> stage=<STAGE> event=<name> key=value`. User taps are `stage=UI event=<action>`.

| ID | Steps | Expected on screen | Log line to find (grep) | A | B |
|---|---|---|---|---|---|
| M1 Sound | Download the short video at 1080p or the best preset. Tap Open in YTDLP, then play it in Gallery/Photos. | Picture and sound both work. | `stage=PUBLISHING event=ok` with `mime=video/mp4`; `event=open_file_launched` | | |
| M2 Second preset | Resolve a video that offers 1080p and 720p. Download 720p. Then download the same link at 1080p. | Each result reports its real size (for example "1280 x 720"). Two different files. | `event=select_quality qualityPixels=720`; `event=selected_formats`; `stage=PUBLISHING event=ok` twice | | |
| M3 Background and lock | Start the long download. Press Home. Lock the screen for 10 minutes. Unlock and open YTDLP. Repeat once while switching to another app. | Notification progress keeps moving; the download finishes or is still running. | `event=progress percent=` rising across `event=activity_stop`. Failure signatures: `event=fail code=HTTP_403_ON_MEDIA`, `code=NETWORK_OFFLINE`, `event=paused code=FGS_TIMEOUT` | | |
| M4 Cancel cleanup | Start the long download. Cancel at about 20% in the app. Start again and cancel from the notification. In Files, open Download/YTDLP. | Status "Canceled". No partial file in Download/YTDLP. | `event=canceled`; `event=notification_cancel`; there must be NO `event=staging_retained` | | |
| M6 Low space | Fill storage until under 1 GB free (copy a large file onto the phone). Resolve and download the long video. | A clear low-space message before or at the start. No half-saved file. | `event=storage_check availableBytes= requiredBytes= estimatedBytes=`; `event=fail code=NO_SPACE` | | |
| M7 Share targets | Share a video link from Chrome, the YouTube app and one more app (Instagram or Telegram) to YTDLP. | YTDLP opens with the link filled in. No crash. | `stage=UI event=share_link_received`; `event=new_intent` or `event=activity_create` | | |
| M8 Gallery and Files | After M1 and a short audio-only download: open Gallery/Photos, the Music app and Files. | Video in Gallery and under Download/YTDLP; audio in Music or Files. | `stage=PUBLISHING event=ok uri=content://media/` | | |
| M9 Look and feel | (a) System light theme. (b) Largest font and display size. (c) TalkBack on: Home, Downloads, Library. Compare with `docs/evidence/screens/*`. | No clipped text or unreachable buttons. TalkBack reads every control with a sensible name, in order. | none (visual). Note which screen and control failed. | | |
| M10 Wi-Fi only | Downloads -> turn Wi-Fi only ON. Switch to mobile data. Resolve a link, then tap Download. Then turn it OFF and retry. | Resolve works. Download is blocked with a message while ON; runs when OFF. | `event=set_wifi_only enabled=true`; `event=network_blocked wifiOnly=true metered=true` | | |
| M11 Queue buttons | Stage three links (Download queued). Tap "Cancel waiting links". Run one short download, then "Clear finished records". | Counts match the buttons. Saved files are not deleted. | `event=staged`; `event=queue_canceled count=`; `event=cleared count=` | | |
| M12 Parallel chips | Pick each of Auto / 1 / 2 / 4 and download the short video. Close and reopen the app. | The chosen chip is still selected. Downloads work with each. | `event=set_fragments`; `event=app_start` | | |
| M13 Font change keeps state | On the chooser (formats visible) or while resolving, change system font size, then return to YTDLP. | Link and chooser are still there. (ADR 0002 "known gap".) | `event=activity_destroy` then no `event=session_stop` before the next `event=activity_create` | | |
| M14 Minified release | Install the release build (see below). Share a link, resolve, download the short video. | Launches, downloads, saves, plays. | `buildType=release` in the header; `event=engine_init ms=` with `ytdlp=2026.10.26`; `stage=PUBLISHING event=ok` | | |
| M15 16 KB pages (only if the device has them; Android 15+) | Download a video that needs merging. | Merge works. | no `CANNOT LINK EXECUTABLE`; no `code=MERGE_FAILED` | | |
| M5 Process kill (last) | Start the long download. Share the log. Then Settings -> Apps -> YTDLP -> Force stop. Reopen. | The task shows as paused or interrupted, never as saved. No broken file. | `event=startup_sweep removedRows= removedStagingDirs=`; `event=recovery` | | |

## Release build for M14
`.\gradlew.bat assembleRelease` makes an unsigned APK. Sign it with the debug key for this test only:
`%ANDROID_HOME%\build-tools\37.0.0\apksigner.bat sign --ks %USERPROFILE%\.android\debug.keystore --ks-pass pass:android app\build\outputs\apk\release\app-release-unsigned.apk`
then `adb install -r` that file. Real release signing is a P5 decision.

## Exit (PLAN-v2 P1)
Every row is `pass`, `fail` or `untested`, with the app stamp, yt-dlp version and device written above the table.
Each `fail` becomes one slice with a regression test; an unclear cause becomes a research note, not a guess.
Untested rows are not counted as passed.

| Device | App stamp (`gitSha`, `versionName`) | yt-dlp | Date |
|---|---|---|---|
| A (Android 10) | | | |
| B (Android 14+) | | | |
