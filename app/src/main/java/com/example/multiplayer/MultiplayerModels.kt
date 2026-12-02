package com.example.multiplayer

import com.example.game.NetAttackEvent
import com.example.game.NetBossSnapshot
import com.example.game.NetEnemySnapshot
import com.example.game.NetPlayerState
import com.example.game.NetWorldSnapshot
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.random.Random

enum class MultiplayerRole {
    NONE,
    HOST,
    CLIENT
}

enum class ConnectionStatus {
    DISCONNECTED,
    HOSTING_WAITING,
    CONNECTING,
    CONNECTED_LOBBY,
    IN_GAME,
    RECONNECTING,
    ERROR
}

data class RoomState(
    val role: MultiplayerRole = MultiplayerRole.NONE,
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val isLocalHost: Boolean = true,
    val roomId: String = "",
    val serverUrl: String = "",
    val inviteCode: String = "",
    val hostName: String = "",
    val guestName: String = "",
    val guestConnected: Boolean = false,
    val levelIndex: Int = 0,
    val isSurvival: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String = ""
) {
    val isInRoom: Boolean
        get() = role != MultiplayerRole.NONE &&
            status != ConnectionStatus.DISCONNECTED &&
            status != ConnectionStatus.ERROR

    val canStartMatch: Boolean
        get() = role == MultiplayerRole.HOST && guestConnected &&
            (status == ConnectionStatus.CONNECTED_LOBBY || status == ConnectionStatus.HOSTING_WAITING)
}

sealed interface NetMessage {
    data class CreateRoom(
        val roomId: String,
        val hostName: String,
        val levelIndex: Int,
        val isSurvival: Boolean
    ) : NetMessage

    data class JoinRoom(
        val roomId: String,
        val playerName: String
    ) : NetMessage

    data class RoomStateSync(
        val roomId: String,
        val hostName: String,
        val guestName: String,
        val guestConnected: Boolean,
        val levelIndex: Int,
        val isSurvival: Boolean
    ) : NetMessage

    data class StartGame(
        val levelIndex: Int,
        val isSurvival: Boolean,
        val hostName: String,
        val guestName: String
    ) : NetMessage

    data class PlayerStateMsg(val state: NetPlayerState) : NetMessage
    data class AttackEventMsg(val event: NetAttackEvent) : NetMessage
    data class WorldSyncMsg(val snapshot: NetWorldSnapshot) : NetMessage
    data class EnemyHitMsg(val enemyId: Int, val damage: Float) : NetMessage
    data class BossHitMsg(val damage: Float) : NetMessage
    data class LeaveRoom(val reason: String = "") : NetMessage
    data class CloseRoom(val reason: String = "") : NetMessage
    data class ErrorMsg(val message: String) : NetMessage
    data object PingMsg : NetMessage
    data object PongMsg : NetMessage
}

