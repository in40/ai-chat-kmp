package com.in40.aichat.kmp.shared.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Настройки подключения к внешней модели (дефолты запечены, как в Android-приложении). */
data class AppSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val sttUrl: String = SettingsDefaults.STT_URL,
    val sttKey: String = SettingsDefaults.STT_KEY,
    val mcpUrl: String = SettingsDefaults.MCP_URL,
    val mcpKey: String = SettingsDefaults.MCP_KEY,
)

object SettingsDefaults {
    const val BASE_URL = "https://chat.sorokinonline.com/chat27b/v1"
    const val API_KEY = "sk-22c7d786a8c5f6cdd6e0ef3b88cdb9d1d7f435ba31726dff"
    const val MODEL = "qwen3.5-27b-q8-mtp-vision"
    const val STT_URL = "https://langflow2.sorokinonline.com/stt"
    const val STT_KEY = "sk-q1y_ww4OUICwc-laBKuTbwlTUJuYrxgw888qgclAr08"
    const val MCP_URL = "https://chat.sorokinonline.com/mcp/"
    const val MCP_KEY = "sk-live-a1b2c3d4e5f6"
}

/** Репозиторий настроек поверх [SettingsStore]; изменения — через [StateFlow]. */
class SettingsRepository(private val store: SettingsStore) {

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun save(settings: AppSettings) {
        store.putString(KEY_BASE_URL, settings.baseUrl)
        store.putString(KEY_API_KEY, settings.apiKey)
        store.putString(KEY_MODEL, settings.model)
        _settings.value = settings
    }

    private fun load(): AppSettings = AppSettings(
        baseUrl = store.getString(KEY_BASE_URL) ?: SettingsDefaults.BASE_URL,
        apiKey = store.getString(KEY_API_KEY) ?: SettingsDefaults.API_KEY,
        model = store.getString(KEY_MODEL) ?: SettingsDefaults.MODEL,
    )

    private companion object {
        const val KEY_BASE_URL = "settings.baseUrl"
        const val KEY_API_KEY = "settings.apiKey"
        const val KEY_MODEL = "settings.model"
    }
}
