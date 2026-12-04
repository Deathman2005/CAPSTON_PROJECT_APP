package com.smsshield.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.smsshield.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.userDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(private val context: Context) {

    companion object {
        val KEY_MONITORING_ENABLED = booleanPreferencesKey("is_monitoring_enabled")
        val KEY_PAYMENT_APP_MONITORING_ENABLED = booleanPreferencesKey("is_payment_app_monitoring_enabled")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("has_completed_onboarding")
        val KEY_BACKEND_URL = stringPreferencesKey("backend_url")
        val KEY_DATA_RETENTION_DAYS = intPreferencesKey("data_retention_days")

        // Continuous Protection & Recovery Preferences
        val KEY_AUTO_RECONNECT_ENABLED = booleanPreferencesKey("auto_reconnect_enabled")
        val KEY_OFFLINE_FALLBACK_ENABLED = booleanPreferencesKey("offline_fallback_enabled")
        val KEY_SMS_MONITORING_ENABLED = booleanPreferencesKey("sms_monitoring_enabled")
        val KEY_SECURITY_ALERTS_ENABLED = booleanPreferencesKey("security_alerts_enabled")
        val KEY_DEFERRED_CLOUD_ANALYSIS_ENABLED = booleanPreferencesKey("deferred_cloud_analysis_enabled")
        val KEY_LAST_SUCCESSFUL_SCAN_MS = longPreferencesKey("last_successful_scan_ms")
        val KEY_LAST_BACKEND_SYNC_MS = longPreferencesKey("last_backend_sync_ms")
        val KEY_CLOUD_URL_MIGRATED_V1 = booleanPreferencesKey("cloud_url_migrated_v1")

        const val DEFAULT_BACKEND_URL = "https://capston-project-app.onrender.com"
        const val DEFAULT_RETENTION_DAYS = 30
        private val LEGACY_LOCAL_URLS = setOf(
            "http://10.0.2.2:8000",
            "http://10.0.2.2:8000/",
            "http://localhost:8000",
            "http://localhost:8000/"
        )
    }

    val userPreferencesFlow: Flow<UserPreferences> = context.userDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            val rawUrl = preferences[KEY_BACKEND_URL]?.trim().orEmpty()
            val migratedFlag = preferences[KEY_CLOUD_URL_MIGRATED_V1] ?: false
            val resolvedUrl = when {
                rawUrl.isBlank() -> DEFAULT_BACKEND_URL
                !migratedFlag && LEGACY_LOCAL_URLS.contains(rawUrl) -> DEFAULT_BACKEND_URL
                else -> rawUrl
            }

            UserPreferences(
                isMonitoringEnabled = preferences[KEY_MONITORING_ENABLED] ?: false,
                isPaymentAppMonitoringEnabled = preferences[KEY_PAYMENT_APP_MONITORING_ENABLED] ?: false,
                hasCompletedOnboarding = preferences[KEY_ONBOARDING_COMPLETED] ?: false,
                backendUrl = resolvedUrl,
                dataRetentionDays = preferences[KEY_DATA_RETENTION_DAYS] ?: DEFAULT_RETENTION_DAYS,
                autoReconnectEnabled = preferences[KEY_AUTO_RECONNECT_ENABLED] ?: true,
                offlineFallbackEnabled = preferences[KEY_OFFLINE_FALLBACK_ENABLED] ?: true,
                smsMonitoringEnabled = preferences[KEY_SMS_MONITORING_ENABLED] ?: true,
                securityAlertsEnabled = preferences[KEY_SECURITY_ALERTS_ENABLED] ?: true,
                deferredCloudAnalysisEnabled = preferences[KEY_DEFERRED_CLOUD_ANALYSIS_ENABLED] ?: false,
                lastSuccessfulScanAtMs = preferences[KEY_LAST_SUCCESSFUL_SCAN_MS],
                lastSuccessfulBackendSyncAtMs = preferences[KEY_LAST_BACKEND_SYNC_MS]
            )
        }

    /**
     * One-time safe migration so existing device installs carrying the legacy emulator
     * URL (`10.0.2.2:8000`) automatically upgrade to the live cloud endpoint.
     */
    suspend fun migrateLegacyBackendUrlIfNeeded() {
        context.userDataStore.edit { preferences ->
            val alreadyMigrated = preferences[KEY_CLOUD_URL_MIGRATED_V1] ?: false
            if (!alreadyMigrated) {
                val current = preferences[KEY_BACKEND_URL]?.trim().orEmpty()
                if (current.isBlank() || LEGACY_LOCAL_URLS.contains(current)) {
                    preferences[KEY_BACKEND_URL] = DEFAULT_BACKEND_URL
                }
                preferences[KEY_CLOUD_URL_MIGRATED_V1] = true
            }
        }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_MONITORING_ENABLED] = enabled
        }
    }

    suspend fun setPaymentAppMonitoringEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_PAYMENT_APP_MONITORING_ENABLED] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setBackendUrl(url: String) {
        val cleaned = url.trim().ifBlank { DEFAULT_BACKEND_URL }
        context.userDataStore.edit { preferences ->
            preferences[KEY_BACKEND_URL] = cleaned
            preferences[KEY_CLOUD_URL_MIGRATED_V1] = true
        }
    }

    suspend fun setDataRetentionDays(days: Int) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_DATA_RETENTION_DAYS] = days
        }
    }

    suspend fun setAutoReconnectEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_AUTO_RECONNECT_ENABLED] = enabled
        }
    }

    suspend fun setOfflineFallbackEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_OFFLINE_FALLBACK_ENABLED] = enabled
        }
    }

    suspend fun setSmsMonitoringEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_SMS_MONITORING_ENABLED] = enabled
        }
    }

    suspend fun setSecurityAlertsEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_SECURITY_ALERTS_ENABLED] = enabled
        }
    }

    suspend fun setDeferredCloudAnalysisEnabled(enabled: Boolean) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_DEFERRED_CLOUD_ANALYSIS_ENABLED] = enabled
        }
    }

    suspend fun recordLastSuccessfulScan(timestampMs: Long = System.currentTimeMillis()) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_LAST_SUCCESSFUL_SCAN_MS] = timestampMs
        }
    }

    suspend fun recordLastBackendSync(timestampMs: Long = System.currentTimeMillis()) {
        context.userDataStore.edit { preferences ->
            preferences[KEY_LAST_BACKEND_SYNC_MS] = timestampMs
        }
    }
}
