package com.example.multiplayer

import com.example.game.NetAttackEvent
import com.example.game.NetPlayerState
import com.example.game.NetWorldSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

interface MultiplayerCallbacks {
    fun onMatchStarted(
        levelIndex: Int,
        isSurvival: Boolean,
        isHost: Boolean,
        partnerName: String
    )

    fun onRemotePlayerState(state: NetPlayerState)
    fun onRemoteAttack(event: NetAttackEvent)
    fun onWorldSync(snapshot: NetWorldSnapshot)
    fun onGuestEnemyHit(enemyId: Int, damage: Float)
    fun onGuestBossHit(damage: Float)
    fun onPartnerDisconnected(reason: String)
    fun onRoomClosedByPeer(reason: String)
    fun onConnectionBanner(message: String)
}

/**
 * Coordinates open WebSocket 2-player co-op multiplayer:
 * - Local Wi-Fi / LAN hosting via embedded [LocalWebSocketServer] (zero external backend)
 * - Online WebSocket relay hosting or joining via OkHttp [WebSocket] (`ws://` or `wss://`)
 * - Automatic private Room ID generation, 2-player limit, reconnection, and graceful cleanup.
 */
class MultiplayerManager(
    private val scope: CoroutineScope,
    private val callbacks: MultiplayerCallbacks
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val _roomState = MutableStateFlow(RoomState())
    val roomState: StateFlow<RoomState> = _roomState.asStateFlow()

    private var localServer: LocalWebSocketServer? = null
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null

    @Volatile
    private var manualDisconnect = false
    private var reconnectAttempts = 0

    // Remembered join/host params for automatic reconnection on transient drops
    private var lastRole: MultiplayerRole = MultiplayerRole.NONE
    private var lastServerUrl: String = ""
    private var lastRoomId: String = ""
    private var lastPlayerName: String = "Survivor"
    private var lastLevelIndex: Int = 0
    private var lastIsSurvival: Boolean = false

    fun createLocalRoom(hostName: String, levelIndex: Int, isSurvival: Boolean) {
        teardownConnection(sendSignal = false)
        manualDisconnect = false
        reconnectAttempts = 0

        val cleanName = hostName.trim().take(18).ifBlank { "Host" }
        val roomId = MultiplayerProtocol.generateRoomId()
        lastRole = MultiplayerRole.HOST
        lastRoomId = roomId
        lastPlayerName = cleanName
        lastLevelIndex = levelIndex.coerceIn(0, 4)
        lastIsSurvival = isSurvival

        scope.launch(Dispatchers.IO) {
            try {
                val server = LocalWebSocketServer(
                    roomId = roomId,
                    hostName = cleanName,
                    levelIndex = lastLevelIndex,
                    isSurvival = lastIsSurvival,
                    listener = object : LocalWebSocketServer.Listener {
                        override fun onGuestJoined(guestName: String) {
                            _roomState.update { current ->
                                current.copy(
                                    guestName = guestName,
                                    guestConnected = true,
                                    status = if (current.status == ConnectionStatus.IN_GAME) {
                                        ConnectionStatus.IN_GAME
                                    } else {
                                        ConnectionStatus.CONNECTED_LOBBY
                                    },
                                    statusMessage = "$guestName joined!",
                                    errorMessage = ""
                                )
                            }
                            if (_roomState.value.status == ConnectionStatus.IN_GAME) {
                                callbacks.onConnectionBanner("$guestName reconnected!")
                            }
                        }

                        override fun onGuestMessage(msg: NetMessage) {
                            handleIncomingMessage(msg, fromHostSide = true)
                        }

                        override fun onGuestDisconnected(reason: String) {
                            val wasInGame = _roomState.value.status == ConnectionStatus.IN_GAME
                            _roomState.update { current ->
                                current.copy(
                                    guestConnected = false,
                                    guestName = "",
                                    status = if (wasInGame) ConnectionStatus.IN_GAME else ConnectionStatus.HOSTING_WAITING,
                                    statusMessage = reason
                                )
                            }
                            if (wasInGame) {
                                callbacks.onPartnerDisconnected(reason)
                            }
                        }
                    }
                )
                val boundPort = server.start(MultiplayerProtocol.DEFAULT_LOCAL_PORT)
                localServer = server
                val ip = MultiplayerProtocol.getLocalIpv4Address()
                val wsUrl = "ws://$ip:$boundPort"
                lastServerUrl = wsUrl

                _roomState.value = RoomState(
                    role = MultiplayerRole.HOST,
                    status = ConnectionStatus.HOSTING_WAITING,
                    isLocalHost = true,
                    roomId = roomId,
                    serverUrl = wsUrl,
                    inviteCode = MultiplayerProtocol.formatInviteCode(roomId, wsUrl),
                    hostName = cleanName,
                    guestName = "",
                    guestConnected = false,
                    levelIndex = lastLevelIndex,
                    isSurvival = lastIsSurvival,
                    statusMessage = "Room open! Share Room ID + URL with Player 2."
                )
            } catch (e: Exception) {
                _roomState.value = RoomState(
                    role = MultiplayerRole.NONE,
                    status = ConnectionStatus.ERROR,
                    errorMessage = "Could not start local WebSocket server: ${e.message ?: "network error"}"
                )
            }
        }
    }

    fun createOnlineRoom(
        relayUrl: String,
        hostName: String,
        levelIndex: Int,
        isSurvival: Boolean
    ) {
        val normalizedUrl = MultiplayerProtocol.normalizeServerUrl(relayUrl)
        if (normalizedUrl.isEmpty()) {
            _roomState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    errorMessage = "Enter a WebSocket relay URL (ws:// or wss://)"
                )
            }
            return
        }
        teardownConnection(sendSignal = false)
        manualDisconnect = false
        reconnectAttempts = 0

        val cleanName = hostName.trim().take(18).ifBlank { "Host" }
        val roomId = MultiplayerProtocol.generateRoomId()
        lastRole = MultiplayerRole.HOST
        lastServerUrl = normalizedUrl
        lastRoomId = roomId
        lastPlayerName = cleanName
        lastLevelIndex = levelIndex.coerceIn(0, 4)
        lastIsSurvival = isSurvival

        _roomState.value = RoomState(
            role = MultiplayerRole.HOST,
            status = ConnectionStatus.CONNECTING,
            isLocalHost = false,
            roomId = roomId,
            serverUrl = normalizedUrl,
            inviteCode = MultiplayerProtocol.formatInviteCode(roomId, normalizedUrl),
            hostName = cleanName,
            levelIndex = lastLevelIndex,
            isSurvival = lastIsSurvival,
            statusMessage = "Connecting to WebSocket server…"
        )
        openClientWebSocket(normalizedUrl)
    }

    fun joinRoom(serverUrl: String, roomIdInput: String, playerName: String) {
        val parsedInvite = MultiplayerProtocol.parseInviteCode(roomIdInput)
            ?: MultiplayerProtocol.parseInviteCode(serverUrl)

        val roomId = parsedInvite?.first ?: MultiplayerProtocol.sanitizeRoomId(roomIdInput)
        val normalizedUrl = parsedInvite?.second ?: MultiplayerProtocol.normalizeServerUrl(serverUrl)

        if (roomId.length < 4) {
            _roomState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    errorMessage = "Enter a valid Room ID (e.g. A7K9P2)"
                )
            }
            return
        }
        if (normalizedUrl.isEmpty()) {
            _roomState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    errorMessage = "Enter the Host's WebSocket URL (ws://... or wss://...)"
                )
            }
            return
        }

        teardownConnection(sendSignal = false)
        manualDisconnect = false
        reconnectAttempts = 0

        val cleanName = playerName.trim().take(18).ifBlank { "Player 2" }
        lastRole = MultiplayerRole.CLIENT
        lastServerUrl = normalizedUrl
        lastRoomId = roomId
        lastPlayerName = cleanName

        _roomState.value = RoomState(
            role = MultiplayerRole.CLIENT,
            status = ConnectionStatus.CONNECTING,
            isLocalHost = false,
            roomId = roomId,
            serverUrl = normalizedUrl,
            inviteCode = MultiplayerProtocol.formatInviteCode(roomId, normalizedUrl),
            guestName = cleanName,
            statusMessage = "Joining private room $roomId…"
        )
        openClientWebSocket(normalizedUrl)
    }

    fun updateLobbyStage(levelIndex: Int, isSurvival: Boolean) {
        val current = _roomState.value
        if (current.role != MultiplayerRole.HOST) return
        val clamped = levelIndex.coerceIn(0, 4)
        lastLevelIndex = clamped
        lastIsSurvival = isSurvival
        localServer?.levelIndex = clamped
        localServer?.isSurvival = isSurvival
        _roomState.update { it.copy(levelIndex = clamped, isSurvival = isSurvival) }
        sendMessage(
            NetMessage.RoomStateSync(
                roomId = current.roomId,
                hostName = current.hostName,
                guestName = current.guestName,
                guestConnected = current.guestConnected,
                levelIndex = clamped,
                isSurvival = isSurvival
            )
        )
    }

    fun startMatch() {
        val current = _roomState.value
        if (!current.canStartMatch) return
        _roomState.update { it.copy(status = ConnectionStatus.IN_GAME, statusMessage = "Match live!") }
        val startMsg = NetMessage.StartGame(
            levelIndex = current.levelIndex,
            isSurvival = current.isSurvival,
            hostName = current.hostName.ifBlank { "Host" },
            guestName = current.guestName.ifBlank { "Player 2" }
        )
        sendMessage(startMsg)
        callbacks.onMatchStarted(
            levelIndex = current.levelIndex,
            isSurvival = current.isSurvival,
            isHost = true,
            partnerName = current.guestName.ifBlank { "Player 2" }
        )
    }

    fun leaveRoom() {
        val current = _roomState.value
        if (current.role == MultiplayerRole.HOST) {
            closeRoom()
            return
        }
        manualDisconnect = true
        teardownConnection(sendSignal = true)
        _roomState.value = RoomState()
    }

    fun closeRoom() {
        manualDisconnect = true
        teardownConnection(sendSignal = true)
        _roomState.value = RoomState()
    }

    fun clearError() {
        if (_roomState.value.status == ConnectionStatus.ERROR) {
            _roomState.value = RoomState()
        } else {
            _roomState.update { it.copy(errorMessage = "") }
        }
    }

    fun sendPlayerState(state: NetPlayerState) {
        if (_roomState.value.status != ConnectionStatus.IN_GAME) return
        sendMessage(NetMessage.PlayerStateMsg(state))
    }

    fun sendAttackEvent(event: NetAttackEvent) {
        if (_roomState.value.status != ConnectionStatus.IN_GAME) return
        sendMessage(NetMessage.AttackEventMsg(event))
    }

    fun sendWorldSync(snapshot: NetWorldSnapshot) {
        val st = _roomState.value
        if (st.status != ConnectionStatus.IN_GAME || st.role != MultiplayerRole.HOST) return
        sendMessage(NetMessage.WorldSyncMsg(snapshot))
    }

    fun sendEnemyHit(enemyId: Int, damage: Float) {
        val st = _roomState.value
        if (st.status != ConnectionStatus.IN_GAME || st.role != MultiplayerRole.CLIENT) return
        sendMessage(NetMessage.EnemyHitMsg(enemyId, damage))
    }

    fun sendBossHit(damage: Float) {
        val st = _roomState.value
        if (st.status != ConnectionStatus.IN_GAME || st.role != MultiplayerRole.CLIENT) return
        sendMessage(NetMessage.BossHitMsg(damage))
    }

    private fun sendMessage(msg: NetMessage) {
        val server = localServer
        if (server != null) {
            server.sendToGuest(msg)
            return
        }
        val ws = webSocket ?: return
        ws.send(MultiplayerProtocol.encode(msg))
    }

    private fun openClientWebSocket(url: String) {
        val request = try {
            Request.Builder().url(url).build()
        } catch (e: Exception) {
            _roomState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    errorMessage = "Invalid WebSocket URL: ${e.message ?: url}"
                )
            }
            return
        }

        val listener = object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                reconnectAttempts = 0
                if (lastRole == MultiplayerRole.HOST) {
                    ws.send(
                        MultiplayerProtocol.encode(
                            NetMessage.CreateRoom(
                                roomId = lastRoomId,
                                hostName = lastPlayerName,
                                levelIndex = lastLevelIndex,
                                isSurvival = lastIsSurvival
                            )
                        )
                    )
                    _roomState.update { current ->
                        current.copy(
                            status = if (current.status == ConnectionStatus.IN_GAME) {
                                ConnectionStatus.IN_GAME
                            } else {
                                ConnectionStatus.HOSTING_WAITING
                            },
                            statusMessage = "Room open! Share Room ID + URL with Player 2.",
                            errorMessage = ""
                        )
                    }
                } else {
                    ws.send(
                        MultiplayerProtocol.encode(
                            NetMessage.JoinRoom(
                                roomId = lastRoomId,
                                playerName = lastPlayerName
                            )
                        )
                    )
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                val msg = MultiplayerProtocol.decode(text) ?: return
                handleIncomingMessage(msg, fromHostSide = lastRole == MultiplayerRole.HOST)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (webSocket === ws) {
                    webSocket = null
                    handleUnexpectedSocketDrop(reason.ifBlank { "Connection closed" })
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (webSocket === ws) {
                    webSocket = null
                    handleUnexpectedSocketDrop(t.message ?: "Network connection lost")
                }
            }
        }

        webSocket = httpClient.newWebSocket(request, listener)
    }

    private fun handleIncomingMessage(msg: NetMessage, fromHostSide: Boolean) {
        when (msg) {
            is NetMessage.JoinRoom -> {
                // Relay server forwarded JoinRoom to online host
                if (fromHostSide) {
                    val guest = msg.playerName.trim().take(18).ifBlank { "Player 2" }
                    val st = _roomState.value
                    if (st.guestConnected && st.guestName.isNotEmpty() && st.guestName != guest) {
                        sendMessage(NetMessage.ErrorMsg("Room is full (max 2 players)"))
                        return
                    }
                    if (!msg.roomId.equals(st.roomId, ignoreCase = true)) {
                        sendMessage(NetMessage.ErrorMsg("Invalid Room ID"))
                        return
                    }
                    _roomState.update { current ->
                        current.copy(
                            guestName = guest,
                            guestConnected = true,
                            status = if (current.status == ConnectionStatus.IN_GAME) {
                                ConnectionStatus.IN_GAME
                            } else {
                                ConnectionStatus.CONNECTED_LOBBY
                            },
                            statusMessage = "$guest joined!",
                            errorMessage = ""
                        )
                    }
                    sendMessage(
                        NetMessage.RoomStateSync(
                            roomId = st.roomId,
                            hostName = st.hostName,
                            guestName = guest,
                            guestConnected = true,
                            levelIndex = st.levelIndex,
                            isSurvival = st.isSurvival
                        )
                    )
                }
            }

            is NetMessage.RoomStateSync -> {
                val wasInGame = _roomState.value.status == ConnectionStatus.IN_GAME
                _roomState.update { current ->
                    current.copy(
                        roomId = msg.roomId.ifBlank { current.roomId },
                        hostName = msg.hostName.ifBlank { current.hostName },
                        guestName = msg.guestName.ifBlank { current.guestName },
                        guestConnected = msg.guestConnected,
                        levelIndex = msg.levelIndex.coerceIn(0, 4),
                        isSurvival = msg.isSurvival,
                        status = if (wasInGame) ConnectionStatus.IN_GAME else ConnectionStatus.CONNECTED_LOBBY,
                        statusMessage = if (current.role == MultiplayerRole.CLIENT) {
                            "Connected to ${msg.hostName}'s room! Waiting for Host to start…"
                        } else if (msg.guestConnected) {
                            "${msg.guestName} ready!"
                        } else {
                            "Waiting for Player 2…"
                        },
                        errorMessage = ""
                    )
                }
                if (wasInGame) {
                    callbacks.onConnectionBanner("")
                }
            }

            is NetMessage.StartGame -> {
                _roomState.update { current ->
                    current.copy(
                        hostName = msg.hostName.ifBlank { current.hostName },
                        guestName = msg.guestName.ifBlank { current.guestName },
                        guestConnected = true,
                        levelIndex = msg.levelIndex.coerceIn(0, 4),
                        isSurvival = msg.isSurvival,
                        status = ConnectionStatus.IN_GAME,
                        statusMessage = "Match live!",
                        errorMessage = ""
                    )
                }
                if (_roomState.value.role == MultiplayerRole.CLIENT) {
                    callbacks.onMatchStarted(
                        levelIndex = msg.levelIndex.coerceIn(0, 4),
                        isSurvival = msg.isSurvival,
                        isHost = false,
                        partnerName = msg.hostName.ifBlank { "Host" }
                    )
                }
            }

            is NetMessage.PlayerStateMsg -> callbacks.onRemotePlayerState(msg.state)
            is NetMessage.AttackEventMsg -> callbacks.onRemoteAttack(msg.event)
            is NetMessage.WorldSyncMsg -> callbacks.onWorldSync(msg.snapshot)
            is NetMessage.EnemyHitMsg -> callbacks.onGuestEnemyHit(msg.enemyId, msg.damage)
            is NetMessage.BossHitMsg -> callbacks.onGuestBossHit(msg.damage)

            is NetMessage.LeaveRoom -> {
                val reason = msg.reason.ifBlank { "Partner left the room" }
                val wasInGame = _roomState.value.status == ConnectionStatus.IN_GAME
                if (fromHostSide) {
                    _roomState.update {
                        it.copy(
                            guestConnected = false,
                            guestName = "",
                            status = if (wasInGame) ConnectionStatus.IN_GAME else ConnectionStatus.HOSTING_WAITING,
                            statusMessage = reason
                        )
                    }
                    if (wasInGame) callbacks.onPartnerDisconnected(reason)
                } else {
                    manualDisconnect = true
                    teardownConnection(sendSignal = false)
                    _roomState.value = RoomState(
                        status = ConnectionStatus.ERROR,
                        errorMessage = reason
                    )
                    if (wasInGame) callbacks.onRoomClosedByPeer(reason)
                }
            }

            is NetMessage.CloseRoom -> {
                val reason = msg.reason.ifBlank { "Host closed the room" }
                val wasInGame = _roomState.value.status == ConnectionStatus.IN_GAME
                manualDisconnect = true
                teardownConnection(sendSignal = false)
                _roomState.value = RoomState(
                    status = ConnectionStatus.ERROR,
                    errorMessage = reason
                )
                if (wasInGame) {
                    callbacks.onRoomClosedByPeer(reason)
                }
            }

            is NetMessage.ErrorMsg -> {
                manualDisconnect = true
                teardownConnection(sendSignal = false)
                _roomState.value = RoomState(
                    status = ConnectionStatus.ERROR,
                    errorMessage = msg.message
                )
            }

            NetMessage.PingMsg -> sendMessage(NetMessage.PongMsg)
            NetMessage.PongMsg -> Unit
            is NetMessage.CreateRoom -> Unit
        }
    }

    private fun handleUnexpectedSocketDrop(reason: String) {
        if (manualDisconnect) return
        val current = _roomState.value
        if (current.status == ConnectionStatus.ERROR || current.status == ConnectionStatus.DISCONNECTED) {
            return
        }

        // Only auto-reconnect if we were already connected or in-game
        val canRetry = (current.status == ConnectionStatus.CONNECTED_LOBBY ||
            current.status == ConnectionStatus.IN_GAME ||
            current.status == ConnectionStatus.RECONNECTING) &&
            reconnectAttempts < MAX_RECONNECT_ATTEMPTS &&
            lastServerUrl.isNotEmpty()

        if (!canRetry) {
            _roomState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    guestConnected = false,
                    errorMessage = "Connection failed: $reason"
                )
            }
            if (current.status == ConnectionStatus.IN_GAME || current.status == ConnectionStatus.RECONNECTING) {
                callbacks.onPartnerDisconnected("Connection lost")
            }
            return
        }

        reconnectAttempts++
        val attempt = reconnectAttempts
        val delayMs = (1200L * attempt).coerceAtMost(4000L)
        _roomState.update {
            it.copy(
                status = ConnectionStatus.RECONNECTING,
                statusMessage = "Reconnecting ($attempt/$MAX_RECONNECT_ATTEMPTS)…"
            )
        }
        callbacks.onConnectionBanner("Reconnecting ($attempt/$MAX_RECONNECT_ATTEMPTS)…")

        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (!manualDisconnect) {
                openClientWebSocket(lastServerUrl)
            }
        }
    }

    private fun teardownConnection(sendSignal: Boolean) {
        reconnectJob?.cancel()
        reconnectJob = null

        val server = localServer
        localServer = null
        if (server != null) {
            server.closeRoom("Host closed the room")
        }

        val ws = webSocket
        webSocket = null
        if (ws != null) {
            if (sendSignal) {
                val signal = if (_roomState.value.role == MultiplayerRole.HOST) {
                    NetMessage.CloseRoom("Host closed the room")
                } else {
                    NetMessage.LeaveRoom("Player 2 left the room")
                }
                try {
                    ws.send(MultiplayerProtocol.encode(signal))
                } catch (_: Exception) {
                }
            }
            try {
                ws.close(1000, "Room closed")
            } catch (_: Exception) {
            }
        }
    }

    fun shutdown() {
        manualDisconnect = true
        teardownConnection(sendSignal = false)
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 4
    }
}
