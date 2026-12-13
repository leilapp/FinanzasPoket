package com.leilani.bolsillo.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import com.leilani.bolsillo.feature.movements.domain.ProfileFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "preferencias")

data class UserPrefs(
    val profileFilter: ProfileFilter = ProfileFilter.ALL,
    val lastPaymentMethod: PaymentMethod = PaymentMethod.CASH,
    val lastProfile: Profile = Profile.PERSONAL,
)

/** Respaldo manual en la nube (Worker de Cloudflare + D1). */
data class BackupPrefs(
    val url: String = "",
    val key: String = "",
    /** Milisegundos del último respaldo exitoso, o null si nunca. */
    val lastBackupAt: Long? = null,
)

@Singleton
class UserPreferences @Inject constructor(@ApplicationContext context: Context) {

    private val store = context.dataStore

    val prefs: Flow<UserPrefs> = store.data.map { p ->
        UserPrefs(
            profileFilter = p[PROFILE_FILTER].toEnum(ProfileFilter.ALL),
            lastPaymentMethod = p[LAST_PAYMENT].toEnum(PaymentMethod.CASH),
            lastProfile = p[LAST_PROFILE].toEnum(Profile.PERSONAL),
        )
    }

    val backup: Flow<BackupPrefs> = store.data.map { p ->
        BackupPrefs(url = p[BACKUP_URL].orEmpty(), key = p[BACKUP_KEY].orEmpty(), lastBackupAt = p[LAST_BACKUP_AT])
    }

    suspend fun setBackupConfig(url: String, key: String) = store.edit {
        it[BACKUP_URL] = url.trim()
        it[BACKUP_KEY] = key.trim()
    }

    suspend fun setLastBackupAt(millis: Long) = store.edit { it[LAST_BACKUP_AT] = millis }

    suspend fun setProfileFilter(filter: ProfileFilter) = store.edit { it[PROFILE_FILTER] = filter.name }

    suspend fun rememberLastUsed(method: PaymentMethod, profile: Profile) = store.edit {
        it[LAST_PAYMENT] = method.name
        it[LAST_PROFILE] = profile.name
    }

    private companion object {
        val PROFILE_FILTER = stringPreferencesKey("profile_filter")
        val LAST_PAYMENT = stringPreferencesKey("last_payment_method")
        val LAST_PROFILE = stringPreferencesKey("last_profile")
        val BACKUP_URL = stringPreferencesKey("backup_url")
        val BACKUP_KEY = stringPreferencesKey("backup_key")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
