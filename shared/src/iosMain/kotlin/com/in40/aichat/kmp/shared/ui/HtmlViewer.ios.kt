package com.in40.aichat.kmp.shared.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.WebKit.WKWebView

/** iOS: WKWebView (трафик туннелируется MAM SDK автоматически, iOS 17+). */
@Composable
actual fun HtmlViewerDialog(title: String, html: String, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp))
                UIKitView(
                    factory = {
                        WKWebView().apply { loadHTMLString(html, baseURL = null) }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                Row(Modifier.fillMaxWidth().padding(12.dp)) {
                    TextButton(onClick = {
                        html.takeIf { it.startsWith("http") }?.let {
                            UIApplication.sharedApplication.openURL(NSURL(string = it))
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Поделиться") }
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Закрыть") }
                }
            }
        }
    }
}
