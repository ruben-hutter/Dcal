# ADR 0004: Offline-first local Room store as source of truth

- **Status:** Accepted
- **Date:** 2025-11 (recorded retroactively from the original implementation plan)

## Context

A calendar app must open instantly, work offline (tunnels, planes, server
downtime), and render month/week/day views over large date ranges. Talking to
the CalDAV server from the UI would make every screen network-dependent and
slow. Equally, edits made offline must survive and eventually reach the
server.

## Decision

The local Room database is the **source of truth for the UI**:

- All reads (views, search) go through repositories backed by Room; the UI
  never touches the network.
- All writes (create/edit/delete) land in Room immediately, flagged `dirty`
  (needs push); deletes leave tombstones (`deleted = true`).
- A background two-way sync (WorkManager — periodic plus expedited on app
  open/after edits) reconciles Room with the CalDAV server, per the sync
  design in `docs/architecture.md` and the conflict policy in ADR 0003.

## Consequences

**Positive:**

- UI is instant and fully functional offline; the calendar is usable with the
  server unreachable.
- One read path for all screens simplifies ViewModels and testing (fake/in-memory
  repositories).
- `dirty`/tombstone flags make the push side of sync declarative: "push
  everything flagged, in order".

**Negative:**

- Local and server state can diverge for the sync interval (default 30 min);
  freshness depends on sync scheduling.
- The sync layer must handle bidirectional reconciliation and conflicts
  (ADR 0003) rather than one-way caching.
- Event data is stored twice (server + Room); schema changes require Room
  migrations.
