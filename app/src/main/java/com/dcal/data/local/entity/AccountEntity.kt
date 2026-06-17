package com.dcal.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dcal.domain.model.Account
import com.dcal.domain.model.AuthType

/**
 * Persisted CalDAV account.
 *
 * [encryptedSecret] is the opaque blob produced by EncryptedSharedPreferences
 * (Phase 3). It is never decrypted in the data layer; the CalDAV client reads
 * it at request time.
 */
@Entity(
    tableName = "accounts",
    indices = [Index(value = ["baseUrl", "username"], unique = true)],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val baseUrl: String,
    val username: String,
    val encryptedSecret: String,
    val principalUrl: String? = null,
    val authType: AuthType = AuthType.BASIC,
)

fun AccountEntity.toDomain(): Account = Account(
    id = id,
    name = name,
    baseUrl = baseUrl,
    username = username,
    principalUrl = principalUrl,
    authType = authType,
)
