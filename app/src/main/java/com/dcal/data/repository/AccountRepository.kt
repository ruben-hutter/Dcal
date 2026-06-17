package com.dcal.data.repository

import com.dcal.data.local.EntityMappers.toDomainAccount
import com.dcal.data.local.EntityMappers.toEntity
import com.dcal.data.local.dao.AccountDao
import com.dcal.domain.model.Account
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for CalDAV accounts.
 *
 * The [secretProvider] is injected so credential encryption is isolated from
 * account CRUD — Phase 3 wires it to EncryptedSharedPreferences. For Phase 1
 * the repository stores whatever opaque string the caller passes via
 * [create] / [update]; the UI never receives the secret back.
 */
@Singleton
class AccountRepository @Inject constructor(
    private val accountDao: AccountDao,
) {

    fun observeAll(): Flow<List<Account>> =
        accountDao.observeAll().map { rows -> rows.map { it.toDomainAccount() } }

    suspend fun getAll(): List<Account> =
        accountDao.getAll().map { it.toDomainAccount() }

    suspend fun getById(id: Long): Account? =
        accountDao.getById(id)?.toDomainAccount()

    /**
     * Creates a new account. The [encryptedSecret] is the already-encrypted
     * credential blob — the repository never sees plaintext.
     */
    suspend fun create(account: Account, encryptedSecret: String): Long =
        accountDao.insert(account.toEntity(encryptedSecret))

    suspend fun update(account: Account, encryptedSecret: String) {
        accountDao.update(account.toEntity(encryptedSecret))
    }

    suspend fun delete(account: Account) {
        accountDao.delete(account.toEntity(""))
    }

    suspend fun count(): Int = accountDao.count()
}
