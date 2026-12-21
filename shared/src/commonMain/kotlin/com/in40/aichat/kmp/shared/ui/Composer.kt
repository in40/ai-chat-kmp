package com.in40.aichat.kmp.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * Композер — порт боевого Composer.kt: 5 layout'ов (rows/classic/longpress/
 * chip_top/chip_inside). Долгий тап по круглой кнопке переключает адресата
 * (синий ИФТ ↔ зелёная модель) даже при пустом поле.
 */
@Composable
fun Composer(
    value: String,
    streaming: Boolean,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onSendModel: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onMic: () -> Unit,
    recording: Boolean = false,
    sttBusy: Boolean = false,
    micAvailable: Boolean = true,
    layout: String = "chip_top",
    sendToModel: Boolean = false,
    onToggleTarget: () -> Unit = {},
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            // Композер должен оставаться над клавиатурой и системной панелью.
            .navigationBarsPadding()
            .imePadding(),
    ) {
        val canSend = !streaming && value.isNotBlank()
        when (layout) {
            "classic" -> ClassicRow(value, streaming, canSend, onValueChange, onSend, onSendModel,
                onStop, onAttach, onMic, recording, sttBusy, micAvailable)
            "longpress" -> LongPressRow(value, streaming, canSend, onValueChange, onSend, onSendModel,
                onStop, onAttach, onMic, recording, sttBusy, micAvailable)
            "chip_top", "chip_inside" -> ChipPillRow(
                value, streaming, canSend, onValueChange,
                onSend = { if (sendToModel) onSendModel() else onSend() },
                onStop, onAttach, onMic, recording, sttBusy, micAvailable,
                target = if (sendToModel) "model" else "flow", onToggleTarget = onToggleTarget,
            )
            else -> TwoRows(value, streaming, canSend, onValueChange, onSend, onSendModel,
                onStop, onAttach, onMic, recording, sttBusy, micAvailable)
        }
    }
}

