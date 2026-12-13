package com.leilani.bolsillo.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leilani.bolsillo.core.backup.BackupException
import com.leilani.bolsillo.core.backup.CloudBackup
import com.leilani.bolsillo.core.datastore.BackupPrefs
import com.leilani.bolsillo.core.datastore.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface BackupStatus {
    data object Idle : BackupStatus
    data object Running : BackupStatus
    data class Done(val movements: Int, val loans: Int, val categories: Int) : BackupStatus
    data class Failed(val message: String) : BackupStatus
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferences,
    private val cloudBackup: CloudBackup,
) : ViewModel() {

    val backupPrefs: StateFlow<BackupPrefs?> =
        preferences.backup.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _status = MutableStateFlow<BackupStatus>(BackupStatus.Idle)
    val status: StateFlow<BackupStatus> = _status.asStateFlow()

    fun saveAndBackup(url: String, key: String) {
        if (_status.value == BackupStatus.Running) return
        _status.value = BackupStatus.Running
        viewModelScope.launch {
            preferences.setBackupConfig(url, key)
            _status.value = try {
                val result = cloudBackup.backupNow()
                BackupStatus.Done(
                    movements = result.counts["movements"] ?: 0,
                    loans = result.counts["loans"] ?: 0,
                    categories = result.counts["categories"] ?: 0,
                )
            } catch (e: BackupException) {
                BackupStatus.Failed(e.message ?: "No se pudo respaldar.")
            } catch (e: Exception) {
                BackupStatus.Failed("No se pudo respaldar: ${e.message ?: e::class.simpleName}")
            }
        }
    }
}
