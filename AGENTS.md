# AGENTS.md

Reference for AI tools and contributors working in this repository.

## Development environment

This project uses a Nix flake (`flake.nix`) for its isolated dev environment.
**Never install dependencies system-wide** — enter the nix shell instead:

```bash
nix develop
```

All commands below assume you're inside the nix shell (which provides JDK 21,
Android SDK 34/35 with build-tools, gradle, adb). `pass` is a host
prerequisite (alongside GPG) — see README.md §Secrets for setup.

## Secrets

There is no `.envrc.local`. Dev-only secrets (e.g. test Nextcloud
credentials) are pulled at runtime from `pass` (GPG-encrypted store at
`~/.password-store`). The lookup convention lives in `.envrc` — to add a
new secret, `pass insert dcal/<group>/<key>` and add a matching
`_pass_export VAR dcal/<group>/<key>` line. See `.envrc` for one-time
`pass init` instructions. Never hard-code secrets in any committed file.

## Commands

```bash
./gradlew :app:assembleDebug          # build debug APK
./gradlew :app:lint                   # Android lint
./gradlew :app:test                   # unit tests
./gradlew :app:connectedAndroidTest   # instrumented tests (needs emulator/device)
./gradlew :app:clean                  # clean build outputs
```

Verified green: `assembleDebug`, `lint`, `test`.

If `./gradlew` is missing the wrapper jar, run inside the nix shell:
`gradle wrapper --gradle-version 8.11.1 --distribution-type bin`.

## Stack & conventions

- **Language:** Kotlin 2.2.10 (jvmTarget = 17)
- **UI:** Jetpack Compose + Material 3 (BOM-managed, see `gradle/libs.versions.toml`)
- **DI:** Hilt (with KSP)
- **Min SDK:** 29 (Android 10) — `java.time` available natively, no desugaring needed
- **Target/Compile SDK:** 35
- **Background work:** WorkManager (initialized via Hilt-Work, not the default initializer)
- **Logging:** Timber in debug builds only

## Project structure

See `docs/architecture.md` for the full architecture. Key rule: keep `ui/` free of data
concerns; everything data-access flows through repositories in
`com.dcal.data.repository`.

## Version management

All dependency versions live in `gradle/libs.versions.toml`. Do not hard-code
versions in module `build.gradle.kts` files. Update by editing the catalog
only.

## Before committing

1. `./gradlew :app:lint` is clean (warnings OK, errors not).
2. `./gradlew :app:test` passes.
3. New code: prefer pure functions / UseCases; wrap effects in repositories.
4. No secrets in code — credentials are runtime-configured via Settings.

## Style

- 4-space indentation, 100-col limit (configure `.editorconfig` later if needed).
- Avoid `!!`; prefer `requireNotNull` / `checkNotNull` with a message.
- Compose: stateless composables + state hoisting. ViewModels use `StateFlow`.
- Coroutines: `Dispatchers.IO` for I/O, `Dispatchers.Default` for CPU. Inject
  the dispatcher for testability.

## Remaining work

All remaining and forward-looking work is tracked in GitHub Issues — see `docs/agents/issue-tracker.md`.

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues (`ruben-hutter/Dcal`) via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default triage vocabulary, label strings equal to role names: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: root `GLOSSARY.md` + `docs/adr/`, created lazily by `/domain-modeling`. See `docs/agents/domain.md`.
