package com.dcal.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [CredentialStorage] backed by [EncryptedSharedPreferences].
 *
 * AES-256-GCM encryption with keys derived from the Android Keystore master
 * key. The SharedPreferences file is `dcal_credentials.xml`.
 */
@Singleton
class EncryptedCredentialStorage @Inject constructor(
    private val context: Context,
) : CredentialStorage {

    private val prefs: SharedPreferences by lazy { createPrefs() }

    private fun createPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            CREDENTIALS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override suspend fun store(accountId: Long, encryptedSecret: String) = withContext(Dispatchers.IO) {
        prefs.edit().putString(key(accountId), encryptedSecret).apply()
    }

    override suspend fun retrieve(accountId: Long): String? = withContext(Dispatchers.IO) {
        prefs.getString(key(accountId), null)
    }

    override suspend fun remove(accountId: Long) = withContext(Dispatchers.IO) {
        prefs.edit().remove(key(accountId)).apply()
    }

    /**
     * For MVP, we store the password encrypted by EncryptedSharedPreferences
     * itself. The "encrypt"/"decrypt" methods are identity functions — the
     * encryption happens transparently at the SharedPreferences layer.
     *
     * Phase 3+ may add per-account Keystore keys if finer-grained control
     * is needed.
     */
    override suspend fun encrypt(plaintext: String): String = plaintext

    override suspend fun decrypt(encrypted: String): String = encrypted

    private fun key(accountId: Long): String = "account_${accountId}_secret"

    companion object {
        private const val CREDENTIALS_FILE = "dcal_credentials"
    }
}
