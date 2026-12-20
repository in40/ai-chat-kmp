package com.in40.aichat.kmp.shared

actual class Platform actual constructor() {
    actual val name: String = "Android SDK ${android.os.Build.VERSION.SDK_INT}"
}
