package com.in40.aichat.kmp.shared.chat

import androidx.compose.runtime.Composable

/**
 * Платформенный разбор вложения (порт AttachmentPreparer): картинки — downscale +
 * base64 `data:`, текст — UTF-8, офис/PDF — base64-части для ИФТ-флоу.
 * [uri] — content-URI строкой.
 */
expect suspend fun prepareAttachment(uri: String, forcedMime: String? = null): PrepareResult

/**
 * Платформенный выбор файла: возвращает лончер; [onPicked] получает content-URI.
 * На iOS — no-op (SDK WorksPad/файловый пикер не подтверждён).
 */
class AttachmentPickers(
    val gallery: () -> Unit,
    val camera: () -> Unit,
    val file: () -> Unit,
)

@androidx.compose.runtime.Composable
expect fun rememberAttachmentPickers(onPicked: (String) -> Unit): AttachmentPickers

/** base64 `data:` → ImageBitmap для миниатюр; null при любой ошибке. */
/** Декодирование сырых байт картинки; [maxSide] > 0 — уменьшить до стороны maxSide px. */
expect fun decodeBytesBitmap(bytes: ByteArray, maxSide: Int = 0): androidx.compose.ui.graphics.ImageBitmap?

/** [maxSide] > 0 — декодировать с уменьшением до стороны maxSide px (миниатюры не жрут память). */
expect fun decodeDataUrlBitmap(dataUrl: String?, maxSide: Int = 0): androidx.compose.ui.graphics.ImageBitmap?
