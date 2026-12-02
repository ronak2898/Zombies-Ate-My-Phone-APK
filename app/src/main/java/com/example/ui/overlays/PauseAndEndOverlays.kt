package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SaveProfile
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ComicBorderPurple
import com.example.ui.theme.ComicPanelViolet
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DeepNightCanvas
import com.example.ui.theme.ElevatedCardViolet
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LilacInk
import com.example.ui.theme.MutedLilac
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen
import kotlin.math.roundToInt

@Composable
fun LoadingOverlay(
    progress: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF2B1348), DeepNightCanvas, InkBlack)
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name).uppercase(),
                style = MaterialTheme.typography.displayMedium,
                color = NeonMagenta,
                textAlign = TextAlign.Center
            )
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = ToxicSlimeGreen,
                trackColor = ElevatedCardViolet,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = "${stringResource(R.string.loading_assets)} ${(progress * 100f).roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedLilac
            )
        }
    }
}

@Composable
fun PauseOverlay(
    profile: SaveProfile,
    isMultiplayer: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onQuitToMenu: () -> Unit,
    onToggleSound: () -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onToggleHaptics: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onResume() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkBlack.copy(alpha = 0.72f))
            .safeDrawingPadding()
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ComicPanelViolet.copy(alpha = 0.98f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(2.5.dp, NeonMagenta),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = CoinGold
                )

                // Master Audio & Haptics switches
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PauseSwitchChip(
                        label = stringResource(R.string.sound_label),
                        checked = profile.soundEnabled,
                        onToggle = onToggleSound,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_sound_toggle")
                    )
                    PauseSwitchChip(
                        label = stringResource(R.string.haptics_label),
                        checked = profile.hapticsEnabled,
                        onToggle = onToggleHaptics,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_haptics_toggle")
                    )
                }

                // Separate Music & SFX Volume Sliders
                Surface(
                    color = ElevatedCardViolet,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, ComicBorderPurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        PauseVolumeRow(
                            label = stringResource(R.string.music_volume_label),
                            value = profile.musicVolume,
                            enabled = profile.soundEnabled,
                            accent = CoinGold,
                            onValueChange = onMusicVolumeChange,
                            sliderTag = "pause_music_slider"
                        )
                        PauseVolumeRow(
                            label = stringResource(R.string.sfx_volume_label),
                            value = profile.sfxVolume,
                            enabled = profile.soundEnabled,
                            accent = ToxicSlimeGreen,
                            onValueChange = onSfxVolumeChange,
                            sliderTag = "pause_sfx_slider"
                        )
                    }
                }

                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToxicSlimeGreen,
                        contentColor = InkBlack
                    ),
                    border = BorderStroke(2.dp, InkBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("resume_button")
                ) {
                    Text(
                        text = stringResource(R.string.resume_button),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isMultiplayer) {
                        Button(
                            onClick = onRestart,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElevatedCardViolet,
                                contentColor = LilacInk
                            ),
                            border = BorderStroke(1.5.dp, ComicBorderPurple),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("restart_button")
                        ) {
                            Text(
                                text = stringResource(R.string.restart_button),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Button(
                        onClick = onQuitToMenu,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMagenta.copy(alpha = 0.85f),
                            contentColor = LilacInk
                        ),
                        border = BorderStroke(1.5.dp, InkBlack),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quit_menu_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (isMultiplayer) R.string.mp_leave_room_btn else R.string.quit_to_menu
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseVolumeRow(
    label: String,
    value: Float,
    enabled: Boolean,
    accent: Color,
    onValueChange: (Float) -> Unit,
    sliderTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) LilacInk else MutedLilac,
            modifier = Modifier.widthIn(min = 48.dp)
        )
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = InkBlack.copy(alpha = 0.6f)
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(sliderTag)
        )
        Text(
            text = "${(value * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.widthIn(min = 34.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PauseSwitchChip(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedCardViolet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, ComicBorderPurple),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = LilacInk
            )
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = InkBlack,
                    checkedTrackColor = ToxicSlimeGreen,
                    uncheckedThumbColor = MutedLilac,
                    uncheckedTrackColor = InkBlack.copy(alpha = 0.6f)
                )
            )
        }
    }
}

