# PLAN v2: YTDLP for Android

Date: 29 Nov 2026. Supersedes `docs/01-PLAN.md` (mark it "superseded") and re-slices `docs/ROADMAP.md` §6.
Tags: [Code] read in the zip, [Docs] repo doc, [Web] search result this session, [K] general knowledge, verify before use, [I] inference.
Drop this in `docs/PLAN-v2.md` and `features.json` in the repo root. Nothing here changes app code.

## 1. Verdict

The plan is strong on safety and evidence (typed jobs, default-deny allowlist, evidence over exit codes, fail-closed recovery). Five weaknesses:

| # | Weakness | Evidence | Fix |
|---|---|---|---|
| 1 | Three layers sit on unproven device behaviour: Phase 1, 2A and 2B are all "NOT PASSED" on device | [Docs] `STATE.md` | Device gate (P1) before more features; automate what a phone currently proves (screenshots, UI tests) |
| 2 | Always-loaded context is too big: `STATE.md` is 210 lines / 24 KB against its own 60-line target; `AGENTS.md` 62 lines mixes universal and phase rules | [Code] line counts | Diet (P0-1) |
| 3 | Phases are too big for one agent run: 2D alone is four sub-phases; 2B has 6+ concerns | [Docs] `ROADMAP.md` | Slices: 1 concern, ≤5 files, 1 verify command |
| 4 | Order puts media tools before the #1 risk (YouTube extraction breaking) and before the release pipeline | [Docs] risk register | Engine resilience (P2) and release pipeline (P5) move earlier |
| 5 | Public-OSS basics are missing: no CONTRIBUTING, CODE_OF_CONDUCT, issue/PR templates, store metadata, formatter/static analysis | [Code] file list | P5 checklist |

Also: you referred to `docs/plan.md`; the real files are `01-PLAN.md` (stale: still lists WorkManager as planned, contradicts DR-005) and `ROADMAP.md`. Two plans of record break your own §5.12 rule. `PLAN-v2.md` becomes the only one; `ROADMAP.md` keeps decisions (DR-xxx) and research.

## 2. How to run AI efficiently (evidence-based)

What the research says [Web]:
- Anthropic's long-running-agent work: a JSON feature list, one feature per session, a progress file plus git history for handoff, and no "done" without a test. JSON resists accidental rewriting better than Markdown. (anthropic.com/engineering/effective-harnesses-for-long-running-agents)
- ETH Zurich evaluation of AGENTS.md: context files did not significantly improve success; they help mainly for non-standard practices; unnecessary requirements make tasks harder. (arxiv.org/abs/2602.11988)
- ContextCov: agents break written rules when context is saturated, so turn rules into executable checks. (arxiv.org/abs/2603.00822)

Rules for this repo:
1. **Unit of work = slice**: one concern, ≤5 files (≤3 for DeepSeek web batches, <600 lines output, per `DEEPSEEK_WORKFLOW.md`), one verify command, one `features.json` entry. A slice maps to 1-3 DeepSeek batches or one OpenCode `/next` loop.
2. **Phase = 3-8 slices + exit gate.** Phase spec ≤40 lines, inputs ≤5 files (your template is right; keep it).
3. **Always-loaded budget**: `AGENTS.md` ≤40 lines, universal and non-obvious rules only (security, clean-room, permissions, evidence). `STATE.md` ≤60 lines. Phase rules live in the phase spec, loaded only for that phase.
4. **`features.json` is the state machine.** Status: `todo` → `host_green` → `device_green`. Agents may set `host_green` only, and only with the verify output quoted. Only the owner sets `device_green`, with an evidence path. This turns "never claim device pass" into a checkable rule (`tools/check_repo.py` validates it).
5. **Gates over prose.** If a rule can be a script or test, make it one: formatter, lint, contract-sync tests, allowlist test, line-count check for STATE/AGENTS.
6. **Just-in-time planning.** Only the next phase is planned in slice detail. Later phases stay as goals, because yt-dlp, Android and library facts go stale in weeks. The Claude phase brief (verified versions, issues) is written right before each phase, as you already do.
7. **Two strikes.** After two failed attempts at one slice, stop, write a research note, ask the owner. No speculative fixes (your Phase 1 rule, made global).
8. **Fresh-context review.** After each phase, a separate session reviews the diff only (`/review`), not the whole repo.
9. **Session ritual**: `bash tools/sandbox/setup.sh`, then `python3 tools/check_repo.py --next --have <needs you can satisfy>` prints the next slices. End: ≤10-line progress note, update `features.json`, `bash tools/sandbox/make-delivery.sh <phase> "<msg>"`.
10. **Roles**: Claude = phase brief, slice cuts, review and polish. DeepSeek/GPT = implement slices. Owner = device gates and decisions. One source of truth (`features.json` + `STATE.md`) for both pipelines.

