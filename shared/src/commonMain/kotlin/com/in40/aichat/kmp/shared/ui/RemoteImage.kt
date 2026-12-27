package com.in40.aichat.kmp.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.in40.aichat.kmp.shared.chat.decodeBytesBitmap
import com.in40.aichat.kmp.shared.net.OpenAiClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.ktor.client.plugins.timeout
import io.ktor.http.contentType

/**
 * Картинка по http-URL. Загрузка живёт вне композиции ([ImageCache]): LaunchedEffect
 * строки списка отменялся при прокрутке (LeftCompositionCancellationException) и
 * тяжёлые картинки не доезжали никогда. Декоды кэшируются, таймаут — 15с.
 */
@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    maxSide: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bmp = ImageCache.image(url, maxSide)
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        androidx.compose.foundation.layout.Box(
            modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

private object ImageCache {
    private val decoded = LinkedHashMap<String, ImageBitmap>(16, 0.75f, true)
    private val visible = mutableStateMapOf<String, ImageBitmap>()
    private val inFlight = HashSet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Вызывается из композиции: чтение [visible] подписывает на recompose по прилёту. */
    fun image(url: String, maxSide: Int): ImageBitmap? {
        val key = "$url@$maxSide"
        decoded[key]?.let { return it }
        val now = visible[key]
        if (now != null) return now
        val start = synchronized(inFlight) { inFlight.add(key) }
        if (start) scope.launch {
            val bmp = runCatching {
                OpenAiClient.defaultClient().get(url) {
                    header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)")
                    timeout { requestTimeoutMillis = 15_000 }
                }.readBytes().let { decodeBytesBitmap(it, maxSide) }
            }.onFailure {
                com.in40.aichat.kmp.shared.util.AppLog.add(
                    "photo load fail: ${url.take(90)} — ${it.javaClass.simpleName}: ${it.message?.take(120)}",
                )
            }.getOrNull()
            withContext(Dispatchers.Default) {
                if (bmp != null) {
                    decoded[key] = bmp
                    visible[key] = bmp
                    while (decoded.size > 40) decoded.remove(decoded.keys.first())
                }
                synchronized(inFlight) { inFlight.remove(key) }
            }
        }
        return null
    }
}
