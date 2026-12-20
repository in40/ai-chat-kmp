package com.in40.aichat.kmp.shared

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Точка входа для iOS: SwiftUI/UIKit-шелл оборачивает этот UIViewController. */
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
