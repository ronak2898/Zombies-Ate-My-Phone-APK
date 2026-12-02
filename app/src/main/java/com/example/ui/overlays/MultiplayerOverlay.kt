package com.example.ui.overlays

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SaveProfile
import com.example.multiplayer.ConnectionStatus
import com.example.multiplayer.MultiplayerProtocol
import com.example.multiplayer.MultiplayerRole
import com.example.multiplayer.RoomState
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
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay

@Composable
fun MultiplayerOverlay(
    profile: SaveProfile,
    roomState: RoomState,
    onCreateLocalRoom: (playerName: String, levelIndex: Int, isSurvival: Boolean) -> Unit,
    onCreateOnlineRoom: (relayUrl: String, playerName: String, levelIndex: Int, isSurvival: Boolean) -> Unit,
    onJoinRoom: (serverUrl: String, roomId: String, playerName: String) -> Unit,
    onUpdateStage: (levelIndex: Int, isSurvival: Boolean) -> Unit,
    onStartMatch: () -> Unit,
    onCloseRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join
    var useLocalHost by remember { mutableStateOf(true) }
    var playerName by remember(profile.playerName) { mutableStateOf(profile.playerName) }
    var relayUrl by remember(profile.relayServerUrl) { mutableStateOf(profile.relayServerUrl) }
    var joinRoomId by remember { mutableStateOf("") }
    var joinServerUrl by remember(profile.relayServerUrl) { mutableStateOf(profile.relayServerUrl) }
    var selectedLevel by remember { mutableIntStateOf(0) }
    var isSurvival by remember { mutableStateOf(false) }
    var copiedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1800L)
            copiedBanner = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ToxicSlimeGreen,
        unfocusedBorderColor = ComicBorderPurple,
        focusedTextColor = LilacInk,
        unfocusedTextColor = LilacInk,
        focusedLabelColor = ToxicSlimeGreen,
        unfocusedLabelColor = MutedLilac,
        cursorColor = ToxicSlimeGreen,
        focusedContainerColor = InkBlack.copy(alpha = 0.55f),
        unfocusedContainerColor = InkBlack.copy(alpha = 0.45f)
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF281245), DeepNightCanvas, InkBlack)
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ComicPanelViolet,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, ComicBorderPurple)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mp_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_to_menu_button),
                                tint = LilacInk
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.mp_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = CoinGold
                        )
                        Text(
                            text = "Private Room ID • Max 2 Players • Open WebSocket",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedLilac
                        )
                    }
                }

                if (!roomState.isInRoom) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeTabChip(
                            label = stringResource(R.string.mp_create_tab),
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.testTag("mp_create_tab")
                        )
                        ModeTabChip(
                            label = stringResource(R.string.mp_join_tab),
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("mp_join_tab")
                        )
                    }
                }
            }

            // Main 2-column landscape content
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // LEFT PANEL: Room Form OR Active Room Controls
                Surface(
                    color = ComicPanelViolet.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, ComicBorderPurple),
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!roomState.isInRoom) {
                            OutlinedTextField(
                                value = playerName,
                                onValueChange = { playerName = it.take(18) },
                                label = { Text(stringResource(R.string.mp_player_name_label)) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mp_player_name_input")
                            )

                            if (selectedTab == 0) {
                                // CREATE ROOM
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HostModeChip(
                                        label = stringResource(R.string.mp_local_host_mode),
                                        selected = useLocalHost,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Lan,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        onClick = { useLocalHost = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("mp_local_mode_btn")
                                    )
                                    HostModeChip(
                                        label = stringResource(R.string.mp_online_relay_mode),
                                        selected = !useLocalHost,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Public,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        onClick = { useLocalHost = false },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("mp_online_mode_btn")
                                    )
                                }

                                if (!useLocalHost) {
                                    OutlinedTextField(
                                        value = relayUrl,
                                        onValueChange = { relayUrl = it },
                                        label = { Text(stringResource(R.string.mp_server_url_label)) },
                                        placeholder = { Text("wss://your-relay.example.com") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mp_relay_url_input")
                                    )
                                }

                                StageSelectorRow(
                                    selectedLevel = selectedLevel,
                                    isSurvival = isSurvival,
                                    onSelectStage = { lvl, surv ->
                                        selectedLevel = lvl
                                        isSurvival = surv
                                    }
                                )

                                Button(
                                    onClick = {
                                        if (useLocalHost) {
                                            onCreateLocalRoom(playerName, selectedLevel, isSurvival)
                                        } else {
                                            onCreateOnlineRoom(relayUrl, playerName, selectedLevel, isSurvival)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ToxicSlimeGreen,
                                        contentColor = InkBlack
                                    ),
                                    border = BorderStroke(2.dp, InkBlack),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("mp_create_room_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.mp_create_room_btn),
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                }
                            } else {
                                // JOIN ROOM
                                OutlinedTextField(
                                    value = joinRoomId,
                                    onValueChange = { incoming ->
                                        val parsed = MultiplayerProtocol.parseInviteCode(incoming)
                                        if (parsed != null) {
                                            joinRoomId = parsed.first
                                            joinServerUrl = parsed.second
                                        } else {
                                            joinRoomId = incoming.uppercase().take(48)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.mp_room_id_label)) },
                                    placeholder = { Text("e.g. A7K9P2 or paste invite code") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mp_room_id_input")
                                )

                                OutlinedTextField(
                                    value = joinServerUrl,
                                    onValueChange = { incoming ->
                                        val parsed = MultiplayerProtocol.parseInviteCode(incoming)
                                        if (parsed != null) {
                                            joinRoomId = parsed.first
                                            joinServerUrl = parsed.second
                                        } else {
                                            joinServerUrl = incoming
                                        }
                                    },
                                    label = { Text(stringResource(R.string.mp_server_url_label)) },
                                    placeholder = { Text("ws://192.168.1.42:8765 or wss://...") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mp_server_url_input")
                                )

                                Button(
                                    onClick = { onJoinRoom(joinServerUrl, joinRoomId, playerName) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonMagenta,
                                        contentColor = LilacInk
                                    ),
                                    border = BorderStroke(2.dp, InkBlack),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("mp_join_room_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.mp_join_room_btn),
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                }
                            }
                        } else {
                            // ACTIVE ROOM PANEL
                            Surface(
                                color = ElevatedCardViolet,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(2.dp, CoinGold.copy(alpha = 0.8f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "PRIVATE ROOM ID",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedLilac
                                            )
                                            Text(
                                                text = roomState.roomId,
                                                style = MaterialTheme.typography.displayMedium,
                                                color = CoinGold,
                                                modifier = Modifier.testTag("mp_active_room_id")
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(roomState.inviteCode))
                                                copiedBanner = true
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ToxicSlimeGreen,
                                                contentColor = InkBlack
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("mp_copy_invite_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.cd_copy_invite),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(
                                                    if (copiedBanner) R.string.mp_invite_copied else R.string.mp_copy_invite_btn
                                                ),
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }

                                    Text(
                                        text = "WS: ${roomState.serverUrl}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LilacInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (roomState.role == MultiplayerRole.HOST) {
                                StageSelectorRow(
                                    selectedLevel = roomState.levelIndex,
                                    isSurvival = roomState.isSurvival,
                                    onSelectStage = onUpdateStage
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onStartMatch,
                                        enabled = roomState.canStartMatch,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ToxicSlimeGreen,
                                            contentColor = InkBlack,
                                            disabledContainerColor = ElevatedCardViolet,
                                            disabledContentColor = MutedLilac
                                        ),
                                        border = BorderStroke(2.dp, InkBlack),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(50.dp)
                                            .testTag("mp_start_match_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.mp_start_match_btn),
                                            style = MaterialTheme.typography.headlineMedium
                                        )
                                    }

                                    Button(
                                        onClick = onCloseRoom,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = DangerRed,
                                            contentColor = LilacInk
                                        ),
                                        border = BorderStroke(1.5.dp, InkBlack),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(50.dp)
                                            .testTag("mp_close_room_btn")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.mp_close_room_btn),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            } else {
                                Button(
                                    onClick = onLeaveRoom,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DangerRed,
                                        contentColor = LilacInk
                                    ),
                                    border = BorderStroke(1.5.dp, InkBlack),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("mp_leave_room_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.mp_leave_room_btn),
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // RIGHT PANEL: Live Room Roster & Connection Status
                Surface(
                    color = ComicPanelViolet.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, ComicBorderPurple),
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (roomState.isInRoom) "PLAYERS IN ROOM" else "HOW 2P WORKS",
                                style = MaterialTheme.typography.headlineMedium,
                                color = CoinGold
                            )
                            if (roomState.isInRoom) {
                                val count = if (roomState.guestConnected) "2 / 2" else "1 / 2"
                                Surface(
                                    color = if (roomState.guestConnected) ToxicSlimeGreen else WarningAmber,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = count,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkBlack,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (roomState.errorMessage.isNotEmpty()) {
                            Surface(
                                color = DangerRed.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, DangerRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = roomState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LilacInk,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (roomState.isInRoom) {
                            PlayerSlotCard(
                                slotLabel = "PLAYER 1 (HOST)",
                                playerName = roomState.hostName.ifBlank { "Host" },
                                connected = true
                            )
                            PlayerSlotCard(
                                slotLabel = "PLAYER 2 (GUEST)",
                                playerName = if (roomState.guestConnected) {
                                    roomState.guestName.ifBlank { "Player 2" }
                                } else {
                                    stringResource(R.string.mp_waiting_guest)
                                },
                                connected = roomState.guestConnected
                            )

                            val stageDesc = if (roomState.isSurvival) {
                                "SURVIVAL MODE"
                            } else {
                                "STORY STAGE ${roomState.levelIndex + 1}"
                            }
                            Surface(
                                color = ElevatedCardViolet,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ComicBorderPurple),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "SELECTED MODE: $stageDesc",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CoinGold
                                    )
                                    val statusText = when {
                                        roomState.status == ConnectionStatus.RECONNECTING ->
                                            stringResource(R.string.mp_reconnecting)
                                        roomState.statusMessage.isNotEmpty() -> roomState.statusMessage
                                        roomState.role == MultiplayerRole.CLIENT ->
                                            stringResource(R.string.mp_waiting_host)
                                        roomState.guestConnected ->
                                            stringResource(R.string.mp_partner_connected)
                                        else -> stringResource(R.string.mp_waiting_guest)
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedLilac
                                    )
                                }
                            }
                        } else {
                            GuideBullet(
                                title = "1. Wi-Fi / LAN Instant Host",
                                body = "Runs a built-in WebSocket server right on the host phone — no account or cloud setup needed."
                            )
                            GuideBullet(
                                title = "2. Online WebSocket Relay",
                                body = "Enter any open ws:// or wss:// WebSocket relay URL to play with a friend over the internet."
                            )
                            GuideBullet(
                                title = "3. Private 2-Player Room ID",
                                body = "Every room generates a unique Room ID. Only Player 2 with the matching Room ID can join."
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) NeonMagenta else ElevatedCardViolet,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, if (selected) InkBlack else ComicBorderPurple),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = LilacInk
            )
        }
    }
}

@Composable
private fun HostModeChip(
    label: String,
    selected: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ToxicSlimeGreen.copy(alpha = 0.22f) else ElevatedCardViolet,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.5.dp,
            if (selected) ToxicSlimeGreen else ComicBorderPurple
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            icon()
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) ToxicSlimeGreen else LilacInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StageSelectorRow(
    selectedLevel: Int,
    isSurvival: Boolean,
    onSelectStage: (Int, Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (i in 0..4) {
            val active = !isSurvival && selectedLevel == i
            Surface(
                color = if (active) NeonMagenta else ElevatedCardViolet,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, if (active) CoinGold else ComicBorderPurple),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectStage(i, false) }
                    .testTag("mp_stage_${i + 1}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "S${i + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = LilacInk
                    )
                }
            }
        }
        Surface(
            color = if (isSurvival) NeonMagenta else ElevatedCardViolet,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, if (isSurvival) CoinGold else ComicBorderPurple),
            modifier = Modifier
                .weight(1.5f)
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSelectStage(selectedLevel, true) }
                .testTag("mp_stage_survival")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "SURV",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSurvival) CoinGold else LilacInk
                )
            }
        }
    }
}

@Composable
private fun PlayerSlotCard(
    slotLabel: String,
    playerName: String,
    connected: Boolean
) {
    Surface(
        color = ElevatedCardViolet,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.5.dp,
            if (connected) ToxicSlimeGreen.copy(alpha = 0.8f) else ComicBorderPurple
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slotLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedLilac
                )
                Text(
                    text = playerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (connected) LilacInk else MutedLilac,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (connected) ToxicSlimeGreen else WarningAmber)
            )
        }
    }
}

@Composable
private fun GuideBullet(title: String, body: String) {
    Surface(
        color = ElevatedCardViolet,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ComicBorderPurple),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = ToxicSlimeGreen
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MutedLilac
            )
        }
    }
}
