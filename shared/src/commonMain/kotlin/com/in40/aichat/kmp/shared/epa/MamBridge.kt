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

    /**
     * HTTP-клиент самого SDK, маршрутизирующий запросы через тоннель WorksPad
     * (боевой MamTunnelTransport использует именно его, а не raw host:port прокси).
     * null — тоннель не подняан. Не закрывать вызывающему!
     */
    fun tunnelClient(): io.ktor.client.HttpClient?

    // --- для watchdog (MamLink): состояние и полная пересборка соединения -------
    /** Авторизован и тоннель поднят. */
    fun isConnected(): Boolean
    /** Авторизация + старт прокси; true, если тоннель поднялся. */
    suspend fun connect(login: String, password: String, server: String, clientId: String): Boolean

    // --- диагностика для экрана настроек (как боевые кнопки MAM) -----------------
    /** Авторизация в WorksPad по указанным данным; возвращает человекочитаемый итог. */
    suspend fun authenticateWith(login: String, password: String, server: String, clientId: String): String
    /** Проверка состояния авторизации SDK. */
    suspend fun checkAuthorizedText(): String
    suspend fun startProxyText(): String
    suspend fun stopProxyText(): String
    suspend fun proxyStatusText(): String
}

expect fun createMamBridge(): MamBridge
