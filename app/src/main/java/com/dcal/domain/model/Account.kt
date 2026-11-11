package com.dcal.domain.model

/**
 * Authentication mechanism used to talk to a CalDAV server.
 *
 * MVP ships [BASIC] (HTTP Basic + Nextcloud app passwords). [OAUTH2] is a
 * follow-up — see docs/adr/0002-basic-auth-app-passwords-for-mvp.md.
 */
enum class AuthType { BASIC, OAUTH2 }

/**
 * A configured CalDAV account (one per server principal).
 *
 * The secret is never held in the domain layer as plaintext — the data layer
 * stores it encrypted and the repository hands back this model without the
 * raw credential.
 */
data class Account(
    val id: Long = 0,
    val name: String,
    val baseUrl: String,
    val username: String,
    val principalUrl: String? = null,
    val authType: AuthType = AuthType.BASIC,
)
