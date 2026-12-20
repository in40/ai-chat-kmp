package com.in40.aichat.kmp.shared.epa

/**
 * Мост к контейнеру WorksPad MAM: тоннель (локальный HTTP-прокси), учётные
 * данные EPA, slxId из MDM. Реализация — поверх MAM SDK, когда приложение
 * зарегистрировано на сервере WorksPad (Android-aar / iOS-SDK от вендора).
 */
interface MamBridge {
    val available: Boolean
    /** host:port локального прокси тоннеля; null — тоннель не подняан. */
    suspend fun proxy(): Pair<String, Int>?
    /** Логин/пароль сотрудника из контейнера (device-only, наружу не выносим). */
    suspend fun epaCredentials(): Pair<String, String>?
    /** slxId клиента из MDM-профиля. */
    suspend fun slx(): String?
}

expect fun createMamBridge(): MamBridge
