# 19. Wrapper contingency: what if `youtubedl-android` stops (P2-5)

Written 2026-12-19. Facts are tagged [Code] (read in this repo or the cached AARs), [Web] (found on the web, date given) or [Judgment].
Nothing here changes the build. It says what to watch and what to do if the wrapper fails.

## 1. Where we depend on it [Code]
- `io.github.junkfood02.youtubedl-android` `library`, `ffmpeg` (and `common`), version 0.18.1, GPL-3.0, same license family as this app (ADR 0001).
- The app imports only three classes: `YoutubeDL`, `YoutubeDLRequest`, `FFmpeg`. All of them sit in `engine/YoutubeDlEngine.kt`, behind the `Engine` interface. Swapping the wrapper touches one file plus its tests.
- We override the bundled yt-dlp (2025.11.12) with our own asset, yt-dlp 2026.10.26, installed by `BundledEngineInstaller`. So a stale wrapper does not mean a stale yt-dlp.
- Only arm64-v8a is shipped today (`abiFilters`). The wrapper AAR carries four ABIs.
- Measured payload (cached AARs): `library` 59 MB (Python zip 12-14 MB per ABI, yt-dlp 3 MB), `ffmpeg` 135 MB (29-37 MB per ABI).
- SHA-256 of the cached 0.18.1 files (as Gradle stored them; not compared to Maven Central's own checksum files):
  - `library-0.18.1.aar` 579b5fb480892b1abc2b218c2089699d52759cc8d7ba256bf876453f0365faef
  - `ffmpeg-0.18.1.aar` 0a87ffa6cf912b0fe76c1a99b9107f543ee2f247935fae2c71f0822eb7bc5f49
  - `common-0.18.1.aar` e0c0530bdbdf203e1598e900085d3582e27360731872872f3a67f23a9b24c0b5

## 2. Is upstream alive? [Web]
- Last release 0.18.1 on 16 Nov 2025, about 13 months ago (GitHub releases and Maven Central listing). Version 0.18.1 added QuickJS.
- A contributor wrote in Nov 2026 that upstream "has been rather dormant" and that his pull requests went unanswered (issue #326 on the repo). One person's view, not a statement by the maintainers.
- Downstream apps still update to 0.18.1 and then replace yt-dlp themselves, as we do (several projects, Dec 2026).
- The "yt-dlp is older than 90 days" message is yt-dlp's own opt-in warning (`warn_when_outdated`), not a wrapper check [Code: found in the bundled 2026.10.26 and absent from the wrapper's classes]. It cannot stop our downloads. One downstream project closed its 0.18.1 bump citing that message; I found no such check in the library's classes, so it came from that project.
- Reported cost to watch: another app measured 15-20 s URL probing on YouTube, 65-85% of it spent in QuickJS challenge solving, because the wrapper always passes `--js-runtimes quickjs:` and yt-dlp 2026.12.12 keeps its player cache off (nyxel issue #26, 18 Dec 2026). One report, not reproduced here. Compare with our own resolve times in the T1 log (`event=timings`).

## 3. Options

| Option | What it is | Cost [Judgment] | Verdict |
|---|---|---|---|
| A. Stay and watch | Keep 0.18.1, override yt-dlp ourselves (P2-3 script) | none | **Default** |
| B. Vendor the Kotlin wrapper | Copy the 13 wrapper classes into the repo (GPL-3.0 allows it), keep the prebuilt native AARs | about 1 day: our use is 3 classes, and the Python and ffmpeg zips stay as they are | Do it if a yt-dlp change needs a wrapper change |
| C. Switch to a fork | See 3.1 | days, plus a per-ABI re-test | Not now |
| D. Rebuild natives | Build Python, QuickJS, ffmpeg and aria2 for each ABI ourselves | weeks; needs NDK build recipes we do not have yet; no estimate beyond that | Only if a CVE in the natives has no upstream fix |

### 3.1 Forks seen [Web, 19 Dec 2026]
- `dev.ffmpegkit-maintained:yt-dlp-android` 2.0.2 (and `-compat`), published 4 Jul 2026. MIT for the free tier. Python 3.13 through Chaquopy, so no extracted interpreter. ABIs: arm64-v8a and x86_64 only. No in-app yt-dlp updates (a new library release per yt-dlp bump). A paid Pro tier adds curl-cffi. One release, 2 GitHub stars, no dependent packages on the Maven listing. I could not confirm any activity after July from what I read.
  Against: one maintainer, one release, no armeabi-v7a (PLAN-v2 D5 plans to add it), a commercial tier, and I found nothing about an ffmpeg build. Not adopted.
- `android-development-tools/youtubedl-android-maintained`: GPL-3.0 on JitPack. Its README says Python 3.8 and "latest yt-dlp". Not evaluated further.
- An unnamed fork with TLS-related changes was mentioned in the same issue thread; not identified, so not assessed.

## 4. Triggers to leave option A
1. A yt-dlp release needs a wrapper change (for example a new JS runtime flag): go to B.
2. A security advisory hits Python, QuickJS or ffmpeg as bundled, and upstream has no release within 30 days: go to D for that component, or C if a fork already ships the fix.
3. A new Android version breaks starting the bundled binaries (see the 16 KB page-size lead in R83) and upstream does not fix it.
4. The Maven artifacts disappear. Before that, keep the AAR files and the hashes above in a release asset (P5).

## 5. Cheap steps now (no code)
- Keep Dependabot's weekly Gradle check on; a 0.19 release would show up there.
- Re-read this note at P5 (first public build) and when upstream's last release passes 18 months (May 2027).
- Open question for the owner: is armeabi-v7a really wanted (P5, D5)? It decides whether the Chaquopy fork stays a candidate.
