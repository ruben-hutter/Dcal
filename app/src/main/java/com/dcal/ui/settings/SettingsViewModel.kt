package com.dcal.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcal.data.remote.CalDavClient
import com.dcal.data.remote.CredentialStorage
import com.dcal.data.remote.model.CalDavCalendar
import com.dcal.data.remote.model.CalDavCredentials
import com.dcal.data.repository.AccountRepository
import com.dcal.data.repository.CalendarRepository
import com.dcal.domain.model.Account
import com.dcal.domain.model.Calendar
import com.dcal.workers.SyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class AddAccountState(
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val discoveredCalendars: List<CalDavCalendar>? = null,
    val success: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val calendarRepository: CalendarRepository,
    private val credentialStorage: CredentialStorage,
    private val calDavClient: CalDavClient,
    @ApplicationContext private val appContext: android.content.Context,
) : ViewModel() {

    val accounts = accountRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calendars = calendarRepository.observeVisible()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _addAccountState = MutableStateFlow(AddAccountState())
    val addAccountState: StateFlow<AddAccountState> = _addAccountState.asStateFlow()

    fun updateUrl(url: String) {
        _addAccountState.value = _addAccountState.value.copy(url = url, error = null)
    }

    fun updateUsername(username: String) {
        _addAccountState.value = _addAccountState.value.copy(username = username, error = null)
    }

    fun updatePassword(password: String) {
        _addAccountState.value = _addAccountState.value.copy(password = password, error = null)
    }

    /**
     * Discover calendars on the server. Does NOT create any database entries yet —
     * the user sees the list and confirms.
     */
    fun discoverCalendars() {
        val state = _addAccountState.value
        if (state.url.isBlank() || state.username.isBlank() || state.password.isBlank()) {
            _addAccountState.value = state.copy(error = "All fields are required")
            return
        }

        viewModelScope.launch {
            _addAccountState.value = state.copy(isLoading = true, error = null)
            try {
                val url = state.url.trim().let { if (it.startsWith("http")) it else "https://$it" }
                val creds = CalDavCredentials(state.username.trim(), state.password)
                val discovered = calDavClient.discoverAllCalendars(url, creds)

                if (discovered.isEmpty()) {
                    _addAccountState.value = state.copy(
                        isLoading = false,
                        error = "No calendars found on this server",
                    )
                } else {
                    _addAccountState.value = state.copy(
                        isLoading = false,
                        discoveredCalendars = discovered,
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "Discovery failed")
                _addAccountState.value = state.copy(
                    isLoading = false,
                    error = e.message ?: "Discovery failed",
                )
            }
        }
    }

    /**
     * Store the account and its calendars after the user confirms.
     */
    fun confirmAddAccount() {
        val state = _addAccountState.value
        val discovered = state.discoveredCalendars ?: return

        viewModelScope.launch {
            try {
                val url = state.url.trim().let { if (it.startsWith("http")) it else "https://$it" }
                val username = state.username.trim()
                val encryptedSecret = credentialStorage.encrypt(state.password)

                // Check if account already exists (re-adding)
                val existing = accountRepository.getAll()
                    .find { it.baseUrl == url && it.username == username }

                val accountId = if (existing != null) {
                    // Update existing account credentials
                    credentialStorage.store(existing.id, encryptedSecret)
                    existing.id
                } else {
                    // Create new account
                    val newId = accountRepository.create(
                        Account(name = username, baseUrl = url, username = username),
                        encryptedSecret,
                    )
                    credentialStorage.store(newId, encryptedSecret)
                    newId
                }

                // Insert calendars (skip if already present by URL)
                val existingCals = calendarRepository.getByAccount(accountId)
                val existingUrls = existingCals.map { it.url }.toSet()

                discovered.forEach { cal ->
                    if (cal.url !in existingUrls) {
                        calendarRepository.insert(
                            Calendar(
                                accountId = accountId,
                                url = cal.url,
                                displayName = cal.displayName ?: "Calendar",
                                color = cal.color ?: 0xFF2196F3,
                                syncToken = cal.syncToken,
                                ctag = cal.ctag,
                                supportsVEvents = cal.supportsVEvents,
                                isVisible = true,
                            ),
                        )
                    }
                }

                SyncWorker.syncNow(appContext)
                _addAccountState.value = AddAccountState(success = true)
            } catch (e: Exception) {
                Timber.e(e, "Failed to add account")
                _addAccountState.value = state.copy(
                    isLoading = false,
                    error = "Failed to add account: ${e.message}",
                )
            }
        }
    }

    fun resetAddAccount() {
        _addAccountState.value = AddAccountState()
    }

    fun toggleCalendarVisibility(calendar: Calendar, visible: Boolean) {
        viewModelScope.launch {
            calendarRepository.setVisible(calendar.id, visible)
        }
    }

    fun syncNow() {
        SyncWorker.syncNow(appContext)
    }
}
