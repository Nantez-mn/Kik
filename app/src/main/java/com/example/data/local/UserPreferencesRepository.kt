package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore by preferencesDataStore(name = "violet_files_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SAFE_PIN_HASH = stringPreferencesKey("safe_pin_hash")
        val HAS_INITIAL_SCAN = booleanPreferencesKey("has_initial_scan")
        val LAST_SCAN_TIME = longPreferencesKey("last_scan_time")
        val LINKED_TREES = stringSetPreferencesKey("linked_trees")
        val AUTO_RESCAN_ON_DELETE = booleanPreferencesKey("auto_rescan_on_delete")
    }

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        val stored = prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name
        runCatching { AppThemeMode.valueOf(stored) }.getOrDefault(AppThemeMode.DARK)
    }

    val safePinHash: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.SAFE_PIN_HASH]
    }

    val hasInitialScan: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.HAS_INITIAL_SCAN] ?: false
    }

    val lastScanTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_SCAN_TIME] ?: 0L
    }

    val linkedTrees: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.LINKED_TREES] ?: emptySet()
    }

    // Explicitly defaults to FALSE: deleting a file never triggers an auto-rescan.
    val autoRescanOnDelete: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_RESCAN_ON_DELETE] ?: false
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSafePin(pin: String) {
        context.dataStore.edit { it[Keys.SAFE_PIN_HASH] = sha256(pin) }
    }

    suspend fun clearSafePin() {
        context.dataStore.edit { it.remove(Keys.SAFE_PIN_HASH) }
    }

    fun verifyPin(inputPin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrEmpty()) return false
        return sha256(inputPin) == storedHash
    }

    suspend fun markScanCompleted(timestamp: Long) {
        context.dataStore.edit {
            it[Keys.HAS_INITIAL_SCAN] = true
            it[Keys.LAST_SCAN_TIME] = timestamp
        }
    }

    suspend fun addLinkedTree(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LINKED_TREES] ?: emptySet()
            prefs[Keys.LINKED_TREES] = current + uriString
        }
    }

    suspend fun removeLinkedTree(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LINKED_TREES] ?: emptySet()
            prefs[Keys.LINKED_TREES] = current - uriString
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
