package com.in40.aichat.kmp.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies

// TODO(iOS): доверие к тест-сертификатам через NSURLSession challenge; пока обычный клиент.
private fun build(
    px: Pair<String, Int>?,
    withCookies: Boolean,
): HttpClient = HttpClient(CIO) {
    install(io.ktor.client.plugins.compression.ContentEncoding) { gzip(); deflate() }
    if (px != null) engine {
        proxy = ProxyBuilder.http(io.ktor.http.Url("http://${px.first}:${px.second}"))
    }
    if (withCookies) install(HttpCookies)
    install(HttpTimeout) {
        requestTimeoutMillis = 120_000
        connectTimeoutMillis = 20_000
        socketTimeoutMillis = 120_000
    }
}

actual fun pinnedHttpClient(): HttpClient = build(px = null, withCookies = false)

actual fun tunnelHttpClient(proxy: Pair<String, Int>?, withCookies: Boolean, pin: Boolean): HttpClient =
    build(px = proxy, withCookies = withCookies)