object MultiplayerProtocol {
    const val DEFAULT_LOCAL_PORT = 8765
    private const val ROOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateRoomId(length: Int = 6): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(ROOM_CHARS[Random.nextInt(ROOM_CHARS.length)])
        }
        return sb.toString()
    }

    fun sanitizeRoomId(raw: String): String =
        raw.trim().uppercase().filter { it.isLetterOrDigit() }.take(12)

    fun formatInviteCode(roomId: String, serverUrl: String): String =
        "${sanitizeRoomId(roomId)}@${serverUrl.trim()}"

    fun parseInviteCode(raw: String): Pair<String, String>? {
        val trimmed = raw.trim()
        val atIdx = trimmed.indexOf('@')
        if (atIdx <= 0 || atIdx >= trimmed.lastIndex) return null
        val roomPart = sanitizeRoomId(trimmed.substring(0, atIdx))
        val urlPart = normalizeServerUrl(trimmed.substring(atIdx + 1))
        if (roomPart.length < 4 || urlPart.isEmpty()) return null
        return roomPart to urlPart
    }

    fun normalizeServerUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
            trimmed.startsWith("wss://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.substring(8)
            else -> "ws://$trimmed"
        }
    }

    fun getLocalIpv4Address(): String {
        var fallback: String? = null
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (addr.isSiteLocalAddress) {
                            return host
                        }
                        if (fallback == null) fallback = host
                    }
                }
            }
        } catch (_: Exception) {
        }
        return fallback ?: "127.0.0.1"
    }

    fun encode(msg: NetMessage): String = when (msg) {
        is NetMessage.CreateRoom -> buildObj(
            "t" to str("create_room"),
            "roomId" to str(msg.roomId),
            "hostName" to str(msg.hostName),
            "levelIndex" to msg.levelIndex.toString(),
            "isSurvival" to msg.isSurvival.toString()
        )

        is NetMessage.JoinRoom -> buildObj(
            "t" to str("join_room"),
            "roomId" to str(msg.roomId),
            "playerName" to str(msg.playerName)
        )

        is NetMessage.RoomStateSync -> buildObj(
            "t" to str("room_state"),
            "roomId" to str(msg.roomId),
            "hostName" to str(msg.hostName),
            "guestName" to str(msg.guestName),
            "guestConnected" to msg.guestConnected.toString(),
            "levelIndex" to msg.levelIndex.toString(),
            "isSurvival" to msg.isSurvival.toString()
        )

        is NetMessage.StartGame -> buildObj(
            "t" to str("start_game"),
            "levelIndex" to msg.levelIndex.toString(),
            "isSurvival" to msg.isSurvival.toString(),
            "hostName" to str(msg.hostName),
            "guestName" to str(msg.guestName)
        )

        is NetMessage.PlayerStateMsg -> {
            val s = msg.state
            buildObj(
                "t" to str("player_state"),
                "name" to str(s.name),
                "x" to num(s.x),
                "y" to num(s.y),
                "angle" to num(s.angleDeg),
                "weapon" to s.weapon.toString(),
                "moving" to s.moving.toString(),
                "atk" to str(s.attackState),
                "hp" to num(s.hp),
                "maxHp" to num(s.maxHp),
                "dead" to s.dead.toString(),
                "invuln" to s.invuln.toString()
            )
        }

        is NetMessage.AttackEventMsg -> {
            val e = msg.event
            buildObj(
                "t" to str("attack_event"),
                "weapon" to e.weapon.toString(),
                "x" to num(e.x),
                "y" to num(e.y),
                "angle" to num(e.angleDeg),
                "lvl" to e.upgradeLevel.toString()
            )
        }

        is NetMessage.WorldSyncMsg -> {
            val w = msg.snapshot
            val enemiesJson = w.enemies.joinToString(prefix = "[", postfix = "]") { e ->
                buildObj(
                    "id" to e.id.toString(),
                    "c" to str(e.code.toString()),
                    "ch" to str(e.chName),
                    "x" to num(e.x),
                    "y" to num(e.y),
                    "hp" to num(e.hp),
                    "a" to num(e.angleDeg),
                    "sl" to e.slow.toString()
                )
            }
            val bossJson = w.boss?.let { b ->
                buildObj(
                    "k" to str(b.key),
                    "x" to num(b.x),
                    "y" to num(b.y),
                    "hp" to num(b.hp),
                    "mhp" to num(b.maxHp),
                    "a" to num(b.angleDeg),
                    "st" to str(b.state)
                )
            } ?: "null"

            buildObj(
                "t" to str("world_sync"),
                "wi" to w.waveIndex.toString(),
                "sr" to w.survivalRound.toString(),
                "sc" to w.score.toString(),
                "ph" to str(w.phase),
                "bn" to str(w.bannerText),
                "en" to enemiesJson,
                "bs" to bossJson
            )
        }

        is NetMessage.EnemyHitMsg -> buildObj(
            "t" to str("enemy_hit"),
            "id" to msg.enemyId.toString(),
            "dmg" to num(msg.damage)
        )

        is NetMessage.BossHitMsg -> buildObj(
            "t" to str("boss_hit"),
            "dmg" to num(msg.damage)
        )

        is NetMessage.LeaveRoom -> buildObj(
            "t" to str("leave_room"),
            "reason" to str(msg.reason)
        )

        is NetMessage.CloseRoom -> buildObj(
            "t" to str("close_room"),
            "reason" to str(msg.reason)
        )

        is NetMessage.ErrorMsg -> buildObj(
            "t" to str("error"),
            "message" to str(msg.message)
        )

        NetMessage.PingMsg -> buildObj("t" to str("ping"))
        NetMessage.PongMsg -> buildObj("t" to str("pong"))
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(json: String): NetMessage? {
        val root = try {
            MiniJsonParser(json).parseValue() as? Map<String, Any?>
        } catch (_: Exception) {
            null
        } ?: return null

        val type = root.strVal("t")
        return when (type) {
            "create_room" -> NetMessage.CreateRoom(
                roomId = sanitizeRoomId(root.strVal("roomId")),
                hostName = root.strVal("hostName", "Host"),
                levelIndex = root.intVal("levelIndex", 0),
                isSurvival = root.boolVal("isSurvival", false)
            )

            "join_room" -> NetMessage.JoinRoom(
                roomId = sanitizeRoomId(root.strVal("roomId")),
                playerName = root.strVal("playerName", "Player 2")
            )

            "room_state" -> NetMessage.RoomStateSync(
                roomId = sanitizeRoomId(root.strVal("roomId")),
                hostName = root.strVal("hostName", "Host"),
                guestName = root.strVal("guestName", ""),
                guestConnected = root.boolVal("guestConnected", false),
                levelIndex = root.intVal("levelIndex", 0),
                isSurvival = root.boolVal("isSurvival", false)
            )

            "start_game" -> NetMessage.StartGame(
                levelIndex = root.intVal("levelIndex", 0),
                isSurvival = root.boolVal("isSurvival", false),
                hostName = root.strVal("hostName", "Host"),
                guestName = root.strVal("guestName", "Player 2")
            )

            "player_state" -> NetMessage.PlayerStateMsg(
                NetPlayerState(
                    name = root.strVal("name", "Player 2"),
                    x = root.floatVal("x", 0f),
                    y = root.floatVal("y", 0f),
                    angleDeg = root.floatVal("angle", 180f),
                    weapon = root.intVal("weapon", 1),
                    moving = root.boolVal("moving", false),
                    attackState = root.strVal("atk", "NONE"),
                    hp = root.floatVal("hp", 1000f),
                    maxHp = root.floatVal("maxHp", 1000f),
                    dead = root.boolVal("dead", false),
                    invuln = root.boolVal("invuln", false)
                )
            )

            "attack_event" -> NetMessage.AttackEventMsg(
                NetAttackEvent(
                    weapon = root.intVal("weapon", 1),
                    x = root.floatVal("x", 0f),
                    y = root.floatVal("y", 0f),
                    angleDeg = root.floatVal("angle", 180f),
                    upgradeLevel = root.intVal("lvl", 1)
                )
            )

            "world_sync" -> {
                val rawEnemies = root["en"] as? List<Any?> ?: emptyList()
                val enemies = rawEnemies.mapNotNull { item ->
                    val m = item as? Map<String, Any?> ?: return@mapNotNull null
                    val codeStr = m.strVal("c", "g")
                    NetEnemySnapshot(
                        id = m.intVal("id", 0),
                        code = codeStr.firstOrNull() ?: 'g',
                        chName = m.strVal("ch", "GRUNT_GEEK"),
                        x = m.floatVal("x", 0f),
                        y = m.floatVal("y", 0f),
                        hp = m.floatVal("hp", 100f),
                        angleDeg = m.floatVal("a", 180f),
                        slow = m.boolVal("sl", false)
                    )
                }
                val rawBoss = root["bs"] as? Map<String, Any?>
                val boss = rawBoss?.let { m ->
                    NetBossSnapshot(
                        key = m.strVal("k", "cheer"),
                        x = m.floatVal("x", 0f),
                        y = m.floatVal("y", 0f),
                        hp = m.floatVal("hp", 1000f),
                        maxHp = m.floatVal("mhp", 1000f),
                        angleDeg = m.floatVal("a", 180f),
                        state = m.strVal("st", "walk")
                    )
                }
                NetMessage.WorldSyncMsg(
                    NetWorldSnapshot(
                        waveIndex = root.intVal("wi", 0),
                        survivalRound = root.intVal("sr", 0),
                        score = root.intVal("sc", 0),
                        phase = root.strVal("ph", "WAVE"),
                        bannerText = root.strVal("bn", ""),
                        enemies = enemies,
                        boss = boss
                    )
                )
            }

            "enemy_hit" -> NetMessage.EnemyHitMsg(
                enemyId = root.intVal("id", 0),
                damage = root.floatVal("dmg", 0f)
            )

            "boss_hit" -> NetMessage.BossHitMsg(
                damage = root.floatVal("dmg", 0f)
            )

            "leave_room" -> NetMessage.LeaveRoom(root.strVal("reason", ""))
            "close_room" -> NetMessage.CloseRoom(root.strVal("reason", ""))
            "error" -> NetMessage.ErrorMsg(root.strVal("message", "Unknown room error"))
            "ping" -> NetMessage.PingMsg
            "pong" -> NetMessage.PongMsg
            else -> null
        }
    }

    private fun buildObj(vararg pairs: Pair<String, String>): String =
        pairs.joinToString(prefix = "{", postfix = "}") { (k, v) ->
            "\"$k\":$v"
        }

    private fun num(v: Float): String {
        if (!v.isFinite()) return "0"
        val rounded = kotlin.math.round(v * 10f) / 10f
        return if (rounded == rounded.toInt().toFloat()) {
            rounded.toInt().toString()
        } else {
            rounded.toString()
        }
    }

    private fun str(raw: String): String {
        val sb = StringBuilder(raw.length + 2)
        sb.append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code >= 0x20) sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun Map<String, Any?>.strVal(key: String, default: String = ""): String =
        this[key] as? String ?: default

    private fun Map<String, Any?>.intVal(key: String, default: Int = 0): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<String, Any?>.floatVal(key: String, default: Float = 0f): Float =
        (this[key] as? Number)?.toFloat() ?: default

    private fun Map<String, Any?>.boolVal(key: String, default: Boolean = false): Boolean =
        this[key] as? Boolean ?: default
}

