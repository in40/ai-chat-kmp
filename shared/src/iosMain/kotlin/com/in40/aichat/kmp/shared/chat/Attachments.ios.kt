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
actual fun decodeDataUrlBitmap(dataUrl: String?): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    if (dataUrl == null) return null
    val payload = dataUrl.substringAfter("base64,", "")
    if (payload.isEmpty()) return null
    val bytes = kotlin.io.encoding.Base64.decode(payload)
    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()
