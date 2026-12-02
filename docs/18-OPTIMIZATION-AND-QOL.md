# 18. Optimization and quality-of-life (2 Dec 2026)

Tags: [Web] researched 2 Dec 2026, [Docs] repo, [K] general knowledge, verify. Targets marked TODO(measure) are measured in P3/P8, not assumed.

## 1. Performance rules
1. **Release is what counts:** measure release builds with R8; debug exaggerates cost. [Web: developer.android.com compose performance] (P0-5, P8)
2. **Baseline Profile** for cold start, share sheet open and list scroll; Compose ships a default profile but an app-specific one is recommended. [Web: same] (P8)
3. **Lists:** stable `key` and `contentType` in every lazy list; defer state reads (lambda modifiers, `drawBehind`), `derivedStateOf` for rapidly changing state. [Web: same]
4. **Progress without recomposition storms:** the service throttles to 1 update/s; the UI collects at 4 Hz at most with `collectAsStateWithLifecycle`; a percent change must not recompose the whole card (read progress in a lambda or draw phase). [K]
5. **Stability:** strong skipping is on by default; do not sprinkle `@Immutable`/`@Stable` or `ImmutableList` without a measurement. [Web: developer.android.com Compose performance skill]
6. **Startup:** engine (Python, yt-dlp) initialises lazily on the first task, never on app or share-sheet open. Room and file work off the main thread.
7. **Size:** arm64-first, R8 shrink and resource shrink; bundled engine dominates APK size, so report size per release in the changelog (P5, P8). TODO(measure).
8. **Storage:** MediaStore with `IS_PENDING`, no extra copy of the finished file, peak-disk accounting (P3-2).
9. **Battery and network:** no wake lock unless proven (AGENTS); network callback for Wi-Fi-only; no polling loops; foreground service only while tasks run.
10. **Tooling:** Macrobenchmark + baseline profile module (P8); Google publishes agent "skills" for Compose performance (`developer.android.com/agents/skills`); read the page via web search when briefing a phase, installing it in the sandbox is not possible. TODO(verify)

## 2. Quality-of-life backlog (MoSCoW, mapped to phases)
Ideas are behaviour references only; no code, names or assets from other apps (DR-004). Competitor feature lists: YTDLnis and Seal [Web: github.com/deniscerri/ytdlnis, github.com/junkfood02/Seal, f-droid.org].
| Priority | Item | Phase |
|---|---|---|
| Must | Quick share sheet, background download, progress notification with Pause/Cancel/Retry (doc 17) | P3b |
| Must | Error recovery buttons from the taxonomy; Wi-Fi-only; retry with backoff | P3, P3b |
| Must | Library: open, share, delete with Undo, search, sort | P3b / P5 |
| Should | Paste button + link detection when the app opens (no background clipboard monitoring) | P3b |
| Should | Playlist: select items, edit per item, common format | P6-2 |
| Should | Audio: embed metadata and thumbnail; subtitles embed/save; speed limit | P6-1, P6-3 |
| Should | Cut by timestamps or chapters; split by chapters | P6-3 |
| Should | Schedule or "download later on Wi-Fi/charging" (our queue, not WorkManager, DR-005) | P6 |
| Should | Theme options: dynamic color, dark/light/system, high contrast, hide thumbnails | P5-P8 |
| Could | SponsorBlock category skip (needs allowlist entry and network note) | P6 candidate |
| Could | Settings backup/restore; command templates for power users | post-1.0 |
| Could | Translations via a hosted tool; tablet/adaptive layout; quick-settings tile | post-1.0 (P9) |
| Won't | Ads, analytics, broad storage permission, background clipboard monitoring, silent install | never (DR-003, DR-009) |

## 3. Differentiators worth protecting
Minimal permission set (competitors list broad storage access) [Web: F-Droid listings]; evidence-based site claims (P4); fail-closed updates (P7); one-tap share flow; honest, stage-aware progress; no runtime code download (DR-008).
