package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.net.Role
import kotlinx.datetime.Clock

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Персистентные диалоги-сессии (SQLDelight): история, оценки, поиск, заголовки. */
class ChatRepository(private val db: ChatDatabase) {

    data class Stored(
        val id: Long,
        val role: Role,
        val content: String,
        val rating: Long?,
        val attachments: String? = null,
    )
    data class Session(val id: String, val title: String, val createdAt: Long)

    fun sessions(): List<Session> =
        db.messageQueries.sessions().executeAsList().map { Session(it.id, it.title, it.createdAt) }

    fun ensureSession(id: String) {
        if (sessions().none { it.id == id }) {
            db.messageQueries.addSession(id, "AI Chat", Clock.System.now().toEpochMilliseconds())
        }
    }

    fun createSession(): String {
        val id = "s" + Clock.System.now().toEpochMilliseconds()
        db.messageQueries.addSession(id, "AI Chat", Clock.System.now().toEpochMilliseconds())
        return id
    }

    fun renameSession(id: String, title: String) = db.messageQueries.renameSession(title, id)

    fun deleteSession(id: String) = db.messageQueries.transaction {
        db.messageQueries.delSessionMessages(id)
        db.messageQueries.delSession(id)
    }

    fun sessionTitle(id: String): String? = sessions().firstOrNull { it.id == id }?.title

    data class SessionRow(val id: String, val title: String, val preview: String, val time: String)

    /** Строки диалогов для drawer: заголовок, предпросмотр последнего сообщения, время. */
    fun sessionRows(): List<SessionRow> = sessions().map { s ->
        val last = db.messageQueries.lastMessage(s.id).executeAsOneOrNull()
        val preview = if (last == null) "Нет сообщений"
        else (if (last.role == "user") "Вы: " else "Ассистент: ") +
            last.content.replace('\n', ' ').trim().take(60)
        SessionRow(s.id, s.title, preview, last?.let { fmtTime(it.createdAt) } ?: "")
    }

    private fun fmtTime(ms: Long): String {
        val ldt = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault())
        return ldt.hour.toString().padStart(2, '0') + ":" + ldt.minute.toString().padStart(2, '0')
    }

    fun history(sid: String): List<Stored> = db.messageQueries.allBySession(sid).executeAsList().map {
        Stored(it.id, roleOf(it.role), it.content, it.rating, it.attachments)
    }

    /** Вставляет сообщение и возвращает его id (одна транзакция на том же соединении). */
    fun insertAndId(sid: String, role: Role, content: String, attachments: String? = null): Long =
        db.messageQueries.transactionWithResult {
            db.messageQueries.insert(role.wire, content, Clock.System.now().toEpochMilliseconds(), sid, attachments)
            db.messageQueries.lastId().executeAsOne()
        }

    fun rate(id: Long, rating: Long?) = db.messageQueries.setRating(rating, id)

    fun deleteMessage(id: Long) = db.messageQueries.delMessage(id)

    fun deleteFrom(sid: String, fromId: Long) = db.messageQueries.delMessagesFrom(sid, fromId)

    /** (👍, 👎) — количество оценок по всем диалогам. */
    fun ratingStats(): Pair<Int, Int> {
        var up = 0; var down = 0
        db.messageQueries.ratingStats().executeAsList().forEach { row ->
            when (row.rating) { 1L -> up = row.n.toInt(); -1L -> down = row.n.toInt(); else -> Unit }
        }
        return up to down
    }

    data class Hit(val sessionId: String, val role: Role, val content: String)

    fun search(query: String): List<Hit> =
        db.messageQueries.search(query).executeAsList().map {
            Hit(it.sessionId ?: "", roleOf(it.role), it.content)
        }

    fun templates(): List<Pair<Long, Pair<String, String>>> =
        db.messageQueries.templates().executeAsList().map { it.id to (it.title to it.body) }

    fun addTemplate(title: String, body: String) = db.messageQueries.addTemplate(title, body)

    fun deleteTemplate(id: Long) = db.messageQueries.delTemplate(id)

    fun clear(sid: String) = db.messageQueries.clear(sid)

    private fun roleOf(wire: String): Role =
        Role.entries.firstOrNull { it.wire == wire } ?: Role.USER
}
