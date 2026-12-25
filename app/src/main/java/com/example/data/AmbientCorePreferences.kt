package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ambientCoreDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ambient_core_prefs"
)

data class AmbientCorePrefsState(
    val ambientCoreEnabled: Boolean = true,
    val afterthoughtEnabled: Boolean = false,
    val deepSleepEnabled: Boolean = false,
    val quarantineEnabled: Boolean = true,
    val lastInteractionTs: Long = 0L,
    val lastSleepTs: Long = 0L,
    val lastSleepFactCount: Int = 0,
    val lastSleepTempC: Float = 0f
)

/**
 * Jetpack Preferences DataStore backing Sovereign Shell v11.3 Ambient Core settings,
 * temporal anchor timestamps (`last_interaction_ts`), and Deep Sleep telemetry.
 */
class AmbientCorePreferences(context: Context) {

    private val dataStore = context.applicationContext.ambientCoreDataStore

    val stateFlow: Flow<AmbientCorePrefsState> = dataStore.data.map { prefs ->
        AmbientCorePrefsState(
            ambientCoreEnabled = prefs[KEY_AMBIENT_ENABLED] ?: true,
            afterthoughtEnabled = prefs[KEY_AFTERTHOUGHT_ENABLED] ?: false,
            deepSleepEnabled = prefs[KEY_DEEP_SLEEP_ENABLED] ?: false,
            quarantineEnabled = prefs[KEY_QUARANTINE_ENABLED] ?: true,
            lastInteractionTs = prefs[KEY_LAST_INTERACTION_TS] ?: 0L,
            lastSleepTs = prefs[KEY_LAST_SLEEP_TS] ?: 0L,
            lastSleepFactCount = prefs[KEY_LAST_SLEEP_FACT_COUNT] ?: 0,
            lastSleepTempC = prefs[KEY_LAST_SLEEP_TEMP_C] ?: 0f
        )
    }

    suspend fun getSnapshot(): AmbientCorePrefsState = stateFlow.first()

    suspend fun setAmbientCoreEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AMBIENT_ENABLED] = enabled }
    }

    suspend fun setAfterthoughtEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AFTERTHOUGHT_ENABLED] = enabled }
    }

    suspend fun setDeepSleepEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DEEP_SLEEP_ENABLED] = enabled }
    }

    suspend fun setQuarantineEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_QUARANTINE_ENABLED] = enabled }
    }

    suspend fun recordInteraction(nowMs: Long = System.currentTimeMillis()): Long {
        var previousTs = 0L
        dataStore.edit { prefs ->
            previousTs = prefs[KEY_LAST_INTERACTION_TS] ?: 0L
            prefs[KEY_LAST_INTERACTION_TS] = nowMs
        }
        return previousTs
    }

    suspend fun recordSleepTelemetry(
        sleepTs: Long,
        factCount: Int,
        tempC: Float
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SLEEP_TS] = sleepTs
            prefs[KEY_LAST_SLEEP_FACT_COUNT] = factCount
            prefs[KEY_LAST_SLEEP_TEMP_C] = tempC
        }
    }

    companion object {
        private val KEY_AMBIENT_ENABLED = booleanPreferencesKey("ambient_core_enabled")
        private val KEY_AFTERTHOUGHT_ENABLED = booleanPreferencesKey("afterthought_enabled")
        private val KEY_DEEP_SLEEP_ENABLED = booleanPreferencesKey("deep_sleep_enabled")
        private val KEY_QUARANTINE_ENABLED = booleanPreferencesKey("quarantine_enabled")
        private val KEY_LAST_INTERACTION_TS = longPreferencesKey("last_interaction_ts")
        private val KEY_LAST_SLEEP_TS = longPreferencesKey("last_sleep_ts")
        private val KEY_LAST_SLEEP_FACT_COUNT = intPreferencesKey("last_sleep_fact_count")
        private val KEY_LAST_SLEEP_TEMP_C = floatPreferencesKey("last_sleep_temp_c")
    }
}
