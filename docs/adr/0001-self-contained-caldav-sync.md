# ADR 0001: Self-contained CalDAV sync

- **Status:** Accepted
- **Date:** 2025-11 (recorded retroactively from the original implementation plan)

## Context

Dcal aims to be a single-app replacement for Google Calendar on Android, with
events living on the user's own Nextcloud (or any CalDAV server). Android
already has two ways to get calendar data onto a device:

1. **DAVx5** — a third-party app that syncs CalDAV into the system Calendar
   Provider; Dcal would then read/write via the provider API.
2. **System Calendar Provider directly** — same provider API, but we would
   still need our own CalDAV transport to feed it.

Both routes make Dcal's core feature (two-way CalDAV sync) depend on another
app's behaviour or on the provider's lowest-common-denominator data model.
Additionally, the best open-source references in this space (Etar, DAVx5,
Fossify) are GPLv3, while Dcal is MPL-2.0 — we cannot copy their code, only
link against the same permissively-licensed libraries.

## Decision

Dcal speaks CalDAV and iCalendar directly to the server and keeps all data in
its own local Room database:

- A self-contained CalDAV client (hand-rolled on OkHttp: discovery via
  RFC 6764, `sync-collection` REPORT per RFC 6578, GET/PUT/DELETE with ETags
  per RFC 4791).
- No dependency on DAVx5, and no use of the system Calendar Provider.
- The app is a complete, standalone calendar — install Dcal, add an account,
  done.

## Consequences

**Positive:**

- Full control over sync semantics, conflict handling, and the data model —
  no translation losses through the provider API.
- Works out of the box without requiring users to install and configure a
  second sync app.
- Keeps the MPL-2.0 license story simple: nothing is derived from GPLv3 code.

**Negative:**

- We own the full CalDAV implementation burden (protocol subset, quirks of
  individual servers).
- Events synced by Dcal do **not** appear in other Android apps that read the
  system Calendar Provider, and vice versa.
- No reuse of DAVx5's battle-tested edge-case handling; server compatibility
  issues are ours to fix.