### Execution model (decided 29 Nov): one phase per Claude web chat
The owner uploads the repo zip (plus toolchain zip parts when needed); Claude works the phase's slices in its sandbox, verifies, and returns the full zip and a one-line git command. Details: `docs/WORKFLOW-CLAUDE-WEB.md`.
- The sandbox has no internet in bash, so each slice carries `needs` in `features.json`: `none` (docs/scripts), `toolchain` (JDK, SDK, Gradle offline cache), `new-deps` (adds or bumps a dependency: two-step, workflow doc §5), `owner` (device or decision).
- Without toolchain parts Claude may only do `needs=none` slices and must label everything else untested.
- Device tests are batched: only at gates (P1, P4, P8) or for risky changes, one session per phase at most, via `docs/evidence/device-backlog.md` (workflow doc §7).
- The sandbox is lean: compile + unit tests only. Lint, APK builds, R8 and all device tests are the owner's (PC or CI); Claude labels them untested and the owner reports back logs, screenshots and felt issues.

## 3. Phase map (new order)

| Phase | Goal | Maps to old | Gate | Verified by |
|---|---|---|---|---|
| **P0 Foundations** | Lean context, state machine, quality gates, UI test harness | new + Phase R | Line budgets pass, gates green in CI | host |
| **P1 Device gate** | Turn "implemented" into "accepted" for Phase 1/2A/2B. P1-1 (matrix prep) runs early; the owner session T1 runs after P3b so one install covers everything | Phase 1 close-out | `docs/evidence/device-matrix.md` filled | owner |
| **P2 Engine resilience** | Survive YouTube changes without runtime code | 2F (pulled forward) | Refresh runbook works from clean checkout; error mapping from real warning text | host |
| **P3 Reliability finish** | A queue you can trust under kill/cancel/low disk | 2B remainder | Race tests green; measurement table | host + owner |
| **P3b Quick share sheet + progress notification** | Share from any app -> quick sheet over it -> Download -> background download with a progress notification (owner request 2 Dec) | new, `docs/17-UX-SPEC.md` | U1-U4 and throttle tests green on host; device rows batched into T1 | host (device in T1) |
| **P4 Multi-site evidence** | "unknown" → dated evidence per site | 2C | Every claimed site has dated evidence | owner samples |
| **P5 Release pipeline + OSS hygiene** | Signed, checksummed, contributor-ready; ship 0.x previews | part of Phase 3 | A tagged pre-release is built, signed, verified | host + owner |
| **P6 Media tools** | Desktop parity | 2D-1..4 | Per sub-phase, see §5 | host + owner |
| **P7 App self-update** | Notify and install a newer APK | 2G | Fail-closed tests; device install | host + owner |
| **P8 Hardening → 1.0** | A11y, baseline profile, ABI, final matrix | Phase 3 | Definition of Done (ROADMAP §8) | owner |
| **P9 Candidates (post-1.0)** | Browser/session (2E), photo posts (2H), Media3, tablet | 2E, 2H, 4 | Separate go/no-go | owner |

Why this order:
- **P1 first** because each unverified layer multiplies the cost of finding a bug later. P2 is host-testable, so it can overlap with P1 while the owner tests.
- **P2 before P6**: media tools are worthless if YouTube extraction fails. Multi-site breadth (P4) is your resilience.
- **P5 before P6/P7**: pre-release builds on GitHub put the app on more real devices. Real-device feedback is your scarcest resource; the community can fill the matrix.
- **2E/2H after 1.0 by default**: highest risk (WebView threat model, Google sign-in rejection, unsupported photo posts) and only needed for login-gated sites. The owner may promote them; the DR-007 threat-model gate stays.

## 4. Slice detail for the next phases (P0-P3)

