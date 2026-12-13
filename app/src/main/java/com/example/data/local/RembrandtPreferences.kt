package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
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

private val Context.rembrandtDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "rembrandt_prefs"
)

data class RembrandtSettings(
    val eveningDigestHour: Int = 20,
    val eveningDigestMinute: Int = 30,
    val upiPromptMode: DeliveryMode = DeliveryMode.OVERLAY,
    val defaultReplyMode: DeliveryMode = DeliveryMode.OVERLAY,
    val monitorWhatsApp: Boolean = true,
    val monitorGmail: Boolean = true,
    val monitorMessages: Boolean = true,
    val monitorUpi: Boolean = true,
    val filterOtps: Boolean = true,
    val autoPruneDays: Int = 7,
    val lastBackupAt: Long = 0L,
    val selectedLocalModelPath: String = "",
    val preferGpuLlm: Boolean = true
)

class RembrandtPreferences(private val context: Context) {

    private object Keys {
        val DIGEST_HOUR = intPreferencesKey("digest_hour")
        val DIGEST_MINUTE = intPreferencesKey("digest_minute")
        val UPI_MODE = stringPreferencesKey("upi_prompt_mode")
        val REPLY_MODE = stringPreferencesKey("default_reply_mode")
        val MONITOR_WHATSAPP = booleanPreferencesKey("monitor_whatsapp")
        val MONITOR_GMAIL = booleanPreferencesKey("monitor_gmail")
        val MONITOR_MESSAGES = booleanPreferencesKey("monitor_messages")
        val MONITOR_UPI = booleanPreferencesKey("monitor_upi")
        val FILTER_OTPS = booleanPreferencesKey("filter_otps")
        val AUTO_PRUNE_DAYS = intPreferencesKey("auto_prune_days")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LOCAL_MODEL_PATH = stringPreferencesKey("local_llm_model_path")
        val PREFER_GPU_LLM = booleanPreferencesKey("prefer_gpu_llm")
    }

    val settingsFlow: Flow<RembrandtSettings> = context.rembrandtDataStore.data.map { prefs ->
        RembrandtSettings(
            eveningDigestHour = prefs[Keys.DIGEST_HOUR] ?: 20,
            eveningDigestMinute = prefs[Keys.DIGEST_MINUTE] ?: 30,
            upiPromptMode = parseMode(prefs[Keys.UPI_MODE], DeliveryMode.OVERLAY),
            defaultReplyMode = parseMode(prefs[Keys.REPLY_MODE], DeliveryMode.OVERLAY),
            monitorWhatsApp = prefs[Keys.MONITOR_WHATSAPP] ?: true,
            monitorGmail = prefs[Keys.MONITOR_GMAIL] ?: true,
            monitorMessages = prefs[Keys.MONITOR_MESSAGES] ?: true,
            monitorUpi = prefs[Keys.MONITOR_UPI] ?: true,
            filterOtps = prefs[Keys.FILTER_OTPS] ?: true,
            autoPruneDays = prefs[Keys.AUTO_PRUNE_DAYS] ?: 7,
            lastBackupAt = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            selectedLocalModelPath = prefs[Keys.LOCAL_MODEL_PATH].orEmpty(),
            preferGpuLlm = prefs[Keys.PREFER_GPU_LLM] ?: true
        )
    }

    suspend fun currentSettings(): RembrandtSettings = settingsFlow.first()

    suspend fun updateDigestTime(hour: Int, minute: Int) {
        context.rembrandtDataStore.edit { prefs ->
            prefs[Keys.DIGEST_HOUR] = hour
            prefs[Keys.DIGEST_MINUTE] = minute
        }
    }

    suspend fun updateUpiPromptMode(mode: DeliveryMode) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.UPI_MODE] = mode.name }
    }

    suspend fun updateDefaultReplyMode(mode: DeliveryMode) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.REPLY_MODE] = mode.name }
    }

    suspend fun setMonitorWhatsApp(enabled: Boolean) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.MONITOR_WHATSAPP] = enabled }
    }

    suspend fun setMonitorGmail(enabled: Boolean) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.MONITOR_GMAIL] = enabled }
    }

    suspend fun setMonitorMessages(enabled: Boolean) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.MONITOR_MESSAGES] = enabled }
    }

    suspend fun setMonitorUpi(enabled: Boolean) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.MONITOR_UPI] = enabled }
    }

    suspend fun setFilterOtps(enabled: Boolean) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.FILTER_OTPS] = enabled }
    }

    suspend fun markBackupTimestamp(timestamp: Long = System.currentTimeMillis()) {
        context.rembrandtDataStore.edit { prefs -> prefs[Keys.LAST_BACKUP_AT] = timestamp }
    }

    suspend fun saveLocalModelConfig(modelPath: String, preferGpu: Boolean) {
        context.rembrandtDataStore.edit { prefs ->
            prefs[Keys.LOCAL_MODEL_PATH] = modelPath
            prefs[Keys.PREFER_GPU_LLM] = preferGpu
        }
    }

    private fun parseMode(raw: String?, fallback: DeliveryMode): DeliveryMode {
        return DeliveryMode.entries.firstOrNull { it.name == raw } ?: fallback
    }
}
