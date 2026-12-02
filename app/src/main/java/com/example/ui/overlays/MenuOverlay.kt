package com.example.ui.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SaveProfile
import com.example.game.GameData
import com.example.ui.theme.BossArcanePurple
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ComicBorderPurple
import com.example.ui.theme.ComicPanelViolet
import com.example.ui.theme.DeepNightCanvas
import com.example.ui.theme.ElevatedCardViolet
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LilacInk
import com.example.ui.theme.MutedLilac
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen
import kotlin.math.roundToInt

@Composable
fun MenuOverlay(
    profile: SaveProfile,
    onStartStoryLevel: (Int) -> Unit,
    onStartSurvival: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenShop: () -> Unit,
    onToggleSound: () -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onToggleHaptics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2B1348),
                        DeepNightCanvas,
                        InkBlack
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Hero & Mode Actions
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = NeonMagenta,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(2.dp, InkBlack)
                ) {
                    Text(
                        text = "ARCADE EDITION",
                        style = MaterialTheme.typography.labelMedium,
                        color = LilacInk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayLarge,
                    color = LilacInk,
                    maxLines = 2
                )

                Text(
                    text = stringResource(R.string.menu_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedLilac
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Survival Mode CTA
                Button(
                    onClick = onStartSurvival,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMagenta,
                        contentColor = LilacInk
                    ),
                    border = BorderStroke(2.dp, InkBlack),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("survival_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.survival_button),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        color = InkBlack.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.survival_best_format, profile.bestSurvivalScore),
                            style = MaterialTheme.typography.labelMedium,
                            color = CoinGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2-Player WebSocket Co-op CTA
                Button(
                    onClick = onOpenMultiplayer,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToxicSlimeGreen,
                        contentColor = InkBlack
                    ),
                    border = BorderStroke(2.dp, InkBlack),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("multiplayer_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.multiplayer_button),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        color = InkBlack.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "WS 2P",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkBlack,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Upgrade Shop CTA
                Button(
                    onClick = onOpenShop,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElevatedCardViolet,
                        contentColor = LilacInk
                    ),
                    border = BorderStroke(2.dp, CoinGold.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("menu_shop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ShoppingCart,
                        contentDescription = null,
                        tint = CoinGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.shop_button),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = stringResource(R.string.cd_coin_icon),
                        tint = CoinGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${profile.coins}",
                        style = MaterialTheme.typography.titleLarge,
                        color = CoinGold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Audio Master & Haptics quick toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuTogglePill(
                        label = stringResource(R.string.sound_label),
                        enabled = profile.soundEnabled,
                        icon = {
                            Icon(
                                imageVector = if (profile.soundEnabled) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = stringResource(R.string.cd_sound_toggle),
                                tint = if (profile.soundEnabled) ToxicSlimeGreen else MutedLilac,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onToggleSound,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sound_toggle")
                    )

                    MenuTogglePill(
                        label = stringResource(R.string.haptics_label),
                        enabled = profile.hapticsEnabled,
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = stringResource(R.string.cd_haptics_toggle),
                                tint = if (profile.hapticsEnabled) ToxicSlimeGreen else MutedLilac,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onToggleHaptics,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("haptics_toggle")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Separate Music & SFX Volume Controls
                Surface(
                    color = ComicPanelViolet,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, ComicBorderPurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        VolumeSliderRow(
                            label = stringResource(R.string.music_volume_label),
                            value = profile.musicVolume,
                            enabled = profile.soundEnabled,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = CoinGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onValueChange = onMusicVolumeChange,
                            sliderTag = "menu_music_slider"
                        )
                        VolumeSliderRow(
                            label = stringResource(R.string.sfx_volume_label),
                            value = profile.sfxVolume,
                            enabled = profile.soundEnabled,
                            icon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = ToxicSlimeGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onValueChange = onSfxVolumeChange,
                            sliderTag = "menu_sfx_slider"
                        )
                    }
                }
            }

            // Right Story Levels Panel
            Surface(
                color = ComicPanelViolet.copy(alpha = 0.94f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(2.dp, ComicBorderPurple),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.story_levels_heading),
                            style = MaterialTheme.typography.headlineMedium,
                            color = CoinGold
                        )
                        Text(
                            text = "${profile.completedLevels}/5 CLEARED",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToxicSlimeGreen
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GameData.levels.forEach { lvl ->
                            val unlocked = lvl.index <= profile.completedLevels
                            val cleared = lvl.index < profile.completedLevels
                            StoryLevelRow(
                                levelNumber = lvl.index + 1,
                                bossSubtitle = lvl.subtitle,
                                unlocked = unlocked,
                                cleared = cleared,
                                onClick = { onStartStoryLevel(lvl.index) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.controls_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedLilac,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StoryLevelRow(
    levelNumber: Int,
    bossSubtitle: String,
    unlocked: Boolean,
    cleared: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        cleared -> ToxicSlimeGreen.copy(alpha = 0.7f)
        unlocked -> BossArcanePurple
        else -> ComicBorderPurple.copy(alpha = 0.45f)
    }

    Surface(
        color = if (unlocked) ElevatedCardViolet else InkBlack.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .alpha(if (unlocked) 1f else 0.55f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = unlocked, onClick = onClick)
            .testTag("level_button_$levelNumber")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = if (unlocked) NeonMagenta else ComicBorderPurple,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$levelNumber",
                        style = MaterialTheme.typography.titleLarge,
                        color = LilacInk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
                Column {
                    Text(
                        text = "STAGE $levelNumber",
                        style = MaterialTheme.typography.titleMedium,
                        color = LilacInk
                    )
                    Text(
                        text = bossSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedLilac
                    )
                }
            }

            if (!unlocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.cd_locked_level, levelNumber),
                    tint = MutedLilac,
                    modifier = Modifier.size(20.dp)
                )
            } else if (cleared) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = ToxicSlimeGreen,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = CoinGold,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun MenuTogglePill(
    label: String,
    enabled: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ComicPanelViolet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.5.dp,
            if (enabled) ToxicSlimeGreen.copy(alpha = 0.65f) else ComicBorderPurple
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                icon()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = LilacInk
                )
            }
            Text(
                text = stringResource(if (enabled) R.string.on_label else R.string.off_label),
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) ToxicSlimeGreen else MutedLilac
            )
        }
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    value: Float,
    enabled: Boolean,
    icon: @Composable () -> Unit,
    onValueChange: (Float) -> Unit,
    sliderTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) LilacInk else MutedLilac,
            modifier = Modifier.width(38.dp)
        )
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = ToxicSlimeGreen,
                activeTrackColor = ToxicSlimeGreen,
                inactiveTrackColor = InkBlack.copy(alpha = 0.6f)
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(sliderTag)
        )
        Text(
            text = "${(value * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = CoinGold,
            modifier = Modifier.width(32.dp)
        )
    }
}

