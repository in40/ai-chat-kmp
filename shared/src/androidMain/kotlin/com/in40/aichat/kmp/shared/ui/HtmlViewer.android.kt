package com.in40.aichat.kmp.shared.ui

import android.webkit.WebView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Android: WebView без JavaScript (данные из корпоративных API — разметка не должна исполнять код).
 * Полноэкранный: WebView занимает всё место, кнопки — узкая строка снизу.
 */
@Composable
actual fun HtmlViewerDialog(title: String, html: String, onDismiss: () -> Unit) {
    // Компоновщик Dialog-окна в Compose 1.7 игнорирует fillMaxSize по высоте (wrap_content),
    // поэтому размеры окна ставим напрямую через DialogWindowProvider.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val hostView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (hostView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.apply {
                setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        }
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                )
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { shareText(html) }, modifier = Modifier.weight(1f)) {
                        Text("Поделиться")
                    }
                    Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Закрыть") }
                }
            }
        }
    }
}
