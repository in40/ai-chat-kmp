package com.in40.aichat.kmp.shared.settings

/**
 * Хранилище настроек: Android — EncryptedSharedPreferences, iOS — Keychain.
 * Значения только строковые; null в putString удаляет ключ.
 */
interface SettingsStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

/** Фабрика платформенного хранилища (expect/actual). */
expect fun platformSettingsStore(): SettingsStore
