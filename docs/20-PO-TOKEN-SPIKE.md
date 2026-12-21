# 20. PO token spike (P2-6): research note, no code

Written 2026-12-19. Tags: [Code] read in this repo or the bundled yt-dlp 2026.10.26, [Web] found on the web (date given), [Judgment] mine.
Question: should YTDLP ever fetch YouTube "proof of origin" (PO) tokens itself? Short answer: **not now; measure first.**

## 1. What a PO token is [Web: yt-dlp wiki "PO Token Guide", read 19 Dec 2026]
- A parameter YouTube wants on requests from some clients. Today it matters for media downloads (GVS) and subtitles, depending on the client.
- Not needed for Premium accounts, and not for HLS live streams (iOS client excepted).
- A token is tied to a platform (a web token does not work for Android or iOS) and may expire in as little as 12 hours.
- yt-dlp takes one through the `po_token` extractor argument, or from a provider plugin (plugin framework, yt-dlp 2025.05.22 or newer). The guide's tip: a plugin that supplies the `mweb` client's GVS token.
- A token does not lift IP-based "sign in to confirm you are not a bot" blocks (bgutil README).

## 2. Do we need one today? [Code]
- Bundled yt-dlp 2026.10.26 default clients: `tv_samsung`, `visionos`, `web` (signed-in: `web_embedded`, `tv_samsung`, `web`).
- In its `_base.py` those three have no explicit "token required" entry. The file's default policy reads `required=False, recommended=True`. The clients that do say `required=True` for HTTPS and DASH are `mweb`, `android_vr` and `ios`.
- So an anonymous default resolve should not need a token. This is read from source, not proven live: only a real device resolve can show whether YouTube withholds formats anyway (`event=fail code=FORMATS_WITHHELD`).
- The app has no PO token feature. The log redactor already hides `po_token=` values (`LogRedactor`, tested).

## 3. Ways to get tokens
| Way | Needs | Fit for Android [Judgment] |
|---|---|---|
| bgutil provider (HTTP server or script) [Web] | Node 20+ or Deno 2+ (or Docker); yt-dlp plugin folder | No: our engine has Python and QuickJS, no Node/Deno, and no place for a server |
| rustypipe-botguard CLI [Web] | a stripped-down Deno + JSDOM binary | Would need an arm64 Android build we do not have |
| Browser-based plugin (`yt-dlp-getpot-wpc`) [Web] | a desktop browser | No |
| Hidden WebView running BotGuard (as NewPipe and LibreTube do) [Web: NewPipe PR 11955, LibreTube PR 7069] | the device WebView; JavaScript from BgUtils | Possible. Those apps generate WEB tokens only, and fall back to no token on any failure. Our consumer would be yt-dlp, fed through `po_token`; argument form `youtube:po_token=CLIENT.gvs+TOKEN` is in the bundled source |
| Owner pastes a token | nothing | Works but fragile (expires, platform-bound) and secret-handling is on the user |

## 4. If we ever build the WebView option: security gate (all must hold)
1. Off by default; a visible setting; no token ever leaves the device except in the request yt-dlp makes to YouTube.
2. The WebView lives in its own non-exported component, with a fixed allowlist of Google hosts, no cookies, no file or content access, no JavaScript bridge beyond one fixed callback.
3. Tokens held in memory only, discarded at 12 h or on failure; never written to the session log (redactor tests extended) or the Room database.
4. Any error returns "no token", never blocks the download, and backs off (NewPipe-style, minutes).
5. Fake-provider unit tests for expiry, failure and redaction; one device row in the matrix before it ships.
6. Written decision on terms and risk before coding: it runs Google-served script on the device and imitates a browser check.
Cost [Judgment]: roughly a week including tests; maintenance follows BotGuard changes.

## 5. Decision and triggers
- **Do nothing now.** Keep the current clients.
- Revisit when the T1 or later logs show `FORMATS_WITHHELD` or `HTTP_403_ON_MEDIA` on `web`-only formats for many links, or when yt-dlp changes the default clients to ones that require a token. The P2-4 extraction-health signal is the place to count this.
- The argument form is confirmed in the bundled source: `--extractor-args "youtube:po_token=CLIENT.gvs+TOKEN"` (`_video.py:3199`; subtitles use `.subs`). Still unproven on a device.
