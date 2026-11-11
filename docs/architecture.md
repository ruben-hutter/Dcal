# Dcal — Architecture

> How the app is built. Decisions with rationale live in [`docs/adr/`](./adr/);
> forward-looking work lives in GitHub Issues (see
> [`docs/agents/issue-tracker.md`](./agents/issue-tracker.md)).

## Vision & scope

Dcal is a self-contained Android calendar app that talks CalDAV/iCalendar
directly to Nextcloud (or any CalDAV server), with a UI modeled on Google
Calendar mobile. Kotlin + Jetpack Compose + Material 3. MPL-2.0, min SDK 29.

The MVP has shipped: month/week/day views, event create/edit/delete, two-way
CalDAV sync, periodic background sync plus sync-on-app-open,
reminders/notifications, full-text search, and multiple accounts with
per-calendar visibility toggles.

Known gaps (e.g. recurrence expansion in the views, reminder/recurrence
pickers in the editor, ICS import/export, Material You) and all post-MVP
features (widgets, attendees/RSVP, tasks, OAuth2, …) are tracked as
`enhancement`/`bug` issues in GitHub Issues rather than enumerated here.

## Standards & libraries

| Concern | Choice | License |
|---|---|---|
| Calendar data format | **iCalendar — RFC 5545** (+ RFC 7986 extensions) | open std |
| Sync protocol | **CalDAV — RFC 4791** subset: RFC 6764 discovery, RFC 6578 `sync-collection`, ETag-based GET/PUT/DELETE | open std |
| CalDAV / HTTP client | **hand-rolled on OkHttp** (`data/remote/CalDavClient` + `CalDavXml`) | Apache-2.0 |
| iCalendar parse/serialize | **ical4j** (`org.mnode.ical4j`) + `ICalendarMapper` | BSD-3 |
| Local DB | Room | Apache-2.0 |
| Background sync | WorkManager + Hilt-Work | Apache-2.0 |
| Reminders | AlarmManager + NotificationManager | platform |
| DI / UI / state | Hilt, Compose BOM, Material 3, Navigation-Compose | Apache-2.0 |
| Settings persistence | DataStore (in the version catalog; not yet wired up) | Apache-2.0 |
| Credential storage | `androidx.security:security-crypto` (EncryptedSharedPreferences) + Android Keystore | Apache-2.0 |
| Logging | Timber (debug builds only) | Apache-2.0 |

> **Licensing note:** Google Calendar Android is not open source. Etar /
> DAVx5 / Fossify are GPLv3 — we do not copy their code. Dcal links only
> against MPL/BSD/Apache-licensed libraries, which keeps it MPL-2.0. This is
> also why the CalDAV client is written from scratch on OkHttp instead of
> reusing dav4jvm-class vendored code.

## Architecture

Clean layered architecture in a single Gradle module (`app/`); split into
modules later only if compile times or ownership boundaries demand it.
Actual current tree under `app/src/main/java/com/dcal/`:

```
├── DcalApp.kt                @HiltAndroidApp entry point
├── MainActivity.kt           single activity, Compose content
├── ui/                       Compose UI (no data concerns — see rule below)
│   ├── theme/                Material 3 colors, type, shapes
│   ├── navigation/           DcalNavHost, top-level destinations/routes
│   ├── calendar/             CalendarScreen + ViewModel; custom layouts:
│   │                         MonthView/MonthGrid, TimeGridView (Week & Day)
│   ├── editor/               EventEditorScreen + ViewModel (create/edit)
│   ├── search/               SearchScreen + ViewModel
│   └── settings/             SettingsScreen + ViewModel (accounts, sync now)
├── domain/
│   └── model/                Account, Calendar, Event, RecurrenceRule, Alarm,
│                             EventStatus, Geo, ExceptionOverride
├── data/
│   ├── local/                Room: DcalDatabase, entities, DAOs,
│   │                         converter/ (JSON + enum converters), mappers
│   ├── remote/               CalDavClient + CalDavXml (OkHttp), CredentialStorage
│   │                         (encrypted), model/ (CalDav DTOs)
│   ├── sync/                 SyncCoordinator: pull + push, conflict handling
│   ├── ical/                 ICalendarMapper: Room entity ↔ ical4j VEVENT
│   └── repository/           AccountRepository, CalendarRepository,
│                             EventRepository
├── notifications/            AlarmScheduler, EventReminderReceiver,
│                             BootReceiver (reschedule on boot),
│                             NotificationHelper (channels)
├── workers/                  SyncWorker (periodic + expedited one-shot)
└── di/                       Hilt modules (App, Database, Network)
```

Differences from the original sketch worth knowing: there is no
`domain/usecase/` layer — use-case logic lives in repositories and the
`SyncCoordinator`, and ViewModels call repositories directly. There is no
`data/prefs/` yet; DataStore is a catalog entry awaiting a settings-persistence
feature.

**Key rule (also cited in AGENTS.md):** keep `ui/` free of data concerns;
everything data-access flows through repositories in
`com.dcal.data.repository`.

## Local data model (Room)

