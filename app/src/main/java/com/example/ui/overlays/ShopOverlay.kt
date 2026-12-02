package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssetRepository
import com.example.data.SaveProfile
import com.example.game.GameData
import com.example.game.ShopItemDef
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ComicBorderPurple
import com.example.ui.theme.ComicPanelViolet
import com.example.ui.theme.ElevatedCardViolet
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LilacInk
import com.example.ui.theme.MutedLilac
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ToxicSlimeGreen

@Composable
fun ShopOverlay(
    profile: SaveProfile,
    inGame: Boolean,
    countdownSec: Int,
    assets: AssetRepository,
    onBuyUpgrade: (String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onContinue()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkBlack.copy(alpha = 0.78f))
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ComicPanelViolet.copy(alpha = 0.97f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(2.5.dp, NeonMagenta),
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.shop_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = LilacInk
                        )
                        Surface(
                            color = InkBlack.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.5.dp, CoinGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = stringResource(R.string.cd_coin_icon),
                                    tint = CoinGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.coins_count_format, profile.coins),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CoinGold
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onContinue,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (inGame) ToxicSlimeGreen else NeonMagenta,
                            contentColor = if (inGame) InkBlack else LilacInk
                        ),
                        border = BorderStroke(2.dp, InkBlack),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("shop_continue_button")
                    ) {
                        Text(
                            text = if (inGame) {
                                stringResource(R.string.shop_start_next_wave, countdownSec)
                            } else {
                                stringResource(R.string.shop_back)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2-Column Landscape Grid of 6 Upgrades
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(GameData.shopItems, key = { it.key }) { item ->
                        val tier = profile.upgradeLevel(item.key)
                        val isMax = tier >= 3
                        val cost = if (isMax) 0 else item.costs[tier]
                        val canAfford = !isMax && profile.coins >= cost
                        ShopItemCard(
                            item = item,
                            tier = tier,
                            cost = cost,
                            isMax = isMax,
                            canAfford = canAfford,
                            assets = assets,
                            onBuy = { onBuyUpgrade(item.key) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopItemCard(
    item: ShopItemDef,
    tier: Int,
    cost: Int,
    isMax: Boolean,
    canAfford: Boolean,
    assets: AssetRepository,
    onBuy: () -> Unit
) {
    val iconBmp = remember(item.iconKey, assets.isLoaded) {
        if (item.key == "hp") null else assets.getSprite(item.iconKey)?.asImageBitmap()
    }
    val nextDesc = when {
        isMax -> stringResource(R.string.shop_fully_upgraded)
        tier == 0 -> "Unlock: ${item.descriptions[0]}"
        else -> "Next: ${item.descriptions[tier]}"
    }

    Surface(
        color = ElevatedCardViolet,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.5.dp,
            if (isMax) ToxicSlimeGreen.copy(alpha = 0.7f) else ComicBorderPurple
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Icon + info
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = InkBlack.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (item.key == "hp") {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = item.title,
                                tint = NeonMagenta,
                                modifier = Modifier.size(26.dp)
                            )
                        } else if (iconBmp != null) {
                            Image(
                                bitmap = iconBmp,
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = LilacInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        repeat(3) { idx ->
                            Icon(
                                imageVector = if (idx < tier) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = null,
                                tint = if (idx < tier) CoinGold else MutedLilac.copy(alpha = 0.5f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = nextDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedLilac,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onBuy,
                enabled = canAfford,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMax) ToxicSlimeGreen.copy(alpha = 0.35f) else NeonMagenta,
                    contentColor = LilacInk,
                    disabledContainerColor = if (isMax) ToxicSlimeGreen.copy(alpha = 0.25f) else ComicBorderPurple.copy(alpha = 0.45f),
                    disabledContentColor = if (isMax) ToxicSlimeGreen else MutedLilac
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = 84.dp)
                    .testTag("shop_buy_${item.key}")
            ) {
                Text(
                    text = if (isMax) stringResource(R.string.shop_max) else "$cost",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}
