package com.in40.aichat.kmp.shared.ui

import platform.Foundation.NSLog

actual fun shareText(text: String) {
    // TODO на Mac: UIActivityViewController (share sheet).
    NSLog("shareText stub: %d chars", text.length)
}