Verified against `app/src/main/java/com/dcal/data/local/entity/`. Schema
version 1; export JSON lives under `app/schemas/` for migration testing.

- **`AccountEntity`** (`accounts`) — `id`, `name`, `baseUrl`, `username`,
  `encryptedSecret`, `principalUrl?`, `authType` (`BASIC`; `OAUTH2`
  reserved — ADR 0002). Unique index on `(baseUrl, username)`.
- **`CalendarEntity`** (`calendars`) — `id`, `accountId` FK (cascade delete),
  `url` (collection URL), `displayName`, `color?`, `description?`,
  `syncToken?` (RFC 6578), `ctag?`, `supportsVEvents`, `isVisible`,
  `lastSyncAt?`, `lastSyncError?`. Unique index on `(accountId, url)`.
- **`EventEntity`** (`events`) — `id`, `calendarId` FK (cascade delete),
  `uid` (iCalendar UID), `url` (CalDAV href), `etag?`, `summary`,
  `description?`, `location?`, `geoLat?`/`geoLng?` (GEO split into columns),
  `dtStart`, `dtEnd`, `allDay`, `tzId?`, `rrule?`, `exdatesJson`,
  `rdatesJson` (JSON lists), `status` (enum), `organizer?`, `color?`,
  `lastModified?`, `alarmsJson` (`[ {minutesBefore, method} ]`), `rawIcs?`
  (full VEVENT for round-trip fidelity on edit), `dirty` (needs push),
  `deleted` (tombstone).
- **`ExceptionEntity`** (`event_exceptions`) — override for a single
  occurrence of a recurring event (RFC 5545 RECURRENCE-ID): `parentEventId`
  FK, `recurrenceIdMillis`, `overrideEventId` FK pointing at a full
  `EventEntity` row whose fields replace that occurrence. Unique index on
  `(parentEventId, recurrenceIdMillis)`.

Indices on `events`: `(calendarId, dtStart)`, `(uid)`, `(calendarId, dirty)`.

**Time handling:** `dtStart`/`dtEnd` are epoch-millis in the event's original
timezone alongside `tzId`. Range queries run against the raw millis; results
are re-expanded to the user's display timezone at render time. All-day events
use `VALUE=DATE` and the `allDay` flag, with millis at midnight in the event's
TZ.

## Sync design

Two-way sync between the Room store (source of truth for the UI — ADR 0004)
and the CalDAV server, orchestrated by `SyncCoordinator` per calendar.
Conflicts resolve last-write-wins with logging (ADR 0003).

**Pull (server → local)** — prefer RFC 6578 `sync-collection` REPORT
(Nextcloud supports it):

1. POST `sync-collection` with the last stored `syncToken` → server returns
   changed hrefs + new token.
2. For each changed href: PROPFIND to get the ETag; if it differs from the
   local one, GET the .ics, parse via ical4j, upsert.
3. For removed hrefs: delete the local row.
4. Fallback (first sync, no token, or unsupported server): compare CTAG →
   PROPFIND all hrefs + ETags → diff against local.

**Push (local → server)** — all `dirty` events:

- New: `PUT <calendar-url>/<uid>.ics`.
- Modified: `PUT` with `If-Match: <etag>`.
- Deleted (tombstones): `DELETE` with `If-Match: <etag>`.
- On `412 Precondition Failed`: the server version wins → re-pull, log the
  conflict (ADR 0003).

**Scheduling** (`SyncWorker`):

- WorkManager periodic work: default every 30 minutes (coerced to the
  15 min–24 h band), `NetworkType.CONNECTED` constraint.
- Expedited one-shot (falls back to a normal one-shot when the expedited
  quota is exhausted) on app open and after any local create/edit/delete.
- Failed runs retry with backoff, up to 3 attempts.

**Credentials** are stored via `androidx.security:security-crypto`
(EncryptedSharedPreferences) keyed to the Android Keystore, and sent as HTTP
Basic auth with Nextcloud app passwords (ADR 0002).

## UI plan

Google-Calendar-style UI, all hand-rolled Compose (no calendar library fits
Google Calendar's compactness):

- **Top bar**: app title, search icon, today button, view toggle
  (Month/Week/Day), overflow menu (Settings).
- **Month view**: 7-column grid, multiple weeks per page, colored event chips
  per cell, current-day highlight, tap a cell → Day.
- **Week/Day views**: shared `TimeGridView` — time columns over a 24h grid,
  current-time line, all-day row on top, events laid out absolutely with
  parallel-column overlap resolution. Day is the single-column variant.
- **Event editor**: form screen — title, all-day toggle, start/end pickers,
  calendar picker (colored dots), location, description. Reminder and
  recurrence pickers are follow-up issues.
- **Search**: full-text over summary/description/location, grouped by date.
- **Settings**: accounts (add CalDAV via discovery + calendar listing),
  calendar visibility toggles, sync-now action. Sync interval, theme, and
  week-start settings are follow-ups pending DataStore-backed persistence.

The calendar views are kept well-factored (pure layout logic separated from
state) so they stay testable with unit/Compose tests against fake data.
