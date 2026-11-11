# Testing Dcal

Canonical test workflows. All commands assume you are inside the nix shell.

## TL;DR

Run unit tests and lint on every change; instrumented tests additionally need
a running emulator/device.

```bash
./gradlew :app:test :app:lint   # always — no emulator needed
./gradlew :app:connectedAndroidTest  # needs emulator/device
```

## Testing strategy

- **Unit tests** (JVM, Robolectric where needed): iCalendar mapper round-trips,
  sync diff logic, DAOs against an in-memory Room database, calendar-grid
  layout math. This is the bulk of the suite — see `app/src/test/`.
- **Integration tests against a real CalDAV server**: `NextcloudIntegrationTest`
  runs discovery + sync against a real Nextcloud instance using credentials
  from `pass` (see README §Secrets). Use a read-only test calendar to avoid
  polluting real data.
- **Room migration tests**: one per schema change, using the exported schemas
  under `app/schemas/`.
- **Compose UI tests**: each view rendered against a fake repository.

## Shells

```bash
nix develop                # default: JDK + SDK + gradle (enough for test/lint/build)
nix develop .#emulator     # adds emulator + system image (~1 GB on first run)
```

If `direnv` is enabled, the default shell auto-loads on `cd`. For the emulator
shell, run `nix develop .#emulator` explicitly — direnv only loads `default`.

If `nix develop` errors with "experimental feature 'nix-command' is disabled",
either enable flakes in `~/.config/nix/nix.conf`:

```
experimental-features = nix-command flakes
```

…or pass the flag inline: `nix --extra-experimental-features 'nix-command
flakes' develop .#emulator`.

## Unit tests + lint (no emulator)

```bash
./gradlew :app:test      # JVM unit tests
./gradlew :app:lint      # Android lint
```

Both should be green before every commit (see `AGENTS.md`).

## Emulator setup (one-time)

The nix emulator shell provides API 34 and 35 system images. Create an AVD
that references them — do **not** reuse AVDs created from Android Studio's own
SDK (`~/Android/Sdk/`), they point at a different system-image path.

```bash
nix develop .#emulator
echo "no" | avdmanager create avd \
  -n dcal_35 \
  -k "system-images;android-35;google_apis;x86_64" \
  -d pixel_6 --force
```

`google_apis` (no Play Store) is recommended for dev — it gives `adb root` for
debugging. The AVD lives in `~/.android/avd/dcal_35.avd/` and references the
nix store path; it will need recreating if the nix SDK path changes after a
`nix-collect-garbage`.

### Wayland + Qt workaround

The emulator binary is a Qt app whose Google build ships only the **xcb**
(X11) platform plugin — no `libqwayland`. On a Wayland session Qt autoselects
"wayland", fails to find the plugin, and SIGABRTs. Symptom in AS's `idea.log`:

```
Fatal: This application failed to start because no Qt platform plugin could be initialized.
Available platform plugins are: offscreen, linuxfb, minimal, xcb, vnc.
```

Fix: force xcb whenever launching the emulator. For a windowed emulator:

```bash
QT_QPA_PLATFORM=xcb emulator -avd dcal_35
```

(`DISPLAY=:1` via XWayland must be set, which it is by default on a Wayland
session with XWayland.)

For headless CI-style runs, use `-no-window` — this bypasses Qt entirely and
needs no platform override.

## Running instrumented tests

Two terminals:

Terminal 1 — start the emulator (any of):

```bash
# Headless (CI-style, no Qt needed):
emulator -avd dcal_35 -no-window -no-audio -no-snapshot -gpu swiftshader_indirect

# Windowed (visual debugging, needs xcb on Wayland):
QT_QPA_PLATFORM=xcb emulator -avd dcal_35 -no-snapshot
```

Terminal 2 — wait for boot, then run:

```bash
adb wait-for-device
./gradlew :app:connectedAndroidTest
```

## Manual install on emulator

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.dcal/.MainActivity
```

## Using Android Studio anyway

AS from JetBrains Toolbox works for editing, but its bundled emulator launch
will hit the same Qt/Wayland crash because Toolbox doesn't propagate
`QT_QPA_PLATFORM` to the emulator subprocess. Two options:

1. Launch the emulator from a terminal (above) and let AS attach to it — AS
   will see `emulator-5554` in the Device drop-down.
2. Set `QT_QPA_PLATFORM=xcb` globally for the GUI session via
   `~/.config/environment.d/qt-xcb.conf`:
   ```
   QT_QPA_PLATFORM=xcb
   ```
   (Log out/in to apply. Affects all Qt apps in the session.)

Also note: AS-bundled Gradle may try a newer version than the project's pinned
`8.11.1` wrapper, causing KSP sync errors in the IDE. CLI builds via
`./gradlew` always use the wrapper and are unaffected.