@Composable
fun VictoryOverlay(
    levelNumber: Int,
    score: Int,
    earnedCoins: Int,
    totalCoins: Int,
    hasNextLevel: Boolean,
    onNextOrMenu: () -> Unit,
    onOpenShop: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNextOrMenu() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkBlack.copy(alpha = 0.76f))
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ComicPanelViolet.copy(alpha = 0.98f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(2.5.dp, ToxicSlimeGreen),
            modifier = Modifier.widthIn(max = 480.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.level_cleared_title, levelNumber),
                    style = MaterialTheme.typography.displayMedium,
                    color = ToxicSlimeGreen,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatBox(
                        label = stringResource(R.string.score_label),
                        value = "$score",
                        valueColor = LilacInk,
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = stringResource(R.string.coins_earned_label),
                        value = "+$earnedCoins",
                        valueColor = CoinGold,
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = stringResource(R.string.total_coins_label),
                        value = "$totalCoins",
                        valueColor = CoinGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNextOrMenu,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToxicSlimeGreen,
                            contentColor = InkBlack
                        ),
                        border = BorderStroke(2.dp, InkBlack),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp)
                            .testTag("win_primary_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (hasNextLevel) R.string.next_level_button else R.string.back_to_menu_button
                            ),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }

                    Button(
                        onClick = onOpenShop,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElevatedCardViolet,
                            contentColor = CoinGold
                        ),
                        border = BorderStroke(1.5.dp, CoinGold),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(50.dp)
                            .testTag("win_shop_button")
                    ) {
                        Text(
                            text = "SHOP",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    score: Int,
    bestSurvivalScore: Int,
    isSurvival: Boolean,
    isNewRecord: Boolean,
    totalCoins: Int,
    onRetry: () -> Unit,
    onOpenShop: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onMenu() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkBlack.copy(alpha = 0.8f))
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ComicPanelViolet.copy(alpha = 0.98f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(2.5.dp, DangerRed),
            modifier = Modifier.widthIn(max = 500.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.game_over_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = NeonMagenta,
                    textAlign = TextAlign.Center
                )

                if (isNewRecord) {
                    Surface(
                        color = CoinGold,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.new_best_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = InkBlack,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatBox(
                        label = stringResource(R.string.score_label),
                        value = "$score",
                        valueColor = LilacInk,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSurvival) {
                        StatBox(
                            label = "BEST",
                            value = "$bestSurvivalScore",
                            valueColor = ToxicSlimeGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StatBox(
                        label = stringResource(R.string.total_coins_label),
                        value = "$totalCoins",
                        valueColor = CoinGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMagenta,
                            contentColor = LilacInk
                        ),
                        border = BorderStroke(2.dp, InkBlack),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(50.dp)
                            .testTag("lose_retry_button")
                    ) {
                        Text(
                            text = stringResource(R.string.try_again_button),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }

                    Button(
                        onClick = onOpenShop,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElevatedCardViolet,
                            contentColor = CoinGold
                        ),
                        border = BorderStroke(1.5.dp, CoinGold),
                        modifier = Modifier
                            .weight(0.85f)
                            .height(50.dp)
                            .testTag("lose_shop_button")
                    ) {
                        Text(
                            text = "SHOP",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Button(
                        onClick = onMenu,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElevatedCardViolet,
                            contentColor = LilacInk
                        ),
                        border = BorderStroke(1.5.dp, ComicBorderPurple),
                        modifier = Modifier
                            .weight(0.85f)
                            .height(50.dp)
                            .testTag("lose_menu_button")
                    ) {
                        Text(
                            text = "MENU",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedCardViolet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, ComicBorderPurple),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedLilac
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = valueColor
            )
        }
    }
}
