package com.in40.aichat.kmp.shared.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import com.in40.aichat.kmp.shared.settings.AndroidContext
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Порт боевого AttachmentPreparer: константы и разбор — один в один. */
private const val MAX_IMAGE_EDGE = 1568
private const val JPEG_QUALITY = 82
private const val MAX_TEXT_BYTES = 512 * 1024
private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
private const val MAX_DOC_BYTES = 10 * 1024 * 1024

actual suspend fun prepareAttachment(uri: String, forcedMime: String?): PrepareResult =
    withContext(Dispatchers.IO) {
        val context: Context = AndroidContext.appContext
        val u = Uri.parse(uri)
        val name = displayName(context, u)
        val mime = forcedMime ?: context.contentResolver.getType(u)
        when (Attachment.classify(name, mime)) {
            AttachmentKind.IMAGE -> readImage(context, u, name)
            AttachmentKind.TEXT -> readText(context, u, name, mime ?: "text/plain")
            AttachmentKind.DOCUMENT -> readDocument(context, u, name, mime)
            null -> PrepareResult.Unsupported
        }
    }

/** Офис/PDF — сырые bytes как `data:` URL, флоу распакует на сервере. */
private fun readDocument(context: Context, uri: Uri, name: String, mime: String?): PrepareResult {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return PrepareResult.Failed
        if (bytes.size > MAX_DOC_BYTES) return PrepareResult.TooLarge
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val m = mime ?: "application/octet-stream"
        PrepareResult.Ready(
            PendingAttachment(
                id = UUID.randomUUID().toString(), name = name, mime = m,
                kind = AttachmentKind.DOCUMENT, dataUrl = "data:$m;base64,$b64",
                previewUri = uri.toString(),
            ),
        )
    } catch (t: Throwable) {
        PrepareResult.Failed
    }
}

private fun readImage(context: Context, uri: Uri, name: String): PrepareResult {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return PrepareResult.Failed
        if (bytes.size > MAX_IMAGE_BYTES) return PrepareResult.TooLarge
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return PrepareResult.Failed
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: return PrepareResult.Failed
        val longest = maxOf(bmp.width, bmp.height)
        if (longest > MAX_IMAGE_EDGE) {
            val scale = MAX_IMAGE_EDGE.toFloat() / longest
            val scaled = Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt().coerceAtLeast(1),
                (bmp.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            if (scaled != bmp) bmp.recycle()
            bmp = scaled
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        bmp.recycle()
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        PrepareResult.Ready(
            PendingAttachment(
                id = UUID.randomUUID().toString(), name = name, mime = "image/jpeg",
                kind = AttachmentKind.IMAGE, dataUrl = "data:image/jpeg;base64,$b64",
                previewUri = uri.toString(),
            ),
        )
    } catch (t: Throwable) {
        PrepareResult.Failed
    }
}

private fun readText(context: Context, uri: Uri, name: String, mime: String): PrepareResult {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return PrepareResult.Failed
        if (bytes.size > MAX_TEXT_BYTES) return PrepareResult.TooLarge
        // Убираем UTF-8 BOM, чтобы fenced-блок начинался чисто.
        val body = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        PrepareResult.Ready(
            PendingAttachment(
                id = UUID.randomUUID().toString(), name = name, mime = mime,
                kind = AttachmentKind.TEXT, text = body, previewUri = uri.toString(),
            ),
        )
    } catch (t: Throwable) {
        PrepareResult.Failed
    }
}

private fun sampleSize(width: Int, height: Int): Int {
    var sample = 1
    val longest = maxOf(width, height)
    while (longest / sample > MAX_IMAGE_EDGE) sample *= 2
    return sample
}

private fun displayName(context: Context, uri: Uri): String {
    if (uri.scheme == "file") {
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "файл" }
    }
    val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
    context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && !cursor.isNull(index)) return cursor.getString(index)
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "файл" }
}

/** Боевой пикер: OpenDocument на все MIME — тот же выбор, что скрепка в бою. */
@Composable
actual fun rememberAttachmentPickers(onPicked: (String) -> Unit): AttachmentPickers {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) onPicked(uri.toString()) }
    var camUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { ok -> val u = camUri; if (ok && u != null) onPicked(u.toString()) }
    val file = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onPicked(uri.toString()) }
    return AttachmentPickers(
        gallery = {
            runCatching {
                gallery.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                    ),
                )
            }
        },
        camera = {
            runCatching {
                val f = java.io.File(ctx.cacheDir, "photo_${'$'}{System.currentTimeMillis()}.jpg")
                val u = androidx.core.content.FileProvider.getUriForFile(
                    ctx, ctx.packageName + ".fileprovider", f,
                )
                camUri = u
                camera.launch(u)
            }
        },
        file = { runCatching { file.launch(arrayOf("*/*")) } },
    )
}

actual fun decodeBytesBitmap(
    bytes: ByteArray, maxSide: Int,
): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val opts = android.graphics.BitmapFactory.Options()
    if (maxSide > 0) {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) {
            sample *= 2
        }
        opts.inSampleSize = sample
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}.getOrNull()

actual fun decodeDataUrlBitmap(
    dataUrl: String?, maxSide: Int,
): androidx.compose.ui.graphics.ImageBitmap? {
    if (dataUrl == null) return null
    val payload = dataUrl.substringAfter("base64,", "")
    if (payload.isEmpty()) return null
    return decodeBytesBitmap(Base64.decode(payload, Base64.DEFAULT), maxSide)
}
