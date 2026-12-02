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
    var dead: Boolean = false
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
    var ghostWaypointIndex: Int = 0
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
    var dead: Boolean = false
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
    val damageVignetteAlpha: Float = 0f
)

data class StageScenery(
    val def: SceneryDef,
    val spriteW: Int,
    val spriteH: Int
)
