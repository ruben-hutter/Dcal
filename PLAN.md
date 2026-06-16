# Dcal — Implementation Plan

> Self-contained Android calendar app that speaks CalDAV/iCalendar directly to
> Nextcloud (or any CalDAV server). UI modeled on Google Calendar mobile.
> Kotlin + Jetpack Compose + Material 3. MPL-2.0. Min SDK 29.

This document is the long-lived source of truth for the project. Update it as
decisions change so any future session can pick up where the last one left off.

---

## 0. Decisions log

| Topic | Decision | Notes |
|---|---|---|
| Sync architecture | **Self-contained CalDAV** (no DAVx5, no system Calendar Provider) | Single-app Google-Calendar replacement |
| UI stack | **Kotlin + Jetpack Compose + Material 3** | |
| License | **MPL-2.0**, link-only to existing libs | No code copied from Etar/DAVx5 (GPLv3) |
| Min SDK | **Android 10 (API 29)** | `java.time` available natively |
| Package name | **`com.dcal`** | |
| App display name | **Dcal** (alternatives below, pick one before release) | |
| Multi-account | **Supported from day 1** | Designed for many CalDAV accounts |
| Conflict policy | **Last-write-wins for MVP** (with conflict logging) | Manual-merge UI tracked as follow-up |
| Nextcloud test target | **Ruben's real instance** | No Docker compose needed unless desired later |
| Auth | **Basic auth + Nextcloud app passwords for MVP**; OAuth2 as follow-up | See §8 for trade-offs |

**Alternative app name candidates** (decide before first public build):
- `Dcal` (current default)
- `LiberCal` (liber = free, Latin)
- `OpenCal`
- `NextCal`
- `SolCal` (sol = sun, Latin)
- `SyncCal`

---

## 1. Vision & MVP scope

**In scope (MVP):**
- Month / Week / Day views (Google-Calendar-style)
- Event create / edit / delete
- Recurring events (RFC 5545 RRULE) — daily/weekly/monthly/yearly + custom
- Reminders / local notifications
- Full-text search across events
- ICS import/export
- Multiple CalDAV accounts
- Two-way sync with Nextcloud (and any CalDAV server)
- Material 3 themes (system/light/dark + Material You)
- Offline-first (local Room store is the source of truth for the UI)

**Out of MVP (tracked as follow-ups):**
- Home-screen widgets
- Attendees / invitations / RSVP
- Tasks (VTODO)
- OAuth2 login
- Sharing calendars via deep links
- Wear OS / tablet-optimized layouts

---

## 2. Standards & libraries

| Concern | Choice | License |
|---|---|---|
| Calendar data format | **iCalendar — RFC 5545** + RFC 7986 extensions, RFC 7529 (non-Gregorian later) | open std |
| Sync protocol | **CalDAV — RFC 4791** + RFC 6578 (`sync-collection`) + RFC 3253 (WebDAV versioning) | open std |
| Server discovery | RFC 6764 (`/.well-known/caldav`) + PROPFIND on principal | open std |
| Recurrence expansion | **lib-recur** `github.com/dmfs/lib-recur` | MIT |
| iCalendar parse/serialize | **ical4j** `github.com/ical4j/ical4j` | BSD-3 |
| CalDAV / HTTP client | **dav4jvm** `github.com/bitfireAT/dav4jvm` | MPL-2.0 |
| HTTP transport | OkHttp (transitive via dav4jvm) | Apache-2.0 |
| Local DB | Room | Apache-2.0 |
| Background sync | WorkManager + Hilt-Work | Apache-2.0 |
| Reminders | AlarmManager + NotificationManager | platform |
| DI / UI / state | Hilt, Compose BOM, Material 3, DataStore, Navigation-Compose | Apache-2.0 |
| Security (credential storage) | `androidx.security:security-crypto` (EncryptedSharedPreferences) + Android Keystore | Apache-2.0 |

> **Note:** Google Calendar Android is **not** open source. Etar / DAVx5 /
> Fossify are GPLv3 — we do not copy their code, only link against the same
> MPL/BSD-licensed libraries they use. This keeps Dcal MPL-2.0.

---

## 3. Architecture

Clean layered architecture. Single Gradle module for MVP; split into modules
later only if compile times or ownership boundaries demand it.

```
app/src/main/java/com/dcal/
├── ui/                       Compose UI
│   ├── theme/                Material 3 colors, type, shapes
│   ├── navigation/           NavHost, top-level destinations
│   ├── calendar/             custom layouts: MonthView, WeekView, DayView
│   ├── editor/               event create/edit bottom sheet
│   ├── search/
│   ├── settings/             accounts, visible calendars, sync interval, theme
│   └── components/           shared chips, pickers, empty/error states
├── domain/
│   ├── model/                Calendar, Event, RecurrenceRule, Alarm, Account
│   └── usecase/              GetEventsInRange, SaveEvent, SyncNow,
│                             │ ExpandOccurrences, ScheduleAlarms…
├── data/
│   ├── local/                Room: entities, DAOs, Database, TypeConverters
│   ├── remote/               CalDavClient (wraps dav4jvm): discovery,
│   │                         sync-collection REPORT, GET/PUT/DELETE
│   ├── sync/                 SyncCoordinator: pull + push, conflict handling
│   ├── ical/                 ICalendarMapper: Room entity ↔ ical4j VEVENT
│   ├── repository/           CalendarRepository, EventRepository, AccountRepository
│   └── prefs/                DataStore-backed settings
├── notifications/            AlarmScheduler, BootReceiver, NotificationChannels
├── workers/                  SyncWorker (WorkManager periodic + expedited)
└── di/                       Hilt modules
```