@Composable
private fun AttachButton(onAttach: () -> Unit, streaming: Boolean) {
    IconButton(onClick = onAttach, enabled = !streaming) {
        Icon(Icons.Filled.AttachFile, "Вложить", modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun MicButton(
    onMic: () -> Unit,
    recording: Boolean,
    sttBusy: Boolean,
    streaming: Boolean,
    available: Boolean = true,
) {
    if (!available) return
    IconButton(onClick = onMic, enabled = !streaming && !sttBusy) {
        Icon(
            imageVector = if (recording) Icons.Filled.MicOff else Icons.Filled.Mic,
            contentDescription = if (recording) "Стоп запись" else "Голосовой ввод",
            tint = when {
                recording -> MaterialTheme.colorScheme.error
                sttBusy -> MaterialTheme.colorScheme.outline
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    streaming: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = { Text("Сообщение…") },
        maxLines = 6,
        shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (!streaming) onSend() }),
    )
}

@Composable
private fun StopButton(onStop: () -> Unit) {
    FilledIconButton(onClick = onStop) {
        Icon(Icons.Filled.Stop, "Стоп", modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SendCircle(
    bg: Color,
    desc: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(bg, CircleShape)
            .then(
                if (onLongClick != null) Modifier.combinedClickable(enabled = true, onClick = onClick, onLongClick = onLongClick)
                else Modifier.combinedClickable(enabled = enabled, onClick = onClick)
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.Send, desc, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SendPair(onSend: () -> Unit, onSendModel: () -> Unit, canSend: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SendCircle(BlueFlow, "Отправить в ИФТ-флоу", canSend, onSend)
        SendCircle(GreenModel, "Отправить в модель", canSend, onSendModel)
    }
}

@Composable
private fun ClassicRow(
    value: String, streaming: Boolean, canSend: Boolean,
    onValueChange: (String) -> Unit, onSend: () -> Unit, onSendModel: () -> Unit,
    onStop: () -> Unit, onAttach: () -> Unit, onMic: () -> Unit,
    recording: Boolean, sttBusy: Boolean, micAvailable: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AttachButton(onAttach, streaming)
        MicButton(onMic, recording, sttBusy, streaming, micAvailable)
        InputField(value, onValueChange, onSend, streaming, Modifier.weight(1f))
        if (streaming) StopButton(onStop) else SendPair(onSend, onSendModel, canSend)
    }
}

@Composable
private fun TwoRows(
    value: String, streaming: Boolean, canSend: Boolean,
    onValueChange: (String) -> Unit, onSend: () -> Unit, onSendModel: () -> Unit,
    onStop: () -> Unit, onAttach: () -> Unit, onMic: () -> Unit,
    recording: Boolean, sttBusy: Boolean, micAvailable: Boolean = true,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        InputField(value, onValueChange, onSend, streaming, Modifier.fillMaxWidth())
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AttachButton(onAttach, streaming)
            MicButton(onMic, recording, sttBusy, streaming, micAvailable)
            Spacer(Modifier.weight(1f))
            if (streaming) StopButton(onStop) else SendPair(onSend, onSendModel, canSend)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LongPressRow(
    value: String, streaming: Boolean, canSend: Boolean,
    onValueChange: (String) -> Unit, onSend: () -> Unit, onSendModel: () -> Unit,
    onStop: () -> Unit, onAttach: () -> Unit, onMic: () -> Unit,
    recording: Boolean, sttBusy: Boolean, micAvailable: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    var showModel by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AttachButton(onAttach, streaming)
        MicButton(onMic, recording, sttBusy, streaming, micAvailable)
        InputField(value, onValueChange, onSend, streaming, Modifier.weight(1f))
        if (streaming) {
            StopButton(onStop)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                AnimatedVisibility(visible = showModel) {
                    SendCircle(GreenModel, "Отправить в модель", canSend, onClick = {
                        showModel = false
                        onSendModel()
                    })
                }
                SendCircle(BlueFlow, "Отправить в ИФТ-флоу (удержание — выбор цели)", canSend,
                    onClick = { showModel = false; onSend() },
                    onLongClick = {
                        if (!showModel) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showModel = true
                        }
                    })
            }
        }
    }
}

/** Чип адреса: один тап переключает ИФТ ↔ модель; цвет = цвет адресата. */
@Composable
private fun TargetChip(target: String, onClick: () -> Unit) {
    val isFlow = target != "model"
    Surface(shape = CircleShape, color = if (isFlow) BlueFlow else GreenModel, onClick = onClick) {
        Text(
            text = if (isFlow) "● ИФТ-флоу" else "● Модель",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * Пилюля: скрепка+микрофон слева внутри поля, одна круглая кнопка справа.
 * Долгий тап по кнопке переключает адресата; цвет кнопки всегда показывает,
 * куда уйдёт сообщение.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChipPillRow(
    value: String, streaming: Boolean, canSend: Boolean,
    onValueChange: (String) -> Unit, onSend: () -> Unit,
    onStop: () -> Unit, onAttach: () -> Unit, onMic: () -> Unit,
    recording: Boolean, sttBusy: Boolean, micAvailable: Boolean = true,
    target: String, onToggleTarget: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Спросите что угодно…") },
            maxLines = 6,
            shape = MaterialTheme.shapes.extraLarge,
            leadingIcon = {
                Row(horizontalArrangement = Arrangement.spacedBy((-16).dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onAttach, enabled = !streaming) {
                        Icon(Icons.Filled.AttachFile, "Вложить", modifier = Modifier.size(22.dp))
                    }
                    MicButton(onMic, recording, sttBusy, streaming, micAvailable)
                }
            },
            trailingIcon = {
                Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                    if (streaming) {
                        StopButton(onStop)
                    } else {
                        // Всегда нажимаема: долгий тап переключает цель и при пустом поле.
                        SendCircle(
                            bg = if (target == "model") GreenModel else BlueFlow,
                            desc = "Отправить (долгое нажатие — сменить цель)",
                            enabled = canSend,
                            onClick = { if (canSend) onSend() },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleTarget()
                            },
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (!streaming) onSend() }),
        )
    }
}
