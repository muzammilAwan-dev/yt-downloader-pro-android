# 17. UX specification (2 Dec 2026)

Tags: [Web] researched 2 Dec 2026, [Docs] repo, [K] general knowledge or convention, verify when built. Rules are written to be testable (§9).
Builds on `docs/11` (brand), `docs/15` (design resources). Decision: DR-010 in `docs/ROADMAP.md`.

## 1. Principles
1. **One-tap path from any app.** Share, choose quality, Download, and the user is back where they were.
2. **Never block on the network.** The sheet and the Download button work before extraction finishes (Nielsen: 0.1 s feels instant, 1 s keeps flow, 10 s loses attention). [Web: nngroup.com response-time limits]
3. **Honest progress.** Percent-done once a wait passes ~10 s, stage names, speed and time left; indeterminate only while extracting. [Web: nngroup.com progress indicators; designing-for-waits]
4. **Errors say what happened, why, and give one recovery button** (taxonomy in `contracts/errors.json`). [Web: Nielsen heuristic 9]
5. **Stay in the user's context.** No app switch for the common path; no onboarding screens.
6. **Minimal permissions, asked in context** (DR-003). Competitors use broad storage permissions; we use MediaStore. [Web: F-Droid permission lists, Seal and YTDLnis pages]
7. **Accessible by default** (§7).

## 2. Core flow: Share -> quick sheet -> background download
Same pattern YTDLnis ships ("bottom card right from the share menu, no need to open the app") [Web: apt.izzysoft.de listing]; we build our own implementation (DR-004).
- **Entry:** Android Sharesheet -> YTDLP -> `ShareActivity`, a separate translucent activity over the source app. It never starts `MainActivity` and never pulls the app to the front. The `SEND text/plain` filter moves from `MainActivity` to `ShareActivity`.
- **Manifest and theme [Web: tutti-ch bottom-sheet activity pattern; Mozilla bug 1137928; K]:** translucent theme, `taskAffinity=""`, `excludeFromRecents`, no shared task with `MainActivity`. `noHistory` and `excludeFromRecents` behaved differently across Android versions and OEMs for a comparable Firefox share overlay: verify on the owner's device (backlog rows).
- **Content, visible in the first frame:** link host, then title and thumbnail when they arrive. Single-select preset chips: Best video (up to 1080p), 720p, 480p, Audio (m4a). The last choice is preselected. "Wi-Fi only" switch (default from Settings). "More options" expander (only options the allowlist supports; formats appear there once extraction finishes). Primary **Download** button at the bottom, at least 48dp, reachable one-handed. Scrim tap or Back = cancel.
- **Never blocks:** presets are resolved when the task starts, not when the sheet opens. The engine is not initialised on sheet open.
- **On Download:** enqueue, start the foreground service (allowed: the user tapped inside our visible activity) [Web: developer.android.com restrictions-bg-start], short Toast "Downloading in the background", `finish()`. The user is back in the source app.
- **Edge cases:** no link in the text -> inline "No link found" + Close. Several links -> checkbox list, Download selected. Already queued or downloaded -> inline "Already downloaded: Open / Download again". Notification permission missing (Android 13+) -> ask once, in context, after the tap; download proceeds either way; if denied, the Toast says progress is inside the app. No network -> queued as "Waiting for network". Rotation or process death -> sheet state saved; nothing is lost before enqueue.
- **Budget:** first frame at most 300 ms on the owner's device [TODO(measure) in P8 macrobenchmark].

## 3. Screens
- **Home:** link box with Paste, recent items, the same quick-sheet options inline. **Downloads:** one card per task (stage, percent, speed, time left; Pause, Cancel, Retry; queued items reorderable). **Library:** finished files (Open, Share, Delete with Snackbar Undo, search, sort). Primary actions in the lower half. Navigation labels stay original (DR-004/006).

## 4. Notifications
- One ongoing foreground notification is mandatory: current task with stage, percent, speed, time left, "+N queued", actions Pause and Cancel. Update at most once per second [K]. Completion: separate notification (Open, Share). Failure: Retry. Group per app; low importance for progress, default for completion.
- Android 16 (API 36) offers `Notification.ProgressStyle` with segments and points for start-to-end journeys; its guidance is useful actions and frequent, accurate updates. [Web: developer.android.com progress-centric-notifications] Use stages as segments behind an API check; keep the standard progress notification below API 36 (minSdk 24). TODO(verify API and fallback) at the P3b brief.

## 5. Progress and waiting rules
Extraction: indeterminate with stage text. Download: determinate with speed and time left. Merge/convert: determinate if the engine reports, else indeterminate with the stage name. Never a static spinner. Time-left is smoothed; hide it for the first few seconds rather than show a wild number [K].

## 6. Error and empty-state copy
Sentence case, plain words, no codes in the headline (codes live in Diagnostics). Pattern: what happened / why in one clause / one button (Retry, Update app, Open settings). Empty states say what to do next (Share a link from any app).

## 7. Accessibility (testable)
48dp minimum touch targets [Web: developer.android.com accessibility]. A download card is one focus stop (merged semantics) with a click label ("Open file") and custom actions (Pause, Cancel, Delete). Icon buttons have a content description that states the result, not the look. Progress announced at milestones only (started, merging, done, failed), as a polite live region [K]. Contrast, large font (200%), TalkBack traversal, keyboard focus checked in screenshot tests and the T-sessions.

## 8. Visual system
Material 3 stable (Compose Material3 1.4.0 stable on 23 Sep 2026; 1.5.0 still alpha) [Web: developer.android.com release notes]. Dynamic color with a fixed fallback palette, dark/light/system, 8dp spacing, adaptive layout for wide screens (post-1.0). Adopt Expressive APIs only once stable. Original tokens and assets.

## 9. Acceptance rules
| Id | Rule | Verified by |
|---|---|---|
| U1 | Sheet shows presets and an enabled Download button with no network call | unit + screenshot test |
| U2 | Download enqueues and finishes the activity; `MainActivity` is not started | unit test (intent assertions) |
| U3 | Sheet state survives rotation and process death | unit test |
| U4 | Duplicate, no-link, multi-link, offline states render | screenshot tests |
| U5 | Foreground service starts from the visible sheet; notification visible; permission-denied path works | device (batched T1) |
| U6 | No ghost task in Recents after the sheet closes; source app stays in front | device (T1) |
| U7 | Cards: one focus stop, labels, 48dp, 200% font | screenshot + TalkBack (T1/T3) |
| U8 | Notification updates at most 1/s, actions work, completion opens the file | unit (throttle) + device |