### 3.1 Local data model (Room)

- **`AccountEntity`** — `id`, `name`, `baseUrl`, `username`, `encryptedSecret`,
  `principalUrl`, `authType` (`BASIC` for MVP; `OAUTH2` later).
- **`CalendarEntity`** — `id`, `accountId` FK, `url` (collection URL),
  `displayName`, `color`, `description`, `syncToken` (RFC 6578), `ctag`,
  `supportsVEvents`, `isVisible`, `lastSyncAt`, `lastSyncError`.
- **`EventEntity`** — `id`, `calendarId` FK, `uid` (iCalendar UID),
  `url` (CalDAV href), `etag`, `summary`, `description`, `location`, `geo`,
  `dtStart`, `dtEnd`, `allDay`, `tzId`, `rrule`, `exdates` (JSON list),
  `rdates` (JSON list), `status`, `organizer`, `color`, `lastModified`,
  `alarms` (JSON: `[ {minutesBefore, method} ]`), `rawIcs` (full VEVENT for
  round-trip fidelity on edit), `dirty` (needs push), `deleted` (tombstone).
- **`ExceptionEntity`** — overrides for individual occurrences (RECURRENCE-ID),
  FK to parent `EventEntity`.

Indices: `(calendarId, dtStart)`, `(uid)`, `(calendarId, dirty)`.

**Time handling:** store `dtStart`/`dtEnd` as epoch-millis in the event's
original TZ alongside `tzId`. All range queries are computed against the user's
display TZ for the visible window, then re-expanded to display TZ at render
time. All-day events use `VALUE=DATE` and are stored with a flag.

### 3.2 Sync design

**Pull (server → local)** — prefer RFC 6578 `sync-collection` REPORT
(Nextcloud supports it):
1. POST `sync-collection` with last `syncToken` → server returns changed hrefs
   + new token.
2. For each changed href: PROPFIND to get `etag`; if local etag differs,
   GET the .ics, parse via ical4j, upsert.
3. For removed hrefs: delete local row.
4. Fallback (first sync or unsupported server): compare CTAG → PROPFIND all
   hrefs → diff against local.

**Push (local → server)** — all `dirty` events:
- New: `PUT <calendar-url>/<uid>.ics`.
- Modified: `PUT` with `If-Match: <etag>`.
- Deleted: `DELETE` with `If-Match: <etag>`.
- On `412 Precondition Failed`: server version wins → re-pull, log conflict.
  MVP: last-write-wins, surface in a "conflicts" debug list.

**Scheduling:**
- WorkManager periodic: default 30 min, user-configurable 15 min–24 h,
  `NetworkType.CONNECTED` constraint.
- Expedited one-shot worker on app open and after any create/edit/delete.

**Credentials:** stored via `androidx.security:security-crypto`
(EncryptedSharedPreferences) keyed to the Android Keystore. Basic auth for MVP.

---

## 4. UI plan (Google-Calendar-like)

- **Top bar**: app title, search icon, today button, view toggle
  (Month/Week/Day), overflow menu (Settings).
- **Month view**: 7-col grid, multiple weeks per page, infinite vertical pager
  (3-page window), up to 3 colored chips per cell + overflow count, current-day
  highlight, tap cell → Day.
- **Week view**: 7 columns over a 24h Canvas grid, hour height configurable via
  pinch, current-time line, all-day row on top, events laid out absolutely
  (parallel-column overlap resolution).
- **Day view**: single-column variant of Week.
- **Event editor**: bottom-sheet form — title, all-day toggle, start/end with
  date+time pickers, TZ selector, calendar picker (colored dots), recurrence
  picker (none/daily/weekly/monthly/yearly + custom → RRULE), reminders (multi),
  location, description, color.
- **Search screen**: full-text over summary/description/location, grouped by
  date.
- **Settings**: accounts (add/edit CalDAV), visible calendars per account, sync
  interval, theme (system/light/dark/Material You), week-start day, default
  reminder.

