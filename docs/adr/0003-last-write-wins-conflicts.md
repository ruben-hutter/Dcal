# ADR 0003: Last-write-wins conflict resolution

- **Status:** Accepted
- **Date:** 2025-11 (recorded retroactively from the original implementation plan)

## Context

Dcal does two-way sync between a local Room store and a CalDAV server
(ADR 0004). Whenever the same event is edited on both sides between syncs, a
conflict arises: the server's ETag no longer matches the one we held when we
read the event. Field-level merging of iCalendar properties (and recurring
events with per-occurrence overrides) is complex, and a full manual-merge UI
is a significant amount of work that the MVP does not need to be useful.

## Decision

Resolve conflicts with **last-write-wins**, based on which side wrote most
recently:

- On push, sends `If-Match: <etag>`; on `412 Precondition Failed` the server
  version has changed underneath us, so the server version wins: re-pull the
  event and overwrite the local change.
- Every such conflict is logged (surfaced in sync results / debug output), so
  data loss is observable rather than silent.
- A manual-merge/conflict-review UI is explicitly deferred to a follow-up
  issue.

## Consequences

**Positive:**

- Simple, deterministic, and cheap to implement and reason about.
- Sync always converges without user intervention.
- Conflict logging gives us real-world data on how often conflicts actually
  happen before investing in merge UI.

**Negative:**

- A genuinely concurrent local edit can be overwritten (lost) — acceptable
  for a single-user calendar where true conflicts are rare.
- "Server wins" on 412 biases against offline edits made on the device;
  the log is the mitigation until a conflict UI exists.
