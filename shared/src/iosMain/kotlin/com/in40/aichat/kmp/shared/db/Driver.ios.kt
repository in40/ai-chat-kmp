package com.in40.aichat.kmp.shared.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver

actual fun createDriver(): SqlDriver =
    NativeSqliteDriver(ChatDatabase.Schema, "chat.db")
