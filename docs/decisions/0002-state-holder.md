# ADR 0002 — Keep `HomeController` as the state holder (no AndroidX ViewModel migration)

- Status: accepted (default of `docs/PLAN-v2.md` P0-7: no migration without a failing test)
- Date: 2026-12-17
- Deciders: Claude web chat (P0), owner may overrule
- Related: `docs/PLAN-v2.md` §4 P0-7, `docs/17-UX-SPEC.md`, `docs/phases/P3b.md`

## Context
`HomeController` is a plain class with a `StateFlow<HomeState>`. It is not owned by the Activity: `YtdlpApplication.sessions`
(`SharedSessionOwner`) creates one `DownloadSession` per process, which holds the controller, and both `MainActivity` and
the foreground-service admission attach to it (`MainActivity.onCreate`, `YtdlpApplication` foreground `retain`).
The session closes (`home.close()`, scope cancelled) when the last owner detaches.
The manifest handles `orientation|screenSize|smallestScreenSize|keyboardHidden|uiMode|density` itself, so those do not recreate the Activity.
(Read from code on 2026-12-17; not reproduced on a device.)

## Decision
Keep `HomeController` and `SharedSessionOwner`. Do not move to a ViewModel now.

## Why
- PLAN-v2 framed the choice as "plain class + `configChanges`" versus ViewModel. The real owner is process-scoped and shared with the foreground
  service. A ViewModel is Activity-scoped, so it cannot own state the service must keep alive; it could only wrap the same session.
- 379 host tests (Gradle sandbox, 17 Dec) exercise the controller with a fake `Engine`; a rewrite would put them at risk for no proven defect.
- P3b adds a second Activity (the share sheet). It needs the same process-scoped session, which `SharedSessionOwner.attach()` already provides.

## Known gap (not a failing test yet)
Configuration changes not listed in `configChanges` (font scale, locale, `screenLayout`) recreate the Activity. `onDestroy` detaches; if no
download service is attached (idle, RESOLVING, CHOOSING), the session closes and that state is lost. During a download the service keeps it.
Action: device-backlog row, plus a `SharedSessionOwner` test if the P1/T1 session confirms it. Cheapest fix if needed: add `fontScale|locale|layoutDirection|screenLayout`
to `configChanges`, or keep the attachment in a ViewModel that outlives recreation. Neither is done now.

## Consequences
- No code change. Revisit only if T1 shows lost chooser state after a font-size or language change, or if P3b-7 (state saving) needs a retained holder.
