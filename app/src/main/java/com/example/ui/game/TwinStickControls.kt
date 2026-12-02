package com.example.ui.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssetRepository
import com.example.game.GameData
import com.example.game.StickInput
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ComicPanelViolet
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LilacInk
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun GameControlsOverlay(
    activeWeapon: Int,
    assets: AssetRepository,
    onMoveChange: (StickInput) -> Unit,
    onAttackPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose {
            onMoveChange(StickInput())
            onAttackPressedChange(false)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Left: Smooth 360-degree Virtual Movement Joystick ONLY
        VirtualMovementJoystick(
            accentColor = ToxicSlimeGreen,
            deadzoneRatio = 0.12f,
            onStickChange = onMoveChange,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(148.dp)
                .testTag("move_joystick")
        )

        // Right: Dedicated Attack Button ONLY
        DedicatedAttackButton(
            activeWeapon = activeWeapon,
            assets = assets,
            onPressedChange = onAttackPressedChange,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 10.dp)
                .size(96.dp)
                .testTag("attack_button")
        )
    }
}

@Composable
private fun VirtualMovementJoystick(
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
                                if (strength > deadzoneRatio) {
                                    onStickChange(
                                        StickInput(
                                            x = nx * strength,
                                            y = ny * strength,
                                            active = true
                                        )
                                    )
                                } else {
                                    onStickChange(StickInput(0f, 0f, false))
                                }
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
            val outerRadius = size.minDimension * 0.43f
            val knobRadius = size.minDimension * 0.19f
            val rimAlpha = if (isEngaged) 0.95f else 0.52f
            val fillAlpha = if (isEngaged) 0.24f else 0.14f

            drawCircle(
                color = InkBlack.copy(alpha = 0.48f),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = accentColor.copy(alpha = fillAlpha),
                radius = outerRadius * 0.85f,
                center = center
            )
            drawCircle(
                color = accentColor.copy(alpha = rimAlpha),
                radius = outerRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = outerRadius * 0.46f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Subtle directional cardinal markers
            val tickDist = outerRadius * 0.72f
            val tickRadius = 2.5.dp.toPx()
            val tickColor = Color.White.copy(alpha = 0.35f)
            drawCircle(tickColor, tickRadius, center + Offset(0f, -tickDist))
            drawCircle(tickColor, tickRadius, center + Offset(0f, tickDist))
            drawCircle(tickColor, tickRadius, center + Offset(-tickDist, 0f))
            drawCircle(tickColor, tickRadius, center + Offset(tickDist, 0f))

            val knobCenter = center + knobOffset
            drawCircle(
                color = InkBlack.copy(alpha = 0.58f),
                radius = knobRadius + 2.dp.toPx(),
                center = knobCenter + Offset(0f, 2.dp.toPx())
            )
            drawCircle(
                color = if (isEngaged) accentColor else Color.White.copy(alpha = 0.82f),
                radius = knobRadius,
                center = knobCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun DedicatedAttackButton(
    activeWeapon: Int,
    assets: AssetRepository,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 700f),
        label = "attack_btn_scale"
    )
    val iconKey = GameData.weaponIconKeys[activeWeapon] ?: "GrBulletFireExtinguisher"
    val weaponBitmap = remember(iconKey, assets.isLoaded) {
        assets.getSprite(iconKey)?.asImageBitmap()
    }
    val cdAttack = stringResource(R.string.cd_attack_button)

    Surface(
        color = if (isPressed) NeonMagenta else ComicPanelViolet.copy(alpha = 0.88f),
        shape = CircleShape,
        border = BorderStroke(
            width = if (isPressed) 4.dp else 3.dp,
            color = if (isPressed) CoinGold else NeonMagenta
        ),
        shadowElevation = if (isPressed) 2.dp else 8.dp,
        modifier = modifier
            .scale(scale)
            .semantics {
                contentDescription = cdAttack
                role = Role.Button
            }
            .pointerInput(Unit) {
                var activePointerId: PointerId? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (activePointerId == null && change.pressed) {
                                activePointerId = change.id
                                isPressed = true
                                onPressedChange(true)
                                change.consume()
                            } else if (change.id == activePointerId) {
                                if (!change.pressed) {
                                    activePointerId = null
                                    isPressed = false
                                    onPressedChange(false)
                                }
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (weaponBitmap != null) {
                Image(
                    bitmap = weaponBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(38.dp)
                )
            }
            Text(
                text = stringResource(R.string.attack_button_label),
                style = MaterialTheme.typography.labelLarge,
                color = if (isPressed) InkBlack else LilacInk
            )
        }
    }
}