### P0 Foundations (host-only, 8 slices; delivered as two zips, see `docs/phases/P0.md`)
| Slice | Task | Verify |
|---|---|---|
| P0-0 | Sandbox baseline: offline build with the owner's toolchain parts; record test/lint counts | `./gradlew --offline testDebugUnitTest lintDebug` |
| P0-1 | **Done 29 Nov.** Docs diet: `STATE.md` ≤60 lines (history to `PROGRESS.md`, APK hashes/sizes to `docs/evidence/`), `AGENTS.md` ≤40 lines, mark `01-PLAN.md` superseded, rotate `PROGRESS.md` (123 KB) into `docs/archive/` | script checks line budgets |
| P0-2 | **Done 29 Nov.** `features.json` + stdlib `tools/check_repo.py` (schema, line budgets, "device_green needs an existing evidence file" rule, README index) with 5 tests. `verify_handoff.py` is legacy (needs PyYAML, expects old CI job names) | `python3 tools/check_repo.py` |
| P0-3 | Formatter + static analysis (Spotless/ktlint, detekt with baseline), run in CI. Versions: TODO(verify). `AGENTS.md` restricts workflow edits, so the owner approves this one | `./gradlew spotlessCheck detekt` |
| P0-4 | UI test harness: Compose UI tests plus screenshot tests (Roborazzi or Paparazzi, TODO(verify) current versions) for Home / Downloads / Library states in dark, light and large font. Owner reviews PNGs instead of a phone | `./gradlew test`, PNGs in `docs/evidence/screens/` |
| P0-5 | Release-build smoke: minified `assembleRelease` in the manual CI job, with keep rules for `youtubedl-android` and its JSON/reflection users. R8 breakage is the classic late surprise; moving it here avoids a Phase 8 shock | build succeeds; launch check goes into P1 matrix |
| P0-6 | Toolchain bump in one verified batch: the 7 deleted Dependabot proposals (AGP 9.5.2, Gradle 9.9.1, Compose BOM 2026.11.01, 4 Actions). Pin Actions by commit SHA | full tests + lint green |
| P0-7 | Decision note: keep `HomeController` (plain class + `configChanges`) or move to AndroidX ViewModel. Default: no migration without a failing test | `docs/decisions/0002-*.md` |

### P1 Device gate (owner-run, agent-prepared)
- Agent produces `docs/evidence/device-matrix.md`: one row per unproven item from `STATE.md` (sound on new files, second quality preset, long download backgrounded/locked, Cancel cleanup, process kill, low space, share targets, Gallery/Files visibility, light theme + large text + TalkBack, Wi-Fi-only override, batch queue buttons, parallel chips, startup sweep, minified release launch).
- Each row: exact steps, expected on-screen result, **the exact log line to look for**. Owner installs once, runs all rows, shares one session log.
- Agent triages the log by `grep` only. Each failure becomes one slice with a regression test. Unclear cause → research note, not a guess.
- Exit: every row pass / fail / untested with app stamp, yt-dlp version and device. Two devices (Android 10 plus one 14+).

### P2 Engine resilience (host-only, 6 slices)
| Slice | Task | Verify |
|---|---|---|
| P2-1 | Fixture corpus of real yt-dlp warning/error text (JS runtime missing, signature failure, SABR/PO token, bot gate, 403) → map to `ErrorCode` | fixture tests |
| P2-2 | Engine version floor: show bundled yt-dlp/EJS in Diagnostics, flag "outdated" below a floor constant (see §6) | unit tests |
| P2-3 | `tools/refresh-engine.py`: fetch the official release, verify against the published SHA-256 file, **refuse if the checksum is missing or mismatched**, rebuild, run offline selector checks. Previous APK = rollback | run from clean checkout |
| P2-4 | Local health signal from the last N outcomes (no network). Banner: "Extraction is failing lately, update the app". Room schema change → migration note + test | unit + schema tests |
| P2-5 | Wrapper contingency note: track `youtubedl-android` releases; evaluate a community-maintained `yt-dlp-android` fork (lead only: a compat-shim package dated Jul 2026 exists on Maven [Web, verify license and activity]); vendoring cost estimate | doc only |
| P2-6 | PO-token provider spike: research note only, own security gate | doc only |

### P3 Reliability finish (host + owner, 5 slices)
| Slice | Task | Verify |
|---|---|---|
| P3-1 | Race/kill test table with `FakeEngine`: cancel during each stage, process death between stages, duplicate share, late callbacks, malformed partial state | tests |
| P3-2 | Peak-disk accounting in `StorageBudget` (staging + merge + published copy) | tests |
| P3-3 | Queue controls still missing: start one, reorder (roadmap 2B scope) | tests |
| P3-4 | Self-test records extraction time, transfer speed, battery delta and peak disk as key=value lines, so the owner only runs it and shares the log | tests + one device run |
| P3-5 | Measurement table (Android 10 plus 14+), concurrency default decision | owner |

## 5. Later phases (goals only, detail when briefed)

