package com.in40.aichat.kmp.shared.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.in40.aichat.kmp.shared.settings.AndroidContext

actual fun createDriver(): SqlDriver =
    AndroidSqliteDriver(ChatDatabase.Schema, AndroidContext.appContext, "chat.db")
