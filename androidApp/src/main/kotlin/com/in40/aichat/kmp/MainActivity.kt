package com.in40.aichat.kmp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.in40.aichat.kmp.shared.App
import com.in40.aichat.kmp.shared.settings.AndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidContext.appContext = applicationContext
        com.in40.aichat.kmp.shared.util.AppLog.logcatMirror = { line ->
            android.util.Log.i("KmpAppLog", line)
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        setContent { App(BuildConfig.BUILD_STAMP + " · v" + BuildConfig.VERSION_NAME) }
    }
}
