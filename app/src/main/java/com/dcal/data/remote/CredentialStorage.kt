package com.dcal.data.remote

/**
 * Stores CalDAV credentials encrypted at rest.
 *
 * Implementations use [androidx.security.crypto.EncryptedSharedPreferences]
 * backed by the Android Keystore. The domain layer never sees the plaintext
 * secret — [store] receives an already-encrypted blob from the account-setup
 * flow, and [retrieve] returns it for use in HTTP auth headers.
 */
interface CredentialStorage {

    /** Store (or replace) the encrypted secret for [accountId]. */
    suspend fun store(accountId: Long, encryptedSecret: String)

    /** Retrieve the encrypted secret for [accountId], or null if absent. */
    suspend fun retrieve(accountId: Long): String?

    /** Remove credentials for [accountId]. */
    suspend fun remove(accountId: Long)

    /**
     * Encrypt a plaintext password using the Android Keystore.
     * Called during account setup before storing via [store].
     */
    suspend fun encrypt(plaintext: String): String

    /**
     * Decrypt an encrypted secret back to plaintext.
     * Called by the CalDAV client when building auth headers.
     */
    suspend fun decrypt(encrypted: String): String
}
