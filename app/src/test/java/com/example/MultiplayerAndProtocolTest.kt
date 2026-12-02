package com.example

import com.example.game.NetAttackEvent
import com.example.game.NetBossSnapshot
import com.example.game.NetEnemySnapshot
import com.example.game.NetPlayerState
import com.example.game.NetWorldSnapshot
import com.example.multiplayer.LocalWebSocketServer
import com.example.multiplayer.MultiplayerProtocol
import com.example.multiplayer.NetMessage
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MultiplayerAndProtocolTest {

    @Test
    fun roomIdAndInviteCodeParsingWorks() {
        val id = MultiplayerProtocol.generateRoomId()
        assertEquals(6, id.length)
        assertTrue(id.all { it.isLetterOrDigit() })

        val invite = MultiplayerProtocol.formatInviteCode(id, "ws://192.168.1.44:8765")
        val parsed = MultiplayerProtocol.parseInviteCode(invite)
        assertNotNull(parsed)
        assertEquals(id, parsed!!.first)
        assertEquals("ws://192.168.1.44:8765", parsed.second)

        assertEquals("ws://10.0.0.5:8765", MultiplayerProtocol.normalizeServerUrl("10.0.0.5:8765"))
        assertEquals("wss://relay.example.com", MultiplayerProtocol.normalizeServerUrl("https://relay.example.com"))
    }

    @Test
    fun protocolJsonRoundTripsGameStateAndWorldSync() {
        val playerMsg = NetMessage.PlayerStateMsg(
            NetPlayerState(
                name = "Host \"Ace\"",
                x = 412.5f,
                y = 289.2f,
                angleDeg = 135f,
                weapon = 3,
                moving = true,
                attackState = "THROW",
                hp = 850f,
                maxHp = 1000f,
                dead = false,
                invuln = true
            )
        )
        val decodedPlayer = MultiplayerProtocol.decode(MultiplayerProtocol.encode(playerMsg))
        assertTrue(decodedPlayer is NetMessage.PlayerStateMsg)
        val ps = (decodedPlayer as NetMessage.PlayerStateMsg).state
        assertEquals("Host \"Ace\"", ps.name)
        assertEquals(412.5f, ps.x, 0.15f)
        assertEquals(3, ps.weapon)
        assertEquals("THROW", ps.attackState)
        assertTrue(ps.invuln)

        val worldMsg = NetMessage.WorldSyncMsg(
            NetWorldSnapshot(
                waveIndex = 2,
                survivalRound = 0,
                score = 1240,
                phase = "BOSS",
                bannerText = "BOSS: CHEERLEADER!",
                enemies = listOf(
                    NetEnemySnapshot(7, 'g', "GRUNT_GEEK", 120f, 340f, 95f, 90f, true)
                ),
                boss = NetBossSnapshot("cheer", 500f, 400f, 1800f, 2200f, 180f, "spin")
            )
        )
        val decodedWorld = MultiplayerProtocol.decode(MultiplayerProtocol.encode(worldMsg))
        assertTrue(decodedWorld is NetMessage.WorldSyncMsg)
        val ws = (decodedWorld as NetMessage.WorldSyncMsg).snapshot
        assertEquals(2, ws.waveIndex)
        assertEquals(1240, ws.score)
        assertEquals(1, ws.enemies.size)
        assertEquals('g', ws.enemies[0].code)
        assertTrue(ws.enemies[0].slow)
        assertNotNull(ws.boss)
        assertEquals("cheer", ws.boss!!.key)
        assertEquals("spin", ws.boss!!.state)
    }

    @Test
    fun localWebSocketServerEnforcesPrivateRoomMaxTwoPlayersAndRelaysMessages() {
        val roomId = "K7M4P9"
        val guestJoinedLatch = CountDownLatch(1)
        val hostReceivedAttackLatch = CountDownLatch(1)
        val hostMessages = CopyOnWriteArrayList<NetMessage>()

        val server = LocalWebSocketServer(
            roomId = roomId,
            hostName = "AlphaHost",
            levelIndex = 1,
            isSurvival = false,
            listener = object : LocalWebSocketServer.Listener {
                override fun onGuestJoined(guestName: String) {
                    if (guestName == "BetaGuest") {
                        guestJoinedLatch.countDown()
                    }
                }

                override fun onGuestMessage(msg: NetMessage) {
                    hostMessages.add(msg)
                    if (msg is NetMessage.AttackEventMsg) {
                        hostReceivedAttackLatch.countDown()
                    }
                }

                override fun onGuestDisconnected(reason: String) = Unit
            }
        )

        val port = server.start(0)
        val url = "ws://127.0.0.1:$port"
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        try {
            // 1. Wrong Room ID must be rejected
            val badRoomErrLatch = CountDownLatch(1)
            val badErrors = CopyOnWriteArrayList<String>()
            val badWs = client.newWebSocket(
                Request.Builder().url(url).build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(MultiplayerProtocol.encode(NetMessage.JoinRoom("WRONG1", "Intruder")))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val decoded = MultiplayerProtocol.decode(text)
                        if (decoded is NetMessage.ErrorMsg) {
                            badErrors.add(decoded.message)
                            badRoomErrLatch.countDown()
                        }
                    }
                }
            )
            assertTrue("Expected wrong room ID error", badRoomErrLatch.await(5, TimeUnit.SECONDS))
            assertTrue(badErrors.any { it.contains("Invalid Room ID", ignoreCase = true) })
            badWs.cancel()

            // 2. Valid Player 2 joins & receives RoomStateSync + real-time attack/start sync
            val guestStateLatch = CountDownLatch(1)
            val guestStartLatch = CountDownLatch(1)
            val guestCloseLatch = CountDownLatch(1)
            var guestWsRef: WebSocket? = null

            guestWsRef = client.newWebSocket(
                Request.Builder().url(url).build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(MultiplayerProtocol.encode(NetMessage.JoinRoom(roomId, "BetaGuest")))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        when (val decoded = MultiplayerProtocol.decode(text)) {
                            is NetMessage.RoomStateSync -> {
                                if (decoded.roomId == roomId && decoded.hostName == "AlphaHost") {
                                    guestStateLatch.countDown()
                                }
                            }

                            is NetMessage.StartGame -> {
                                if (decoded.levelIndex == 1 && !decoded.isSurvival) {
                                    guestStartLatch.countDown()
                                }
                            }

                            is NetMessage.CloseRoom -> guestCloseLatch.countDown()
                            else -> Unit
                        }
                    }
                }
            )

            assertTrue("Host should receive guest join", guestJoinedLatch.await(5, TimeUnit.SECONDS))
            assertTrue("Guest should receive room state sync", guestStateLatch.await(5, TimeUnit.SECONDS))

            // 3. A 3rd player attempting to join must be rejected (max 2 players)
            val fullErrLatch = CountDownLatch(1)
            val fullErrors = CopyOnWriteArrayList<String>()
            val thirdWs = client.newWebSocket(
                Request.Builder().url(url).build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(MultiplayerProtocol.encode(NetMessage.JoinRoom(roomId, "ThirdPlayer")))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val decoded = MultiplayerProtocol.decode(text)
                        if (decoded is NetMessage.ErrorMsg) {
                            fullErrors.add(decoded.message)
                            fullErrLatch.countDown()
                        }
                    }
                }
            )
            assertTrue("Expected room full rejection for 3rd player", fullErrLatch.await(5, TimeUnit.SECONDS))
            assertTrue(fullErrors.any { it.contains("full", ignoreCase = true) })
            thirdWs.cancel()

            // 4. Bidirectional real-time gameplay relay
            assertTrue(server.sendToGuest(NetMessage.StartGame(1, false, "AlphaHost", "BetaGuest")))
            assertTrue("Guest should receive start_game", guestStartLatch.await(5, TimeUnit.SECONDS))

            guestWsRef.send(
                MultiplayerProtocol.encode(
                    NetMessage.AttackEventMsg(NetAttackEvent(3, 300f, 250f, 45f, 2))
                )
            )
            assertTrue("Host should receive guest attack_event", hostReceivedAttackLatch.await(5, TimeUnit.SECONDS))
            assertTrue(hostMessages.any { it is NetMessage.AttackEventMsg && it.event.weapon == 3 })

            // 5. Closing room notifies guest cleanly
            server.closeRoom("Host ended match")
            assertTrue("Guest should receive close_room", guestCloseLatch.await(5, TimeUnit.SECONDS))
            guestWsRef.cancel()
        } finally {
            server.closeRoom()
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }
}
