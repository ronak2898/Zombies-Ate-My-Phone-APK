package com.example.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssetRepository
import com.example.game.GameData
import com.example.game.HudSnapshot
import com.example.ui.theme.BossArcanePurple
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ComicBorderPurple
import com.example.ui.theme.ComicPanelViolet
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LilacInk
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen
import com.example.ui.theme.WarningAmber

@Composable
fun GameHud(
    hud: HudSnapshot,
    assets: AssetRepository,
    onSelectWeapon: (Int) -> Unit,
    onPauseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Subtle red damage vignette pulse when taking hits
        if (hud.damageVignetteAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                DangerRed.copy(alpha = hud.damageVignetteAlpha * 0.55f)
                            )
                        )
                    )
            )
        }

        // Top HUD bar + Boss bar + Wave banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Health bar + lives hearts (+ co-op partner pill)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HealthMeterPill(
                            hpFraction = hud.hpFraction,
                            hpCurrent = hud.hpCurrent,
                            hpMax = hud.hpMax
                        )
                        LivesBadge(lives = hud.lives)
                    }
                    if (hud.isMultiplayer) {
                        PartnerStatusPill(
                            name = hud.partnerName.ifBlank { "Player 2" },
                            connected = hud.partnerConnected,
                            hpFraction = hud.partnerHpFraction
                        )
                    }
                }

                // Center: Stage / Wave comic tag
                Surface(
                    color = ComicPanelViolet.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(2.dp, ComicBorderPurple)
                ) {
                    Text(
                        text = hud.stageLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = LilacInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right: Coins + Score + Pause
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HudMetricChip(
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = stringResource(R.string.cd_coin_icon),
                                tint = CoinGold,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        value = "${hud.coins}",
                        valueColor = CoinGold
                    )
                    HudMetricChip(
                        icon = null,
                        value = "PTS ${hud.score}",
                        valueColor = LilacInk
                    )
                    Surface(
                        color = ComicPanelViolet.copy(alpha = 0.92f),
                        shape = CircleShape,
                        border = BorderStroke(2.dp, NeonMagenta),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onPauseClick)
                            .testTag("pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.cd_pause_game),
                                tint = LilacInk,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // Boss health bar
            AnimatedVisibility(
                visible = hud.bossVisible,
                enter = fadeIn() + scaleIn(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + scaleOut()
            ) {
                Column(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .widthIn(max = 360.dp)
                        .fillMaxWidth(0.55f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "BOSS: ${hud.bossName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = LilacInk
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(InkBlack.copy(alpha = 0.85f))
                            .border(2.dp, BossArcanePurple, RoundedCornerShape(8.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hud.bossHpFraction)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(BossArcanePurple, NeonMagenta)
                                    )
                                )
                        )
                    }
                }
            }

            // Animated wave / boss announcement banner
            AnimatedVisibility(
                visible = hud.bannerText.isNotEmpty(),
                enter = fadeIn() + scaleIn(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut() + scaleOut()
            ) {
                Surface(
                    color = NeonMagenta,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(2.5.dp, InkBlack),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    Text(
                        text = hud.bannerText,
                        style = MaterialTheme.typography.headlineMedium,
                        color = LilacInk,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                }
            }

            // Multiplayer connection / partner status banner
            AnimatedVisibility(
                visible = hud.isMultiplayer && hud.mpStatusBanner.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = InkBlack.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, WarningAmber),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text(
                        text = hud.mpStatusBanner,
                        style = MaterialTheme.typography.labelMedium,
                        color = WarningAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Bottom-center 5-slot Weapon Dock
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            for (slot in 1..5) {
                val unlocked = hud.weaponUnlocked.getOrElse(slot - 1) { false }
                val label = hud.weaponLabels.getOrElse(slot - 1) { "" }
                val selected = hud.activeWeapon == slot
                WeaponDockCard(
                    slot = slot,
                    unlocked = unlocked,
                    selected = selected,
                    ammoLabel = label,
                    assets = assets,
                    onClick = { onSelectWeapon(slot) }
                )
            }
        }
    }
}

@Composable
private fun PartnerStatusPill(
    name: String,
    connected: Boolean,
    hpFraction: Float
) {
    Surface(
        color = ComicPanelViolet.copy(alpha = 0.86f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.5.dp,
            if (connected) ToxicSlimeGreen.copy(alpha = 0.8f) else WarningAmber
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "P2 $name",
                style = MaterialTheme.typography.labelSmall,
                color = if (connected) ToxicSlimeGreen else WarningAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 88.dp)
            )
            if (connected) {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(InkBlack.copy(alpha = 0.85f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(hpFraction.coerceIn(0f, 1f))
                            .background(if (hpFraction > 0.3f) ToxicSlimeGreen else DangerRed)
                    )
                }
            } else {
                Text(
                    text = "OFFLINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningAmber
                )
            }
        }
    }
}

@Composable
private fun HealthMeterPill(
    hpFraction: Float,
    hpCurrent: Int,
    hpMax: Int
) {
    val barColor = when {
        hpFraction > 0.5f -> ToxicSlimeGreen
        hpFraction > 0.25f -> WarningAmber
        else -> DangerRed
    }
    Column {
        Box(
            modifier = Modifier
                .width(152.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(InkBlack.copy(alpha = 0.8f))
                .border(2.dp, LilacInk.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(hpFraction)
                    .background(barColor)
            )
            Text(
                text = "HP $hpCurrent/$hpMax",
                style = MaterialTheme.typography.labelSmall,
                color = LilacInk,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun LivesBadge(lives: Int) {
    Surface(
        color = ComicPanelViolet.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, ComicBorderPurple)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { idx ->
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = if (idx == 0) stringResource(R.string.cd_heart_icon) else null,
                    tint = if (idx < lives) NeonMagenta else ComicBorderPurple.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun HudMetricChip(
    icon: (@Composable () -> Unit)?,
    value: String,
    valueColor: Color
) {
    Surface(
        color = ComicPanelViolet.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, ComicBorderPurple)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            icon?.invoke()
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = valueColor
            )
        }
    }
}

@Composable
private fun WeaponDockCard(
    slot: Int,
    unlocked: Boolean,
    selected: Boolean,
    ammoLabel: String,
    assets: AssetRepository,
    onClick: () -> Unit
) {
    val iconKey = GameData.weaponIconKeys[slot] ?: "GrBulletFireExtinguisher"
    val weaponName = GameData.weaponShortNames[slot] ?: "Weapon"
    val imageBitmap = remember(iconKey, assets.isLoaded) {
        assets.getSprite(iconKey)?.asImageBitmap()
    }

    val borderColor = when {
        selected -> NeonMagenta
        unlocked -> ComicBorderPurple
        else -> ComicBorderPurple.copy(alpha = 0.35f)
    }
    val containerColor = if (selected) {
        ComicPanelViolet.copy(alpha = 0.96f)
    } else {
        InkBlack.copy(alpha = 0.72f)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (selected) 2.5.dp else 1.5.dp, borderColor),
        modifier = Modifier
            .width(58.dp)
            .height(54.dp)
            .alpha(if (unlocked) 1f else 0.48f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = unlocked, onClick = onClick)
            .testTag("weapon_slot_$slot")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.height(30.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!unlocked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_weapon_icon, weaponName),
                        tint = LilacInk.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                } else if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.cd_weapon_icon, weaponName),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = ammoLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) CoinGold else LilacInk,
                maxLines = 1
            )
        }
    }
}
