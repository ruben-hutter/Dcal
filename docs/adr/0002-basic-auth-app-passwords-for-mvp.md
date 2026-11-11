# ADR 0002: Basic auth + Nextcloud app passwords for the MVP

- **Status:** Accepted
- **Date:** 2025-11 (recorded retroactively from the original implementation plan)

## Context

Dcal must authenticate against arbitrary Nextcloud instances (and other
CalDAV servers). Nextcloud supports two realistic options:

**Basic auth + app passwords:**

- User generates an "app password" in Nextcloud settings; the app sends it as
  HTTP Basic auth on every request.
- Trivial to implement: an OkHttp `Authenticator`/header.
- Stored encrypted at rest via `androidx.security:security-crypto`
  (EncryptedSharedPreferences) + Android Keystore.
- Scoped: the user can revoke the app password without changing their main
  login.
- Works with any Nextcloud instance out of the box — no admin setup.

**OAuth2:**

- Nextcloud has supported the OAuth2 token flow since v18: app opens browser →
  user grants → app receives `access_token` + `refresh_token`.
- Better security properties: short-lived tokens, rotation, scoped revocation.
- More moving parts: registering an OAuth2 client per Nextcloud instance is an
  admin task (friction for self-hosters), plus token refresh logic and browser
  redirect handling (e.g. via AppAuth-Android).

## Decision

Ship HTTP Basic auth with Nextcloud app passwords for the MVP. Add OAuth2
later, behind the same `AccountEntity.authType` enum (`BASIC` today,
`OAUTH2` reserved) so adding it is a data-compatible extension rather than a
migration of approach.

## Consequences

**Positive:**

- Covers 100% of Nextcloud deployments with zero admin/configuration friction.
- Minimal implementation and debugging surface for the MVP.
- App passwords are revocable independently of the main account password,
  which softens the security drawback of long-lived credentials.

**Negative:**

- Long-lived credentials at rest (mitigated by EncryptedSharedPreferences +
  Keystore, and by the user's ability to revoke the app password).
- OAuth2 users must wait for the follow-up; the enum keeps the door open.
