package com.in40.aichat.kmp.shared.net

import io.ktor.client.HttpClient

/**
 * Хосты ИФТ-контура, обслуживающие один тестовый K8s-сертификат (порт боевого
 * PIN_HOSTS): для них включается доверие к тестовому CA (trustAll на CIO).
 * В продакшен-контуре такие хосты не встречаются — pin только test-домены ВТБ.
 */
val PIN_HOSTS = setOf(
    "langflow-ui.chcp-if.test.vtb.ru",
    "epa-ig-if-lb.test.vtb.ru",
    "spcp-reports-mobile-api.spcp-if.test.vtb.ru",
    "chcp-authorization-service.chcp-if.test.vtb.ru",
    "iftykc-gw-fapi-main-lb.test.vtb.ru",
    "cbp-if.test.vtb.ru",
    "chcp-search-service.chcp-if.test.vtb.ru",
)

fun isPinHost(url: String): Boolean = runCatching {
    io.ktor.http.Url(url).host in PIN_HOSTS
}.getOrDefault(false)

/** HTTP-клиент с доверием к тест-сертификатам ИФТ-контура (actual по платформам). */
expect fun pinnedHttpClient(): HttpClient

/** Как [OpenAiClient.defaultClient], но с proxy тоннеля и, при [pin], тест-доверием. */
expect fun tunnelHttpClient(proxy: Pair<String, Int>?, withCookies: Boolean, pin: Boolean): HttpClient