All three calendar views are hand-rolled Compose layouts (no library fits
Google-Calendar's compactness). Kept well-factored so they're testable with
Compose UI tests on a fake data source.

---

## 5. Implementation phases

Each phase ends with: build green, `./gradlew :app:lint` clean, unit tests for
the new logic, commit on a feature branch.

| # | Phase | Deliverables | Est. |
|---|---|---|---|
| 0 | **Project bootstrap** | Gradle KTS, version catalog, Hilt, theme, navigation skeleton, signing, CI build, `AGENTS.md` with lint/typecheck/test commands | 1 day |
| 1 | **Domain + local data** | Models, Room schema + TypeConverters, DAOs, repositories, unit tests | 2–3 days |
| 2 | **iCalendar layer** | ical4j integration, `ICalendarMapper` (entity ↔ VEVENT), round-trip property tests (RRULE, EXDATE, VALARM, all-day, TZ) | 2–3 days |
| 3 | **CalDAV client** | Account storage (encrypted), discovery (`/.well-known/caldav` + PROPFIND), sync-collection REPORT, GET/PUT/DELETE, etag handling, tested against Ruben's Nextcloud | 3–4 days |
| 4 | **Sync coordinator + WorkManager** | Pull/push orchestration, conflict handling, periodic + on-demand workers, sync status UI | 2–3 days |
| 5 | **UI shell + Month view** | Navigation, top bar, settings screen (incl. "add account"), Month view custom layout | 3–4 days |
| 6 | **Week + Day views** | Canvas time grid, overlap layout, current-time line, pinch-zoom | 3–4 days |
| 7 | **Event editor + CRUD** | Form, date/time/TZ/recurrence/reminder pickers, save → Room → trigger push | 2–3 days |
| 8 | **Recurrence expansion** | lib-recur integration, expand RRULE for visible window, exception overrides, infinite scroll correctness | 2–3 days |
| 9 | **Reminders + notifications** | AlarmScheduler, channels, boot receiver (reschedule on BOOT_COMPLETED), snooze | 2 days |
| 10 | **Search + ICS import/export** | Search screen, file picker import, share-as-ICS | 2 days |
| 11 | **Polish** | Empty states, error/retry UI, Material You, onboarding, app icon, screenshots | ongoing |

**Rough total: ~5–6 weeks part-time** to a usable day-to-day MVP.

---

## 6. Build & quality commands

These get written to `AGENTS.md` during Phase 0 so future sessions know them:

```bash
./gradlew :app:assembleDebug          # build debug APK
./gradlew :app:lint                   # Android lint
./gradlew :app:test                   # unit tests
./gradlew :app:connectedAndroidTest   # instrumented tests (device/emulator)
```

If `ktlint` / `detekt` are added later, document those commands there too.

---

## 7. Testing strategy

- **Unit tests**: iCalendar mapper round-trips, recurrence expansion, sync
  diff logic, RRULE parsing edge cases (DST, all-day, EXDATE, infinite).
- **Integration tests against real CalDAV**: a JUnit test or instrumented test
  that performs discovery + sync against Ruben's Nextcloud instance (read-only
  test calendar recommended to avoid polluting real data).
- **Room migration tests**: added from Phase 1 onward, one per schema change.
- **Compose UI tests**: each view rendered against a fake repository.

---

## 8. Auth decision: Basic vs OAuth2

**Basic auth + Nextcloud app passwords** (MVP choice):
- User generates an "app password" in Nextcloud settings → app sends it as
  Basic auth on every request.
- Trivial to implement: an OkHttp `Authenticator`.
- Stored encrypted at rest via `androidx.security:security-crypto` + Keystore.
- Scoped: user can revoke the app password without changing their main login.
- Works with any Nextcloud instance out of the box (no admin setup).

**OAuth2** (follow-up):
- Nextcloud supports OAuth2 token flow since v18. App opens browser → user
  grants → app receives `access_token` + `refresh_token`.
- Better security: short-lived tokens, rotation, scoped revocation.
- More moving parts: requires registering an OAuth2 client per Nextcloud
  instance (admin task) → friction for self-hosters. Use `AppAuth-Android`.
- Token refresh logic, browser redirect handling.

**Verdict:** ship Basic + app passwords first (covers 100% of Nextcloud
deployments), add OAuth2 later behind the same `AccountEntity.authType`
enum.

---

## 9. Open questions for next session

1. Pick final app display name from §0 candidates.
2. Decide whether to add a `docker/nextcloud-compose.yml` anyway for CI / PR
   review (even though dev points at the real instance).
3. App icon direction (Material Symbols calendar? custom logo?).
4. Target SDK at first release (probably current stable, 34 or 35).

---

## 10. Phase 0 checklist (what gets built first once approved)

- [ ] `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`
- [ ] `app/` module with Compose + Material 3 + Hilt + Navigation skeletons
- [ ] `App.kt` (`@HiltAndroidApp`), `MainActivity.kt` with empty NavHost
- [ ] Material 3 theme (light/dark, Material You opt-in)
- [ ] `AGENTS.md` documenting build/lint/test commands
- [ ] `.gitignore` (Android + Gradle + IDE)
- [ ] `README.md` short description + link to this `PLAN.md`
- [ ] CI workflow (GitHub Actions) running `assembleDebug` + `lint` + `test`
- [ ] First commit on `main`, tag `v0.0.1-bootstrap`
