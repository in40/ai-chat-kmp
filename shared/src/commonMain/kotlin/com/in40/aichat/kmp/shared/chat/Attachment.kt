package com.in40.aichat.kmp.shared.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Порт боевого core/data/session/Attachment.kt: тип файла после разбора.
 *
 * Картинки уходят модели частями `image_url`; текстовые файлы вставляются в тело
 * сообщения fenced-блоком; офис/PDF едут в ИФТ-флоу base64-частями; остальное
 * отклоняется до отправки.
 */
enum class AttachmentKind { IMAGE, TEXT, DOCUMENT }

/** Файл при сообщении: для IMAGE [dataUrl] — base64 `data:`, для TEXT — только имя. */
data class Attachment(
    val name: String,
    val mime: String,
    val kind: AttachmentKind,
    val dataUrl: String? = null,
) {
    val isImage: Boolean get() = kind == AttachmentKind.IMAGE

    companion object {
        private val TEXT_EXTENSIONS = setOf(
            "txt", "md", "markdown", "log", "json", "csv", "tsv", "yaml", "yml",
            "xml", "html", "htm", "ini", "cfg", "conf", "toml", "properties",
            "kt", "kts", "java", "js", "ts", "jsx", "tsx", "py", "rb", "go", "rs",
            "c", "h", "cpp", "hpp", "cs", "php", "sh", "bash", "sql", "gradle",
        )
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
        )
        private val DOCUMENT_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx")
        private val DOCUMENT_MIMES = setOf(
            "application/pdf",
            "application/msword",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )

        /** Блок, которым текстовый файл вставляется в тело сообщения. */
        fun textBlock(name: String, body: String): String =
            "📄 $name:\n```\n$body\n```"

        /** null — формат не отправляем (вежливый отказ). */
        fun classify(name: String, mime: String?): AttachmentKind? {
            val ext = name.substringAfterLast('.', "").lowercase()
            val m = mime?.lowercase().orEmpty()
            return when {
                m.startsWith("image/") || ext in IMAGE_EXTENSIONS -> AttachmentKind.IMAGE
                ext in DOCUMENT_EXTENSIONS || m in DOCUMENT_MIMES -> AttachmentKind.DOCUMENT
                m.startsWith("text/") || m == "application/json" || ext in TEXT_EXTENSIONS -> AttachmentKind.TEXT
                else -> null
            }
        }

        private val json = Json { ignoreUnknownKeys = true }

        fun encode(attachments: List<Attachment>): String? =
            if (attachments.isEmpty()) null
            else JsonArray(attachments.map { a ->
                JsonObject(buildMap<String, JsonElement> {
                    put("name", JsonPrimitive(a.name))
                    put("mime", JsonPrimitive(a.mime))
                    put("kind", JsonPrimitive(a.kind.name))
                    a.dataUrl?.let { put("dataUrl", JsonPrimitive(it)) }
                })
            }).toString()

        fun decode(raw: String?): List<Attachment> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = json.parseToJsonElement(raw) as? JsonArray ?: return emptyList()
                array.mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val name = (obj["name"] as? JsonPrimitive)?.contentOrNull
                        ?: return@mapNotNull null
                    val mime = (obj["mime"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    val kind = (obj["kind"] as? JsonPrimitive)?.contentOrNull
                        ?.let { runCatching { AttachmentKind.valueOf(it) }.getOrNull() }
                        ?: return@mapNotNull null
                    Attachment(name, mime, kind, (obj["dataUrl"] as? JsonPrimitive)?.contentOrNull)
                }
            }.getOrDefault(emptyList())
        }
    }
}

/** Выбранный файл, прочитанный в форму композера и запроса (порт PendingAttachment). */
data class PendingAttachment(
    val id: String,
    val name: String,
    val mime: String,
    val kind: AttachmentKind,
    val dataUrl: String? = null,
    val text: String? = null,
    val previewUri: String? = null,
) {
    fun toAttachment(): Attachment = Attachment(name, mime, kind, dataUrl)
}

/** Итог разбора выбранного URI (порт PrepareResult). */
sealed interface PrepareResult {
    data class Ready(val pending: PendingAttachment) : PrepareResult
    data object Unsupported : PrepareResult
    data object TooLarge : PrepareResult
    data object Failed : PrepareResult
}
