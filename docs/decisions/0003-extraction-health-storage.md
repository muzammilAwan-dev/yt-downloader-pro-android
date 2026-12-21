# ADR 0003 — Local extraction-health signal and Room schema v2 (P2-4)

- Status: accepted, 2026-12-19. Related: `docs/PLAN-v2.md` P2-4, ADR 0002, DR-003 (no analytics).

## Decision
Record the outcome of each "find formats" attempt in a new Room table and show a Home banner when extraction keeps failing for engine-side reasons.
Nothing leaves the device; there is no network call and no analytics.

## What is stored
Table `extraction_outcomes`: `id`, `atMs`, `ok`, `code` (an `ErrorCode` name, null on success). No link, title, account or device data. The newest 50 rows are kept.

## Rule (`ExtractionHealth`)
Look at the last 7 days and the newest 10 counted attempts. Only successes and `ENGINE_OUTDATED`, `JS_RUNTIME_MISSING`, `FORMATS_WITHHELD` count; offline, unavailable, geo, bot-gate, timeout and cancel are ignored.
Degraded when at least 5 attempts count, at least 70% of them failed, and the newest one failed. One success clears it at once.

## Migration note (database 1 -> 2)
- `MIGRATION_1_2` only creates the new table; `tasks` is untouched. The database builder registers it explicitly and there is no destructive fallback.
- Tests (Robolectric, SDK 35, no device): a version-1 file built from the exported `schemas/.../1.json` with a task row opens through Room with the migration, the task survives, and Room's own schema check accepts the result;
  the migration SQL equals the exported `2.json` table definition; opening version 1 without the migration is refused (never wiped).
- Rollback: an older APK cannot open a version-2 database. Installing an older build over this one needs "clear data" or a fresh install. Say so in release notes if a downgrade is ever advised.
- Not device-tested: add the migration to the T1 session (device-backlog row).
