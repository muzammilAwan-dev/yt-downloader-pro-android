# Device backlog (batched checks for the next owner session)
Claude appends one line per unproven risky change; the owner runs them all in one session (docs/WORKFLOW-CLAUDE-WEB.md section 7). Move cleared lines to a dated evidence file.

| Slice | What to look at | Expected | Log line to find |
|---|---|---|---|
| P3b-1 (planned) | Share from Chrome, YouTube, Instagram, Telegram -> YTDLP | Quick sheet appears over the source app; YTDLP main app does not open | - |
| P3b-1 (planned) | Back, Home, recents, rotate while the sheet is open (also on the Infinix) | Sheet closes cleanly; no ghost YTDLP task in Recents; source app stays in front | - |
| P3b-2 (planned) | Open the sheet on a slow or offline network | Presets and Download usable at once; details arrive later or "Waiting for network" | - |
| P3b-4 (planned) | Tap Download (notification permission granted, then denied) | Toast, back in source app, download runs; denied path shows the hint, download still runs | - |
| P3b-5 (planned) | Notification actions during a long download | Progress updates about once a second; Pause, Cancel work; completion opens the file | - || P0-5 | Install the minified release build (`assembleRelease`, signed locally), share a link, resolve formats, download one video | Launches; engine init ok; file saved. A crash in `ZipUtils.unzip` or JSON parsing means a missing keep rule | `engine_init`, `session_start`; logcat `AndroidRuntime` |
| P0-7 | While idle or on the chooser, change system font size (or language), return to YTDLP | State is kept. If the link/chooser is gone, ADR 0002 "known gap" is real | `session_stop` then `session_start` right after `ACTIVITY_DESTROY` |
| P1 (R83 lead) | Run a download that needs ffmpeg on an Android 15+ device with 16 KB pages | Merge works. `program alignment (4096) cannot be smaller than system page size` in the log means the bundled ffmpeg needs a rebuild | `CANNOT LINK EXECUTABLE` |