/**
 * Pure-Kotlin lightweight JSON parser so WebSocket packets decode identically on
 * Android devices and standalone JVM unit tests without org.json stub dependencies.
 */
private class MiniJsonParser(private val text: String) {
    private var idx = 0

    fun parseValue(): Any? {
        skipWs()
        if (idx >= text.length) return null
        return when (text[idx]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        idx++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (idx < text.length && text[idx] == '}') {
            idx++
            return map
        }
        while (idx < text.length) {
            skipWs()
            val key = parseString()
            skipWs()
            if (idx < text.length && text[idx] == ':') idx++
            val value = parseValue()
            map[key] = value
            skipWs()
            if (idx < text.length && text[idx] == ',') {
                idx++
            } else {
                if (idx < text.length && text[idx] == '}') idx++
                break
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        idx++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (idx < text.length && text[idx] == ']') {
            idx++
            return list
        }
        while (idx < text.length) {
            list.add(parseValue())
            skipWs()
            if (idx < text.length && text[idx] == ',') {
                idx++
            } else {
                if (idx < text.length && text[idx] == ']') idx++
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        if (idx >= text.length || text[idx] != '"') return ""
        idx++ // '"'
        val sb = StringBuilder()
        while (idx < text.length) {
            val ch = text[idx++]
            if (ch == '"') break
            if (ch == '\\' && idx < text.length) {
                when (val esc = text[idx++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'b' -> sb.append('\b')
                    'u' -> if (idx + 4 <= text.length) {
                        val hex = text.substring(idx, idx + 4)
                        idx += 4
                        hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                    }

                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseLiteral(literal: String, result: Any?): Any? {
        if (text.startsWith(literal, idx)) {
            idx += literal.length
            return result
        }
        throw IllegalArgumentException("Unexpected token at $idx")
    }

    private fun parseNumber(): Number {
        val start = idx
        while (idx < text.length && text[idx] in "-+0123456789.eE") {
            idx++
        }
        val slice = text.substring(start, idx)
        return if (slice.contains('.') || slice.contains('e') || slice.contains('E')) {
            slice.toDoubleOrNull() ?: 0.0
        } else {
            slice.toLongOrNull() ?: 0L
        }
    }

    private fun skipWs() {
        while (idx < text.length && text[idx].isWhitespace()) {
            idx++
        }
    }
}
