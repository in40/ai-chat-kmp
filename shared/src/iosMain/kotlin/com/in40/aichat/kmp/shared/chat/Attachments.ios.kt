package com.in40.aichat.kmp.shared.chat

import androidx.compose.runtime.Composable

/** iOS: файловый пикер и MAM не подтверждены — вложения отключены (заглушка). */
actual suspend fun prepareAttachment(uri: String, forcedMime: String?): PrepareResult =
    PrepareResult.Unsupported

@Composable
@androidx.compose.runtime.Composable
actual fun rememberAttachmentPickers(onPicked: (String) -> Unit): AttachmentPickers =
    AttachmentPickers(gallery = {}, camera = {}, file = {})

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
actual fun decodeBytesBitmap(
    bytes: ByteArray, maxSide: Int,
): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val img = org.jetbrains.skia.Image.makeFromEncoded(bytes)
    val out = if (maxSide > 0 && (img.width > maxSide || img.height > maxSide)) {
        val k = maxSide.toFloat() / maxOf(img.width, img.height)
        img.scaled((img.width * k).toInt().coerceAtLeast(1), (img.height * k).toInt().coerceAtLeast(1), true)
    } else img
    out.toComposeImageBitmap()
}.getOrNull()

actual fun decodeDataUrlBitmap(
    dataUrl: String?, maxSide: Int,
): androidx.compose.ui.graphics.ImageBitmap? {
    if (dataUrl == null) return null
    val payload = dataUrl.substringAfter("base64,", "")
    if (payload.isEmpty()) return null
    return decodeBytesBitmap(kotlin.io.encoding.Base64.decode(payload), maxSide)
}
