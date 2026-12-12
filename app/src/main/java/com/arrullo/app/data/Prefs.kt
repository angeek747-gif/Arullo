package com.arrullo.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { AUTO, SYSTEM, LIGHT, DARK }

data class Settings(
    val onboarded: Boolean,
    val familyId: String,
    val inviteCode: String,
    val familyRegistered: Boolean,
    val myId: String,
    val myName: String,
    val selectedBabyId: String,
    val useOz: Boolean,
    val themeMode: ThemeMode,
    val nightStart: Int,
    val nightEnd: Int,
)

private val Context.dataStore by preferencesDataStore(name = "arrullo_settings")

class Prefs(private val context: Context) {

    object Keys {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val FAMILY_ID = stringPreferencesKey("family_id")
        val INVITE_CODE = stringPreferencesKey("invite_code")
        val FAMILY_REGISTERED = booleanPreferencesKey("family_registered")
        val MY_ID = stringPreferencesKey("my_id")
        val MY_NAME = stringPreferencesKey("my_name")
        val SELECTED_BABY = stringPreferencesKey("selected_baby")
        val USE_OZ = booleanPreferencesKey("use_oz")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NIGHT_START = intPreferencesKey("night_start")
        val NIGHT_END = intPreferencesKey("night_end")
        fun lastPull(collection: String) = longPreferencesKey("last_pull_$collection")

        // Sincronización por Wi-Fi e internet (ntfy)
        val SYNC_SECRET = stringPreferencesKey("sync_secret")
        val DEVICE_ID = stringPreferencesKey("device_id")
        fun syncLong(name: String) = longPreferencesKey("sync_l_$name")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    suspend fun lastPull(collection: String): Long =
        context.dataStore.data.first()[Keys.lastPull(collection)] ?: 0L

    suspend fun setLastPull(collection: String, value: Long) {
        context.dataStore.edit { prefs ->
            val key = Keys.lastPull(collection)
            if ((prefs[key] ?: 0L) < value) prefs[key] = value
        }
    }

    suspend fun string(key: Preferences.Key<String>): String =
        context.dataStore.data.first()[key] ?: ""

    suspend fun syncLong(name: String): Long =
        context.dataStore.data.first()[Keys.syncLong(name)] ?: 0L

    suspend fun setSyncLong(name: String, value: Long) {
        context.dataStore.edit { it[Keys.syncLong(name)] = value }
    }

    /** Solo avanza: nunca baja una marca de agua ya guardada. */
    suspend fun raiseSyncLong(name: String, value: Long) {
        context.dataStore.edit { prefs ->
            val key = Keys.syncLong(name)
            if ((prefs[key] ?: 0L) < value) prefs[key] = value
        }
    }

    private fun Preferences.toSettings() = Settings(
        onboarded = this[Keys.ONBOARDED] ?: false,
        familyId = this[Keys.FAMILY_ID] ?: "",
        inviteCode = this[Keys.INVITE_CODE] ?: "",
        familyRegistered = this[Keys.FAMILY_REGISTERED] ?: false,
        myId = this[Keys.MY_ID] ?: "",
        myName = this[Keys.MY_NAME] ?: "",
        selectedBabyId = this[Keys.SELECTED_BABY] ?: "",
        useOz = this[Keys.USE_OZ] ?: false,
        themeMode = runCatching { ThemeMode.valueOf(this[Keys.THEME_MODE] ?: "AUTO") }
            .getOrDefault(ThemeMode.AUTO),
        nightStart = this[Keys.NIGHT_START] ?: 20,
        nightEnd = this[Keys.NIGHT_END] ?: 7,
    )
}
