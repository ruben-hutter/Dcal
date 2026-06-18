# Known Issues & TODO

Last updated: Phase 9+10 complete.

## What works
- Month / Week / Day views with swipe navigation
- Event create / edit / delete (FAB + editor screen)
- Two-way CalDAV sync (pull via sync-collection, push via PUT/DELETE)
- Periodic background sync (30 min) + sync-on-app-open
- Search across events
- Add CalDAV account (discovery + calendar listing)
- Calendar visibility toggles
- Notification infrastructure (AlarmScheduler, channels, BootReceiver)
- 127 unit tests, lint clean

## Known bugs / UX
- [ ] Swipe gesture is basic (no animation, threshold-based)
- [ ] Week/Day view doesn't auto-scroll to current hour on open
- [ ] Event editor has no reminder/alarm picker
- [ ] Event editor has no recurrence picker
- [ ] No loading indicator during sync
- [ ] TESTING.md needs updating for current phases

## Missing features
- [ ] **Recurrence expansion** (Phase 8) — recurring events only show first occurrence
- [ ] **Reminder picker** in event editor (0/5/10/15/30/60 min before)
- [ ] **ICS import/export** (Phase 10)
- [ ] **Material You** dynamic color
- [ ] **Theme toggle** (system/light/dark) in settings
- [ ] **Week-start day** configuration
- [ ] **Default reminder** configuration
- [ ] **App icon** (currently using default)
- [ ] **Onboarding** flow for first-time users
- [ ] **Infinite pager** for month view (3-page window)

## Sync-specific
- [ ] Local event URLs are relative (`uuid.ics`) vs server URLs are absolute paths — may cause dedup issues
- [ ] No conflict resolution UI (last-write-wins is silent)
- [ ] Sync status not shown in UI (lastSyncAt/lastSyncError exist in DB but not displayed)
