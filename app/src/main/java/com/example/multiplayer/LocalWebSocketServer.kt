package com.example.multiplayer

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight, pure-Kotlin RFC 6455 WebSocket server embedded directly in the Android app.
 * Allows any player to host a private 2-player WebSocket room over Wi-Fi / LAN with zero
 * external backend or Firebase dependency.
 */
class LocalWebSocketServer(
    val roomId: String,
    @Volatile var hostName: String,
    @Volatile var levelIndex: Int,
    @Volatile var isSurvival: Boolean,
    private val listener: Listener
) {
    interface Listener {
        fun onGuestJoined(guestName: String)
        fun onGuestMessage(msg: NetMessage)
        fun onGuestDisconnected(reason: String)
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    private val guestLock = Any()
    private var guestSocket: Socket? = null
    private var guestOutput: OutputStream? = null
    @Volatile
    var guestName: String = ""
        private set

    val boundPort: Int
        get() = serverSocket?.localPort ?: -1

    fun start(preferredPort: Int = MultiplayerProtocol.DEFAULT_LOCAL_PORT): Int {
        if (running.getAndSet(true)) return boundPort
        val ss = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(preferredPort))
            }
        } catch (_: Exception) {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
        serverSocket = ss
        val port = ss.localPort

        acceptThread = Thread({
            while (running.get() && !ss.isClosed) {
                val client = try {
                    ss.accept()
                } catch (_: Exception) {
                    break
                }
                Thread({
                    handleClientConnection(client)
                }, "ZampWsClient-${client.port}").apply {
                    isDaemon = true
                    start()
                }
            }
        }, "ZampWsAccept-$port").apply {
            isDaemon = true
            start()
        }
        return port
    }

    fun sendToGuest(msg: NetMessage): Boolean {
        val payload = MultiplayerProtocol.encode(msg)
        synchronized(guestLock) {
            val out = guestOutput ?: return false
            return try {
                writeFrame(out, OPCODE_TEXT, payload.toByteArray(StandardCharsets.UTF_8))
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun broadcastRoomState() {
        val connected = synchronized(guestLock) { guestSocket != null }
        sendToGuest(
            NetMessage.RoomStateSync(
                roomId = roomId,
                hostName = hostName,
                guestName = guestName,
                guestConnected = connected,
                levelIndex = levelIndex,
                isSurvival = isSurvival
            )
        )
    }

    fun closeRoom(reason: String = "Host closed the room") {
        if (!running.getAndSet(false)) return
        synchronized(guestLock) {
            val out = guestOutput
            if (out != null) {
                try {
                    val closeJson = MultiplayerProtocol.encode(NetMessage.CloseRoom(reason))
                    writeFrame(out, OPCODE_TEXT, closeJson.toByteArray(StandardCharsets.UTF_8))
                    writeFrame(out, OPCODE_CLOSE, ByteArray(0))
                } catch (_: Exception) {
                }
            }
            try {
                guestSocket?.close()
            } catch (_: Exception) {
            }
            guestSocket = null
            guestOutput = null
            guestName = ""
        }
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClientConnection(socket: Socket) {
        var acceptedAsGuest = false
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 10_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            if (!performHandshake(input, output)) {
                socket.close()
                return
            }

            // First WebSocket text message must be join_room matching our private roomId
            val firstFrame = readFrame(input)
            if (firstFrame == null || firstFrame.opcode != OPCODE_TEXT) {
                rejectAndClose(output, socket, "Expected room join request")
                return
            }

            val joinMsg = MultiplayerProtocol.decode(String(firstFrame.payload, StandardCharsets.UTF_8))
            if (joinMsg !is NetMessage.JoinRoom) {
                rejectAndClose(output, socket, "Expected private room join handshake")
                return
            }

            if (!joinMsg.roomId.equals(roomId, ignoreCase = true)) {
                rejectAndClose(output, socket, "Invalid Room ID")
                return
            }

            val cleanGuestName = joinMsg.playerName.trim().take(18).ifBlank { "Player 2" }

            val slotAcquired = synchronized(guestLock) {
                if (guestSocket != null) {
                    false
                } else {
                    guestSocket = socket
                    guestOutput = output
                    guestName = cleanGuestName
                    true
                }
            }

            if (!slotAcquired) {
                rejectAndClose(output, socket, "Room is full (max 2 players)")
                return
            }

            acceptedAsGuest = true
            socket.soTimeout = 0 // Connected — keep open until close or network drop

            // Confirm private room state to guest
            val confirmJson = MultiplayerProtocol.encode(
                NetMessage.RoomStateSync(
                    roomId = roomId,
                    hostName = hostName,
                    guestName = cleanGuestName,
                    guestConnected = true,
                    levelIndex = levelIndex,
                    isSurvival = isSurvival
                )
            )
            synchronized(guestLock) {
                writeFrame(output, OPCODE_TEXT, confirmJson.toByteArray(StandardCharsets.UTF_8))
            }

            listener.onGuestJoined(cleanGuestName)

            // Main message loop for the connected guest
            while (running.get() && !socket.isClosed) {
                val frame = readFrame(input) ?: break
                when (frame.opcode) {
                    OPCODE_TEXT -> {
                        val decoded = MultiplayerProtocol.decode(
                            String(frame.payload, StandardCharsets.UTF_8)
                        ) ?: continue
                        when (decoded) {
                            is NetMessage.PingMsg -> sendToGuest(NetMessage.PongMsg)
                            is NetMessage.LeaveRoom -> {
                                listener.onGuestMessage(decoded)
                                break
                            }

                            else -> listener.onGuestMessage(decoded)
                        }
                    }

                    OPCODE_PING -> {
                        synchronized(guestLock) {
                            try {
                                writeFrame(output, OPCODE_PONG, frame.payload)
                            } catch (_: Exception) {
                            }
                        }
                    }

                    OPCODE_CLOSE -> {
                        synchronized(guestLock) {
                            try {
                                writeFrame(output, OPCODE_CLOSE, ByteArray(0))
                            } catch (_: Exception) {
                            }
                        }
                        break
                    }
                }
            }
        } catch (_: Exception) {
            // Connection dropped or closed
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            if (acceptedAsGuest) {
                val hadGuest = synchronized(guestLock) {
                    if (guestSocket === socket) {
                        guestSocket = null
                        guestOutput = null
                        guestName = ""
                        true
                    } else {
                        false
                    }
                }
                if (hadGuest && running.get()) {
                    listener.onGuestDisconnected("Player 2 disconnected")
                }
            }
        }
    }

    private fun rejectAndClose(output: OutputStream, socket: Socket, reason: String) {
        try {
            val errJson = MultiplayerProtocol.encode(NetMessage.ErrorMsg(reason))
            writeFrame(output, OPCODE_TEXT, errJson.toByteArray(StandardCharsets.UTF_8))
            writeFrame(output, OPCODE_CLOSE, ByteArray(0))
        } catch (_: Exception) {
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun performHandshake(input: InputStream, output: OutputStream): Boolean {
        val headerBuf = ByteArrayOutputStream()
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (headerBuf.size() < 8192) {
            val b = input.read()
            if (b == -1) return false
            headerBuf.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }

        val request = String(headerBuf.toByteArray(), StandardCharsets.US_ASCII)
        val lines = request.split("\r\n")
        if (lines.isEmpty() || !lines[0].startsWith("GET ")) return false

        var wsKey: String? = null
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim()
                if (name.equals("Sec-WebSocket-Key", ignoreCase = true)) {
                    wsKey = line.substring(colon + 1).trim()
                    break
                }
            }
        }
        val key = wsKey ?: return false
        val accept = computeWebSocketAccept(key)
        val response = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(accept).append("\r\n")
            append("\r\n")
        }
        output.write(response.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        return true
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun readFrame(input: InputStream): WsFrame? {
        val b0 = input.read()
        if (b0 == -1) return null
        val b1 = input.read()
        if (b1 == -1) return null

        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var payloadLen = (b1 and 0x7F).toLong()

        if (payloadLen == 126L) {
            val hi = input.read()
            val lo = input.read()
            if (hi == -1 || lo == -1) return null
            payloadLen = ((hi shl 8) or lo).toLong()
        } else if (payloadLen == 127L) {
            payloadLen = 0L
            for (i in 0 until 8) {
                val next = input.read()
                if (next == -1) return null
                payloadLen = (payloadLen shl 8) or next.toLong()
            }
        }

        if (payloadLen < 0L || payloadLen > MAX_FRAME_BYTES) {
            return null
        }

        val maskKey = if (masked) readFully(input, 4) else null
        val payload = readFully(input, payloadLen.toInt())
        if (maskKey != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
            }
        }
        return WsFrame(opcode, payload)
    }

    private fun readFully(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read == -1) throw EOFException("Unexpected end of WebSocket stream")
            offset += read
        }
        return buf
    }

    private fun writeFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        val header = ByteArrayOutputStream(10)
        header.write(0x80 or (opcode and 0x0F)) // FIN = 1
        val len = payload.size
        when {
            len <= 125 -> header.write(len)
            len <= 65535 -> {
                header.write(126)
                header.write((len ushr 8) and 0xFF)
                header.write(len and 0xFF)
            }

            else -> {
                header.write(127)
                val len64 = len.toLong()
                for (shift in 56 downTo 0 step 8) {
                    header.write(((len64 ushr shift) and 0xFFL).toInt())
                }
            }
        }
        output.write(header.toByteArray())
        if (payload.isNotEmpty()) {
            output.write(payload)
        }
        output.flush()
    }

    companion object {
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val OPCODE_TEXT = 0x1
        private const val OPCODE_CLOSE = 0x8
        private const val OPCODE_PING = 0x9
        private const val OPCODE_PONG = 0xA
        private const val MAX_FRAME_BYTES = 512 * 1024L

        fun computeWebSocketAccept(key: String): String {
            val sha1 = MessageDigest.getInstance("SHA-1")
            val digest = sha1.digest((key + WS_GUID).toByteArray(StandardCharsets.US_ASCII))
            return encodeBase64(digest)
        }

        private const val B64_TABLE =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        private fun encodeBase64(bytes: ByteArray): String {
            val out = StringBuilder(((bytes.size + 2) / 3) * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
                val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
                val triple = (b0 shl 16) or (b1 shl 8) or b2
                out.append(B64_TABLE[(triple ushr 18) and 0x3F])
                out.append(B64_TABLE[(triple ushr 12) and 0x3F])
                out.append(if (i + 1 < bytes.size) B64_TABLE[(triple ushr 6) and 0x3F] else '=')
                out.append(if (i + 2 < bytes.size) B64_TABLE[triple and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }
    }
}
