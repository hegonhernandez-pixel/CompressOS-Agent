package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.HttpMethodMode
import com.example.domain.model.ProtocolPreset
import com.example.domain.model.RemoteSettings
import com.example.domain.model.TargetPlatform
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.remoteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "compresso_voice_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val HOST_IP = stringPreferencesKey("host_ip")
        val PORT = intPreferencesKey("port")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val TARGET_PLATFORM = stringPreferencesKey("target_platform")
        val HTTP_METHOD_MODE = stringPreferencesKey("http_method_mode")
        val PROTOCOL_PRESET = stringPreferencesKey("protocol_preset")
        val CUSTOM_ROUTE = stringPreferencesKey("custom_route")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val LOW_LATENCY_PARTIAL = booleanPreferencesKey("low_latency_partial")
        val PREFER_OFFLINE_SPEECH = booleanPreferencesKey("prefer_offline_speech")
        val AUTO_RECONNECT_WIFI = booleanPreferencesKey("auto_reconnect_wifi")
        val WAKE_LOCK_ENABLED = booleanPreferencesKey("wake_lock_enabled")
        val TTS_CONFIRM_ENABLED = booleanPreferencesKey("tts_confirm_enabled")
    }

    val settingsFlow: Flow<RemoteSettings> = context.remoteDataStore.data.map { prefs ->
        RemoteSettings(
            hostIp = prefs[Keys.HOST_IP] ?: "192.168.1.100",
            port = prefs[Keys.PORT] ?: 8899,
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            targetPlatform = prefs[Keys.TARGET_PLATFORM]?.let { id ->
                TargetPlatform.entries.firstOrNull { it.id == id }
            } ?: TargetPlatform.AUTO,
            httpMethodMode = prefs[Keys.HTTP_METHOD_MODE]?.let { id ->
                HttpMethodMode.entries.firstOrNull { it.id == id }
            } ?: HttpMethodMode.AUTO_GET_POST,
            protocolPreset = prefs[Keys.PROTOCOL_PRESET]?.let { id ->
                ProtocolPreset.entries.firstOrNull { it.id == id }
            } ?: ProtocolPreset.COMPRESSO_COMPAT,
            customRouteTemplate = prefs[Keys.CUSTOM_ROUTE] ?: "/cmd/{cmd}",
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "es-MX",
            lowLatencyPartialEnabled = prefs[Keys.LOW_LATENCY_PARTIAL] ?: true,
            preferOfflineSpeech = prefs[Keys.PREFER_OFFLINE_SPEECH] ?: true,
            autoReconnectWifi = prefs[Keys.AUTO_RECONNECT_WIFI] ?: true,
            wakeLockEnabled = prefs[Keys.WAKE_LOCK_ENABLED] ?: true,
            ttsConfirmEnabled = prefs[Keys.TTS_CONFIRM_ENABLED] ?: false
        )
    }

    suspend fun updateSettings(transform: (RemoteSettings) -> RemoteSettings) {
        context.remoteDataStore.edit { prefs ->
            val current = RemoteSettings(
                hostIp = prefs[Keys.HOST_IP] ?: "192.168.1.100",
                port = prefs[Keys.PORT] ?: 8899,
                authToken = prefs[Keys.AUTH_TOKEN] ?: "",
                targetPlatform = prefs[Keys.TARGET_PLATFORM]?.let { id ->
                    TargetPlatform.entries.firstOrNull { it.id == id }
                } ?: TargetPlatform.AUTO,
                httpMethodMode = prefs[Keys.HTTP_METHOD_MODE]?.let { id ->
                    HttpMethodMode.entries.firstOrNull { it.id == id }
                } ?: HttpMethodMode.AUTO_GET_POST,
                protocolPreset = prefs[Keys.PROTOCOL_PRESET]?.let { id ->
                    ProtocolPreset.entries.firstOrNull { it.id == id }
                } ?: ProtocolPreset.COMPRESSO_COMPAT,
                customRouteTemplate = prefs[Keys.CUSTOM_ROUTE] ?: "/cmd/{cmd}",
                languageTag = prefs[Keys.LANGUAGE_TAG] ?: "es-MX",
                lowLatencyPartialEnabled = prefs[Keys.LOW_LATENCY_PARTIAL] ?: true,
                preferOfflineSpeech = prefs[Keys.PREFER_OFFLINE_SPEECH] ?: true,
                autoReconnectWifi = prefs[Keys.AUTO_RECONNECT_WIFI] ?: true,
                wakeLockEnabled = prefs[Keys.WAKE_LOCK_ENABLED] ?: true,
                ttsConfirmEnabled = prefs[Keys.TTS_CONFIRM_ENABLED] ?: false
            )
            val updated = transform(current)
            prefs[Keys.HOST_IP] = updated.hostIp.trim()
            prefs[Keys.PORT] = updated.port.coerceIn(1, 65535)
            prefs[Keys.AUTH_TOKEN] = updated.authToken.trim()
            prefs[Keys.TARGET_PLATFORM] = updated.targetPlatform.id
            prefs[Keys.HTTP_METHOD_MODE] = updated.httpMethodMode.id
            prefs[Keys.PROTOCOL_PRESET] = updated.protocolPreset.id
            prefs[Keys.CUSTOM_ROUTE] = updated.customRouteTemplate.ifBlank { "/cmd/{cmd}" }
            prefs[Keys.LANGUAGE_TAG] = updated.languageTag
            prefs[Keys.LOW_LATENCY_PARTIAL] = updated.lowLatencyPartialEnabled
            prefs[Keys.PREFER_OFFLINE_SPEECH] = updated.preferOfflineSpeech
            prefs[Keys.AUTO_RECONNECT_WIFI] = updated.autoReconnectWifi
            prefs[Keys.WAKE_LOCK_ENABLED] = updated.wakeLockEnabled
            prefs[Keys.TTS_CONFIRM_ENABLED] = updated.ttsConfirmEnabled
        }
    }
}
