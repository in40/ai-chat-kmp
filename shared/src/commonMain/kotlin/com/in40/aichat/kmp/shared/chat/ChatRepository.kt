package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.net.Role
import kotlinx.datetime.Clock

/** Персистентная история диалога (SQLDelight), включая оценку 👍/👎. */
class ChatRepository(private val db: ChatDatabase) {

    data class Stored(val id: Long, val role: Role, val content: String, val rating: Long?)

    fun history(): List<Stored> = db.messageQueries.all().executeAsList().map {
        Stored(it.id, roleOf(it.role), it.content, it.rating)
    }

    /** Вставляет сообщение и возвращает его id (одна транзакция на том же соединении). */
    fun insertAndId(role: Role, content: String): Long = db.messageQueries.transactionWithResult {
        db.messageQueries.insert(role.wire, content, Clock.System.now().toEpochMilliseconds())
        db.messageQueries.lastId().executeAsOne()
    }

    fun rate(id: Long, rating: Long?) = db.messageQueries.setRating(rating, id)

    fun clear() = db.messageQueries.clear()

    private fun roleOf(wire: String): Role =
        Role.entries.firstOrNull { it.wire == wire } ?: Role.USER
}