- **P4 Multi-site:** one slice per site (9). Tooling slice first: `tools/site_matrix.py` validates `sites.json` (dated evidence, status enum) and generates the README table. Never commit personal URLs or account data. UI: "Tested" vs "Best effort".
- **P5 Release + hygiene:** signed CI release (your env-var scheme), `SHA256SUMS`, versionCode from tag, Keep-a-Changelog, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue forms (bug form asks for the in-app diagnostic report), PR template, `fastlane/metadata/android/en-US/` for F-Droid/IzzyOnDroid [K, verify layout], screenshots in README, privacy and legal notice page, license report, reproducible-build notes, pre-release channel `0.x`. Decide ABI splits (OD-3). Disclose AI-assisted development in the README. Keep Dependabot, but with a monthly "verified bump" slice instead of leaving PRs.
- **P6 Media tools:** each sub-phase is a chain of tiny typed-job slices. Template for every slice: `DownloadRequest` field → allowlist entry → validator test → command fixture → `TaskPhase` addition with migration note and recovery test. Order: 2D-1 audio conversion + compatibility mode + speed limit; 2D-2 playlists/batch; 2D-3 trim/subtitles; 2D-4 SAF folder + duplicate skip.
- **P7 Self-update:** as ROADMAP 2G, plus: pin the expected signing-certificate digest in code and compare it before the installer hand-off; separate `github` and `fdroid` flavors with the updater disabled in the F-Droid one [K: F-Droid policy on self-updating apps, verify before submitting].
- **P8 Hardening:** TalkBack/large text/contrast/touch targets, baseline profile + macrobenchmark, battery numbers, final two-device matrix.
- **P9 Candidates:** only after 1.0 and only with the written threat model (2E) or the spike result (2H).

## 5b. Product additions from the 2 Dec research
- **UX and flow:** `docs/17-UX-SPEC.md` is the spec (share quick sheet as a separate translucent activity, honest progress, one-recovery-button errors, accessibility rules U1-U8). Phase `P3b` builds it; the spec's acceptance rules become tests.
- **Optimization and QoL:** `docs/18-OPTIMIZATION-AND-QOL.md` (release-build performance rules, baseline profile, throttled progress, MoSCoW backlog mapped to P3b/P6/P8/P9).
- **Trade-off, stated plainly:** batching device tests (one session T1 after P3b) means P0, P2, P3 and P3b stack up host-only. Mitigation: host tests, screenshot tests, and device-backlog rows written as each risky slice lands. If T1 finds a foundational bug, it costs more than an early smoke test would have; the owner may call an early smoke test at any time.
- **Already decided, not reopened:** UIDT/WorkManager are not adopted (DR-005; analysis in `docs/ROADMAP.md`).

## 6. Security and supply-chain additions [Web unless tagged]

- yt-dlp security fixes in 2026: CVE-2026-50574 (arbitrary code execution via manifest downloads with aria2c, fixed in 2026.06.09) and CVE-2026-55404 (command injection through `--write-link` output, fixed in 2026.07.04); other downstream projects also list CVE-2026-50019 and CVE-2026-50023 as fixed by 2026.08.19 (I did not find details for those two). Your bundled 2026.10.26 is newer than all of these. Actions: set the version floor (P2-2) to the newest security-fix release at that time; add an allowlist test that `--write-link` and external-downloader options cannot be reached; keep `--ignore-config` and `--exec` blocked [Code: already in `blocked_always`].
- Checksum verification must **fail closed**. One downloader project's security release fixed a path where yt-dlp installed unverified when the checksum file could not be fetched (OmniGet 0.7.7). Your updater and refresh script should refuse in that case.
- Developer verification: Google's page lists enforcement from Sep 2026 in Brazil, Indonesia, Singapore and Thailand and broader rollout in 2027+; F-Droid's open letter advises against registering. Not urgent for a Pakistan-based owner today, but decide OD-6 before the first public release and re-check Google's page then.
- Pin GitHub Actions by commit SHA; publish checksums; keep permissions minimal; no analytics (already DR-003).

## 7. Decisions needed from you

| Id | Question | Needed by | Recommendation |
|---|---|---|---|
| D1 | Approve the new phase order (§3) | now | Yes |
| D2 | Approve workflow edits for formatter/analysis/R8 smoke (P0-3, P0-5) | P0 | Yes, one reviewed change |
| D3 | Ship public 0.x pre-releases after P5 to widen device coverage | P5 | Yes, labelled preview |
| D4 | Defer 2E/2H to post-1.0 | P5 | Yes unless login-gated sites are a launch requirement |
| D5 | ABI splits and developer verification (OD-3, OD-6) | P5 | Add armeabi-v7a; decide registration deliberately |

## 8. Honesty box

- I read the zip only: `01-PLAN.md`, `ROADMAP.md`, `STATE.md`, `AGENTS.md`, `DEEPSEEK_WORKFLOW.md`, the phases template, CI file, `opencode.jsonc`, `build.gradle.kts` and the file list. I did not open the desktop repo, read `PROGRESS.md`/`RESEARCH-LOG.md` in full, or build/run anything (network disabled in my sandbox).
- Web findings come from search snippets, not full-page reads. Library versions (Spotless, detekt, Roborazzi/Paparazzi) are not checked: `TODO(verify)` in each phase brief.
- The CVE list and the fork lead are secondary; verify on the advisories and Maven before acting.
