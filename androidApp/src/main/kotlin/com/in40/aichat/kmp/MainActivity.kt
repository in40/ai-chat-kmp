package com.in40.aichat.kmp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.in40.aichat.kmp.shared.App
import com.in40.aichat.kmp.shared.settings.AndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidContext.appContext = applicationContext
        setContent { App() }
    }
}
