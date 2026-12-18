package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GameKeyProfile
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import com.example.data.PresetLibrary
import com.example.data.VirtualMouseCodes
import com.example.ui.components.KeycapBadge
import com.example.ui.components.TvActionButton
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary

@Composable
fun PracticeArenaScreen(
    activeProfile: GameKeyProfile?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val bindings = remember(activeProfile) {
        if (activeProfile != null) {
            PresetLibrary.deserializeBindings(activeProfile.bindingsJson).filter { it.enabled }
        } else {
            PresetLibrary.freeFirePcEmulatorBindings()
        }
    }

    var pressedKeys by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lastTriggered by remember { mutableStateOf("Press WASD, Space, Mouse Click, or TV Remote buttons!") }
    val eventLog = remember { mutableStateListOf<String>() }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun recordHit(keyCode: Int, sourceLabel: String) {
        val matched = bindings.firstOrNull {
            it.keyCode == keyCode || it.secondaryKeyCodes.contains(keyCode)
        }
        val keyStr = KeyCodeTranslator.formatKeyCode(keyCode)
        val msg = if (matched != null) {
            "[$keyStr] -> ${matched.actionLabel}"
        } else {
            "[$keyStr] ($sourceLabel) — Unmapped"
        }
        lastTriggered = msg
        eventLog.add(0, msg)
        if (eventLog.size > 12) eventLog.removeAt(eventLog.lastIndex)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 24.dp, vertical = 18.dp)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    return@onPreviewKeyEvent false
                }
                if (ev.type == KeyEventType.KeyDown) {
                    pressedKeys = pressedKeys + native.keyCode
                    if (native.repeatCount == 0) {
                        val src = KeyCodeTranslator.detectSource(native).name
                        recordHit(native.keyCode, src)
                    }
                    true
                } else if (ev.type == KeyEventType.KeyUp) {
                    pressedKeys = pressedKeys - native.keyCode
                    true
                } else {
                    false
                }
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TvActionButton(
                label = "Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                modifier = Modifier.testTag("practice_back_button")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTROL TEST ARENA • ${activeProfile?.gameName?.uppercase() ?: "FREE FIRE DEFAULT"}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = lastTriggered,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan
                )
            }
            KeycapBadge("LIVE INPUT TEST", accentColor = EmeraldActive)
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Live Interactive HUD Range
            Box(
                modifier = Modifier
                    .weight(1.5f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0A1019))
                    .border(2.dp, HairlineBorder, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press) {
                                    if (event.buttons.isSecondaryPressed) {
                                        recordHit(VirtualMouseCodes.MOUSE_RIGHT, "MOUSE")
                                    } else if (event.buttons.isPrimaryPressed) {
                                        recordHit(VirtualMouseCodes.MOUSE_LEFT, "MOUSE")
                                    }
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Crosshair center
                    drawCircle(
                        color = ElectricCyan.copy(alpha = 0.5f),
                        radius = 22f,
                        center = Offset(w * 0.5f, h * 0.5f),
                        style = Stroke(width = 3f)
                    )
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.6f),
                        start = Offset(w * 0.5f - 34f, h * 0.5f),
                        end = Offset(w * 0.5f + 34f, h * 0.5f),
                        strokeWidth = 2f
                    )
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.6f),
                        start = Offset(w * 0.5f, h * 0.5f - 34f),
                        end = Offset(w * 0.5f, h * 0.5f + 34f),
                        strokeWidth = 2f
                    )

                    for (node: KeyBindingNode in bindings) {
                        val cx = node.xPercent * w
                        val cy = node.yPercent * h
                        val active = pressedKeys.contains(node.keyCode) ||
                            node.secondaryKeyCodes.any { pressedKeys.contains(it) }

                        if (node.type == MappingType.JOYSTICK_4WAY) {
                            val radius = node.radiusPercent * w * 0.6f
                            drawCircle(
                                color = if (active) BlazeOrange.copy(alpha = 0.4f) else ElectricCyan.copy(alpha = 0.16f),
                                radius = radius,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = if (active) BlazeOrange else ElectricCyan,
                                radius = radius,
                                center = Offset(cx, cy),
                                style = Stroke(width = 4f)
                            )
                        } else {
                            drawCircle(
                                color = if (active) BlazeOrange else Color(0xAA18202E),
                                radius = 26f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = if (active) Color.White else BlazeOrange,
                                radius = 26f,
                                center = Offset(cx, cy),
                                style = Stroke(width = 3f)
                            )
                        }
                    }
                }

                Text(
                    text = "Press keys on TV Remote, Keyboard, Mouse, or Gamepad to light up controls",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                )
            }

            // Live Input Telemetry Log
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GunmetalCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxHeight()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "INPUT TELEMETRY LOG",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    if (eventLog.isEmpty()) {
                        Text(
                            text = "Waiting for input events…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(eventLog) { line ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ObsidianBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (line.contains("Unmapped")) TextSecondary else EmeraldActive,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
