package com.example.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.StickInput
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun TwinStickControls(
    onMoveChange: (StickInput) -> Unit,
    onAimChange: (StickInput) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        VirtualThumbstick(
            accentColor = ToxicSlimeGreen,
            deadzoneRatio = 0.14f,
            onStickChange = onMoveChange,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(144.dp)
                .testTag("move_joystick")
        )

        VirtualThumbstick(
            accentColor = NeonMagenta,
            deadzoneRatio = 0.18f,
            onStickChange = onAimChange,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(144.dp)
                .testTag("aim_joystick")
        )
    }
}

@Composable
private fun VirtualThumbstick(
    accentColor: Color,
    deadzoneRatio: Float,
    onStickChange: (StickInput) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isEngaged by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.pointerInput(Unit) {
            var activePointerId: PointerId? = null
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = (min(size.width, size.height) * 0.36f).coerceAtLeast(1f)

                    for (change in event.changes) {
                        if (activePointerId == null && change.pressed) {
                            activePointerId = change.id
                            isEngaged = true
                        }
                        if (change.id == activePointerId) {
                            if (!change.pressed) {
                                activePointerId = null
                                isEngaged = false
                                knobOffset = Offset.Zero
                                onStickChange(StickInput(0f, 0f, false))
                            } else {
                                val delta = change.position - center
                                val dist = hypot(delta.x, delta.y)
                                val clamped = min(dist, maxRadius)
                                val nx = if (dist > 0.001f) delta.x / dist else 0f
                                val ny = if (dist > 0.001f) delta.y / dist else 0f
                                val strength = (dist / maxRadius).coerceIn(0f, 1f)
                                knobOffset = Offset(nx * clamped, ny * clamped)
                                onStickChange(
                                    StickInput(
                                        x = nx * strength,
                                        y = ny * strength,
                                        active = strength > deadzoneRatio
                                    )
                                )
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.42f
            val knobRadius = size.minDimension * 0.19f
            val rimAlpha = if (isEngaged) 0.92f else 0.45f
            val fillAlpha = if (isEngaged) 0.24f else 0.14f

            // Outer translucent base pad
            drawCircle(
                color = Color(0xFF0A0512).copy(alpha = 0.42f),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = accentColor.copy(alpha = fillAlpha),
                radius = outerRadius * 0.84f,
                center = center
            )
            // Outer ring
            drawCircle(
                color = accentColor.copy(alpha = rimAlpha),
                radius = outerRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            // Subtle inner guide ring
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = outerRadius * 0.46f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Thumb knob
            val knobCenter = center + knobOffset
            drawCircle(
                color = Color(0xFF0A0512).copy(alpha = 0.55f),
                radius = knobRadius + 2.dp.toPx(),
                center = knobCenter + Offset(0f, 2.dp.toPx())
            )
            drawCircle(
                color = if (isEngaged) accentColor else Color.White.copy(alpha = 0.78f),
                radius = knobRadius,
                center = knobCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}
