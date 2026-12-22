package com.in40.aichat.kmp.shared.ui

import androidx.compose.runtime.Composable

/** Диалог-просмотрщик готового HTML (дашборды автоматизаций). */
@Composable
expect fun HtmlViewerDialog(title: String, html: String, onDismiss: () -> Unit)
