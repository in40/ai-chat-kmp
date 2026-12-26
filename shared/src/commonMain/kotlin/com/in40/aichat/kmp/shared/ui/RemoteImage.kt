package com.in40.aichat.kmp.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.in40.aichat.kmp.shared.chat.decodeBytesBitmap
import com.in40.aichat.kmp.shared.net.OpenAiClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readBytes

/**
 * Картинка по http-URL (обложки статей из photos_search): качаем байты общим
 * Ktor-клиентом и декодируем тем же путём, что и base64-вложения.
 * Ошибка/нет сети — пустая плитка-заглушка, текст ответа не трогается.
 */
@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    maxSide: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bmp = runCatching {
            val bytes = OpenAiClient.defaultClient().get(url) {
                header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64)")
            }.readBytes()
            decodeBytesBitmap(bytes, maxSide)
        }.onFailure {
            // без лога «пустая плитка» неразличима с любой причиной (DNS/TLS/403/битый jpg)
            com.in40.aichat.kmp.shared.util.AppLog.add(
                "photo load fail: ${url.take(90)} — ${it.javaClass.simpleName}: ${it.message?.take(120)}",
            )
        }.getOrNull()
    }
    val img = bmp
    if (img != null) {
        Image(bitmap = img, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        androidx.compose.foundation.layout.Box(
            modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}
