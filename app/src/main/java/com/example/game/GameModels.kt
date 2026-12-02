package com.example.game

import com.example.data.SceneryDef

enum class GamePhase {
    WAVE,
    SHOP,
    BOSS,
    DONE
}

data class StickInput(
    val x: Float = 0f,
    val y: Float = 0f,
    val active: Boolean = false
)

class PlayerEntity(
    var x: Float,
    var y: Float,
    var hp: Float,
    var maxHp: Float,
    var weapon: Int = 1,
    var angleDeg: Float = 180f,
    var moving: Boolean = false,
    var animTime: Float = 0f,
    var dead: Boolean = false,
    var deathAnimTime: Float = 0f,
    var hurtSfxTimer: Float = 0f,
    var invulnTimer: Float = 0f,
    var ammoGuitar: Int = 75,
    var ammoVinyl: Int = 5,
    var ammoWaterBomb: Int = 0,
    var ammoTeddy: Int = 0
)

class RemotePlayerEntity(
    var name: String = "Player 2",
    var renderX: Float = 0f,
    var renderY: Float = 0f,
    var targetX: Float = 0f,
    var targetY: Float = 0f,
    var angleDeg: Float = 180f,
    var weapon: Int = 1,
    var moving: Boolean = false,
    var attackState: String = "NONE", // NONE, FIRE, GUITAR, THROW
    var animTime: Float = 0f,
    var attackAnimTime: Float = 0f,
    var hp: Float = 1000f,
    var maxHp: Float = 1000f,
    var dead: Boolean = false,
    var deathAnimTime: Float = 0f,
    var invuln: Boolean = false,
    var connected: Boolean = false,
    var initialized: Boolean = false
)

class EnemyEntity(
    val id: Int,
    val archetype: EnemyArchetype,
    val chName: String,
    var x: Float,
    var y: Float,
    var hp: Float,
    val maxHp: Float,
    var angleDeg: Float = 180f,
    var animTime: Float = 0f,
    var slowTimer: Float = 0f,
    var flashTimer: Float = 0f,
    var dead: Boolean = false,
    var targetX: Float = x,
    var targetY: Float = y
)

class BossEntity(
    val archetype: BossArchetype,
    var x: Float,
    var y: Float,
    var hp: Float,
    val maxHp: Float,
    var angleDeg: Float = 180f,
    var animTime: Float = 0f,
    var cooldown: Float = 3f,
    var state: String = "walk",
    var stateTimer: Float = 0f,
    var flashTimer: Float = 0f,
    var dead: Boolean = false,
    var spinDirDeg: Float = 0f,
    var ghostWaypointIndex: Int = 0,
    var targetX: Float = x,
    var targetY: Float = y
)

class PlayerBulletEntity(
    val spriteKey: String,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var remainingRange: Float = 0f,
    val damage: Float = 0f,
    var hitsLeft: Int = 1,
    val isLob: Boolean = false,
    val startX: Float = 0f,
    val startY: Float = 0f,
    val targetX: Float = 0f,
    val targetY: Float = 0f,
    var lobProgress: Float = 0f,
    var zHeight: Float = 0f,
    val isBomb: Boolean = false,
    var fuseTimer: Float = 0f,
    val blastRadius: Float = 0f,
    val hitEntityIds: MutableSet<Int> = HashSet(),
    var hitBoss: Boolean = false,
    var dead: Boolean = false,
    val fromRemote: Boolean = false
)

class EnemyBulletEntity(
    val spriteKey: String,
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val damage: Float,
    var life: Float,
    var dead: Boolean = false
)

class CoinEntity(
    var x: Float,
    var y: Float,
    val value: Int,
    var animTime: Float,
    var dead: Boolean = false
)

class CrateEntity(
    val weaponIndex: Int,
    val spriteKey: String,
    val x: Float,
    val y: Float,
    var dead: Boolean = false
)

class FxEntity(
    val chName: String,
    val seqName: String,
    val x: Float,
    val y: Float,
    var animTime: Float = 0f,
    var dead: Boolean = false
)

data class NetPlayerState(
    val name: String,
    val x: Float,
    val y: Float,
    val angleDeg: Float,
    val weapon: Int,
    val moving: Boolean,
    val attackState: String,
    val hp: Float,
    val maxHp: Float,
    val dead: Boolean,
    val invuln: Boolean
)

data class NetAttackEvent(
    val weapon: Int,
    val x: Float,
    val y: Float,
    val angleDeg: Float,
    val upgradeLevel: Int
)

data class NetEnemySnapshot(
    val id: Int,
    val code: Char,
    val chName: String,
    val x: Float,
    val y: Float,
    val hp: Float,
    val angleDeg: Float,
    val slow: Boolean
)

data class NetBossSnapshot(
    val key: String,
    val x: Float,
    val y: Float,
    val hp: Float,
    val maxHp: Float,
    val angleDeg: Float,
    val state: String
)

data class NetWorldSnapshot(
    val waveIndex: Int,
    val survivalRound: Int,
    val score: Int,
    val phase: String,
    val bannerText: String,
    val enemies: List<NetEnemySnapshot>,
    val boss: NetBossSnapshot?
)

data class HudSnapshot(
    val hpFraction: Float = 1f,
    val hpCurrent: Int = 1000,
    val hpMax: Int = 1000,
    val stageLabel: String = "",
    val coins: Int = 0,
    val score: Int = 0,
    val lives: Int = 3,
    val activeWeapon: Int = 1,
    val weaponLabels: List<String> = listOf("INF", "100%", "5", "LOCK", "LOCK"),
    val weaponUnlocked: List<Boolean> = listOf(true, true, true, false, false),
    val bossVisible: Boolean = false,
    val bossName: String = "",
    val bossHpFraction: Float = 1f,
    val bannerText: String = "",
    val shopCountdownSec: Int = 10,
    val damageVignetteAlpha: Float = 0f,
    val isMultiplayer: Boolean = false,
    val partnerConnected: Boolean = false,
    val partnerName: String = "",
    val partnerHpFraction: Float = 1f,
    val mpStatusBanner: String = ""
)

data class StageScenery(
    val def: SceneryDef,
    val spriteW: Int,
    val spriteH: Int
)
