package com.in40.aichat.kmp.shared.chat

import com.in40.aichat.kmp.shared.db.ChatDatabase
import com.in40.aichat.kmp.shared.net.Role
import kotlinx.datetime.Clock

/** Персистентная история диалога (SQLDelight). */
class ChatRepository(private val db: ChatDatabase) {

    fun history(): List<Pair<Role, String>> =
        db.messageQueries.all().executeAsList().map { roleOf(it.role) to it.content }

    fun insert(role: Role, content: String) {
        db.messageQueries.insert(role.wire, content, Clock.System.now().toEpochMilliseconds())
    }

    fun clear() = db.messageQueries.clear()

    private fun roleOf(wire: String): Role =
        Role.entries.firstOrNull { it.wire == wire } ?: Role.USER
}
