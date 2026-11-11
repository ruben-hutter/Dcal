# Dcal

A self-contained Android calendar app that talks CalDAV/iCalendar directly to
Nextcloud (or any CalDAV server). UI modeled on Google Calendar mobile. Built
with Kotlin + Jetpack Compose + Material 3. MPL-2.0.

> **Status:** usable day-to-day MVP. Month/Week/Day views, event CRUD,
> two-way CalDAV sync with Nextcloud (periodic background sync +
> sync-on-app-open), reminders/notifications, and full-text search are in.
> Remaining work and post-MVP features are tracked in GitHub Issues. See
> [docs/architecture.md](./docs/architecture.md) for how it's built and
> [docs/adr/](./docs/adr/) for the decisions behind it.

## Development environment (Nix — recommended)

All build dependencies (JDK 21 with `javac`, Android SDK 34/35 with build-tools,
`gradle`, `adb`, optional emulator) are provided by [Nix flakes](https://nixos.wiki/wiki/Flakes).
**Nothing is installed system-wide** — everything lives in `/nix/store` and is
activated only inside the project shell.

### Prerequisites

- Nix 2.18+ with flakes enabled. If yours doesn't have flakes on by default:

  ```bash
  mkdir -p ~/.config/nix
  echo 'experimental-features = nix-command flakes' >> ~/.config/nix/nix.conf
  ```

- (Optional but recommended) [direnv](https://direnv.net/) + [`nix-direnv`](https://github.com/nix-community/nix-direnv)
  for auto-activation on `cd`. With both installed and `direnv allow` run once
  in this directory, the dev shell loads automatically.

### Enter the shell

```bash
nix develop                    # default shell: JDK + SDK + gradle (no emulator)
nix develop .#emulator         # adds the Android emulator + system image (~1 GB)
nix develop .#studio           # adds Android Studio itself (no need for a separate install)
```

### Build / test / lint

Inside the shell:

```bash
./gradlew :app:assembleDebug          # build debug APK
./gradlew :app:lint                   # Android lint
./gradlew :app:test                   # unit tests
./gradlew :app:connectedAndroidTest   # instrumented tests (needs emulator/device)
```

Verified working: `assembleDebug`, `lint`, `test` all green.

For emulator setup (AVD creation, Wayland/Qt workaround, instrumented test
workflow), see [TESTING.md](./TESTING.md).

### Secrets

There is no `.envrc.local` and no plaintext secret file in this repo.
Dev-only secrets (currently: test Nextcloud credentials for
`NextcloudIntegrationTest`) are pulled at shell-entry from
[`pass`](https://www.passwordstore.org/) — the standard Unix password
manager.

`pass` is **not** provided by the Nix flake. It is a host prerequisite
alongside GPG itself (it depends on the user's `~/.gnupg` keyring, which
the flake cannot provide, and on the host `ssh` for git-backed store
operations). Install both once on your machine:

- Fedora / RHEL: `sudo dnf install pass gnupg`
- Debian / Ubuntu: `sudo apt install pass gnupg`
- macOS: `brew install pass gnupg`

**One-time setup** (GPG key already assumed to exist on this machine):

```bash
pass init <your-gpg-key-id>          # initialises ~/.password-store
pass insert dcal/nextcloud/url       # e.g. https://your-nextcloud.example.com
pass insert dcal/nextcloud/user      # your-username
pass insert dcal/nextcloud/pass      # Nextcloud app password
```

After that, every `cd` into this repo (or `direnv reload`) transparently
decrypts the values via `gpg-agent` and exports them as `DCAL_TEST_NC_*`
env vars. The agent caches the unlock — bump `default-cache-ttl` in
`~/.gnupg/gpg-agent.conf` if you want fewer prompts.

Contributors who haven't set up `pass` simply get the vars unset; the
shell still loads and all non-secret-dependent tests still pass.

To add a new secret: `pass insert dcal/<group>/<key>` and add a matching
`_pass_export VAR dcal/<group>/<key>` line in `.envrc`.

### Using Android Studio alongside Nix

The Nix shell provides the SDK and JDK. If you also want the IDE:

1. Run `nix develop .#studio` (Nix provides AS) **or** install AS yourself.
2. Point AS at the Nix-provided SDK via **Settings → Languages & Frameworks →
   Android SDK**. The path prints when the shell starts, e.g.
   `/nix/store/...-androidsdk/libexec/android-sdk`.
3. AS's bundled JBR (JDK 21) is fine for the IDE's own Gradle runs — it will
   pick up `ANDROID_HOME` from the surrounding shell if you launch AS from
   inside `nix develop`.

**Heads-up for Toolbox installs on Wayland:** AS's "Run app" button spawns the
emulator as a Qt app whose Google build only ships the **xcb** plugin — no
Wayland — so it SIGABRTs. Either launch the emulator from a terminal (see
[TESTING.md](./TESTING.md)), or set `QT_QPA_PLATFORM=xcb` globally for your
session.

## Project layout

```
.
├── AGENTS.md              commands and conventions for AI tooling
├── TESTING.md             canonical test workflows (emulator, Wayland, AS)
├── flake.nix              isolated dev environment (JDK, SDK, gradle, optional AS)
├── .envrc                 direnv auto-activation (pass-backed secrets)
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
│   ├── libs.versions.toml  version catalog (single source of truth)
│   └── wrapper/
├── docs/
│   ├── architecture.md     layers, data model, sync design, UI plan
│   ├── adr/                architecture decision records
│   └── agents/             agent-skills config (issue tracker, labels, docs)
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/dcal/
        │   ├── DcalApp.kt          @HiltAndroidApp entry
        │   ├── MainActivity.kt
        │   ├── di/                  Hilt modules
        │   ├── domain/model/        Account, Calendar, Event, …
        │   ├── data/               Room, CalDAV client, sync, repositories
        │   ├── ui/                  Compose UI (theme, nav, screens)
        │   ├── notifications/      alarms, channels, boot receiver
        │   └── workers/             SyncWorker (WorkManager)
        └── res/                     icons, strings, themes, security config
```

## License

MPL-2.0. See [LICENSE](./LICENSE).
