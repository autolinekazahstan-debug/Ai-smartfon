package com.autolinekazahstan.aismartfon

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the app-to-backend token with Android Keystore-backed encryption.
 * Model-provider API keys must never be entered or stored by this app.
 */
class AgentBackendSettingsStore(context: Context) {
    private val preferences = EncryptedSharedPreferences.create(
        context,
        "agent_backend_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(): AgentBackendConfig = AgentBackendConfig(
        baseUrl = preferences.getString("base_url", "").orEmpty(),
        enabled = preferences.getBoolean("enabled", false),
        accessToken = preferences.getString("access_token", "").orEmpty()
    )

    fun save(config: AgentBackendConfig) {
        preferences.edit()
            .putString("base_url", config.baseUrl.trim().trimEnd('/'))
            .putBoolean("enabled", config.enabled)
            .putString("access_token", config.accessToken.trim())
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }
}
