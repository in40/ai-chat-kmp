package com.in40.aichat.kmp.shared.db

import app.cash.sqldelight.db.SqlDriver

/** Android — AndroidSqliteDriver, iOS — NativeSqliteDriver. */
expect fun createDriver(): SqlDriver
