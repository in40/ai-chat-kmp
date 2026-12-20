package com.in40.aichat.kmp.shared.ui

import android.content.Intent
import com.in40.aichat.kmp.shared.settings.AndroidContext

actual fun shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    AndroidContext.appContext
        .startActivity(Intent.createChooser(send, "Экспорт переписки").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
