package com.in40.aichat.kmp.shared.settings

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Контекст приложения задаётся в MainActivity до первого обращения к хранилищу. */
object AndroidContext {
    lateinit var appContext: Context
}

private class AndroidSettingsStore(context: Context) : SettingsStore {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "aichat-secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        if (value == null) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, value).apply()
    }
}

actual fun platformSettingsStore(): SettingsStore =
    AndroidSettingsStore(AndroidContext.appContext)
