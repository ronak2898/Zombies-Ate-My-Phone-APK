package com.example.game

import com.example.audio.AudioHapticsManager
import com.example.audio.HapticStrength
import com.example.data.AssetRepository
import com.example.data.SaveProfile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

interface EngineCallbacks {
    fun onCoinsEarned(delta: Int)
    fun onEnterMidWaveShop()
    fun onExitMidWaveShop()
    fun onStoryWin(levelIndex: Int, score: Int, earnedCoins: Int)
    fun onGameOver(levelIndex: Int, isSurvival: Boolean, score: Int, earnedCoins: Int)
    fun onLocalAttack(event: NetAttackEvent) {}
    fun onGuestDamageEnemy(enemyId: Int, damage: Float) {}
    fun onGuestDamageBoss(damage: Float) {}
}

class GameEngine(
    private val assets: AssetRepository,
    private val audio: AudioHapticsManager,
    private val callbacks: EngineCallbacks
) {
    var isActive: Boolean = false
        private set

    var levelIndex: Int = 0
        private set
    var isSurvival: Boolean = false
        private set
    var isMultiplayer: Boolean = false
        private set
    var isMultiplayerHost: Boolean = false
        private set

    var worldWidth: Float = 1982f
        private set
    var worldHeight: Float = 979f
        private set
    var elapsedTime: Float = 0f
        private set

    lateinit var player: PlayerEntity
        private set

    val remotePlayer = RemotePlayerEntity()

    val scenery = ArrayList<StageScenery>()
    val enemies = ArrayList<EnemyEntity>()
    val playerBullets = ArrayList<PlayerBulletEntity>()
    val enemyBullets = ArrayList<EnemyBulletEntity>()
    val coins = ArrayList<CoinEntity>()
    val crates = ArrayList<CrateEntity>()
    val effects = ArrayList<FxEntity>()
    var boss: BossEntity? = null
        private set

    var score: Int = 0
        private set
    var lives: Int = 3
        private set
    var earnedCoins: Int = 0
        private set
    var waveIndex: Int = 0
        private set
    var subWaveIndex: Int = 0
        private set
    var survivalRound: Int = 0
        private set
    var phase: GamePhase = GamePhase.WAVE
        private set

    private val spawnQueue = ArrayList<Char>()
    private var spawnTimer: Float = 0f
    private var crateTimer: Float = 10f
    private var bossSurvivalTimer: Float = 90f
    var shopTimer: Float = 0f
        private set

    // Synchronized weapon attack & animation state
    private var fireCooldown: Float = 0f
    var throwAnimTimer: Float = 0f
        private set
    var fireAnimTimer: Float = 0f
        private set
    var attackAnimTime: Float = 0f
        private set
    var isFiringFoam: Boolean = false
        private set
    var isGuitarSpinning: Boolean = false
        private set
    private var guitarTickAccum: Float = 0f
    private var remoteGuitarTimer: Float = 0f

    private var bannerText: String = ""
    private var bannerTimer: Float = 0f
    var mpStatusBanner: String = ""

    private var respawnTimer: Float = -1f
    private var winDelayTimer: Float = -1f
    private var loseDelayTimer: Float = -1f
    private var nextEnemyId: Int = 1

    // Camera & visual juice
    var cameraX: Float = 0f
        private set
    var cameraY: Float = 0f
        private set
    var viewportWidth: Float = 860f
        private set
    var viewportHeight: Float = 520f
        private set
    var shakeTimer: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set
    var damageVignette: Float = 0f
        private set

    // Separate Movement Joystick + Dedicated Attack Button inputs
    @Volatile
    var moveStick: StickInput = StickInput()

    @Volatile
    var attackPressed: Boolean = false

    @Volatile
    private var attackTapQueued: Boolean = false

    private var profile: SaveProfile = SaveProfile()

    private val isAuthoritativeWorld: Boolean
        get() = !isMultiplayer || isMultiplayerHost

    fun setAttackButtonState(pressed: Boolean) {
        if (pressed && !attackPressed) {
            attackTapQueued = true
        }
        attackPressed = pressed
        if (!pressed) {
            stopContinuousWeaponIfNeeded()
        }
    }

    fun syncProfile(newProfile: SaveProfile, refreshHealth: Boolean = false) {
        profile = newProfile
        if (isActive && refreshHealth) {
            val newMax = GameData.hpMaxTiers[profile.hpLevel.coerceIn(0, 3)].toFloat()
            player.maxHp = newMax
            player.hp = newMax
        }
    }

    fun updateViewport(canvasW: Float, canvasH: Float) {
        if (canvasW <= 1f || canvasH <= 1f) return
        val aspect = canvasW / canvasH
        val baseH = 520f
        val baseW = 550f
        if (aspect >= baseW / baseH) {
            viewportHeight = baseH
            viewportWidth = viewportHeight * aspect
        } else {
            viewportWidth = baseW
            viewportHeight = viewportWidth / aspect
        }
    }

    fun startGame(
        levelIdx: Int,
        survival: Boolean,
        saveProfile: SaveProfile,
        multiplayer: Boolean = false,
        asHost: Boolean = true,
        partnerName: String = "Player 2"
    ) {
        profile = saveProfile
        levelIndex = levelIdx.coerceIn(0, 4)
        isSurvival = survival
        isMultiplayer = multiplayer
        isMultiplayerHost = asHost

        val size = assets.bgSizes[levelIndex + 1]
        worldWidth = size?.width ?: 1982f
        worldHeight = size?.height ?: 979f

        scenery.clear()
        val rawScenery = assets.sceneryByLevel[levelIndex + 1].orEmpty()
        for (def in rawScenery) {
            val bmp = assets.getSprite(def.spriteKey)
            scenery.add(
                StageScenery(
                    def = def,
                    spriteW = bmp?.width ?: def.hitW.toInt(),
                    spriteH = bmp?.height ?: def.hitH.toInt()
                )
            )
        }

        enemies.clear()
        playerBullets.clear()
        enemyBullets.clear()
        coins.clear()
        crates.clear()
        effects.clear()
        boss = null

        elapsedTime = 0f
        score = 0
        lives = 3
        earnedCoins = 0
        waveIndex = 0
        subWaveIndex = 0
        survivalRound = 0
        spawnQueue.clear()
        spawnTimer = 0f
        crateTimer = rnd(8f, 12f)
        bossSurvivalTimer = 90f
        shopTimer = 0f

        cancelActiveAttackState()
        fireCooldown = 0f
        guitarTickAccum = 0f
        remoteGuitarTimer = 0f
        bannerText = ""
        bannerTimer = 0f
        mpStatusBanner = ""
        respawnTimer = -1f
        winDelayTimer = -1f
        loseDelayTimer = -1f
        shakeTimer = 0f
        shakeIntensity = 0f
        damageVignette = 0f
        moveStick = StickInput()
        attackPressed = false
        attackTapQueued = false

        val spawnOffsetX = if (multiplayer) (if (asHost) -48f else 48f) else 0f
        val maxHp = GameData.hpMaxTiers[profile.hpLevel.coerceIn(0, 3)].toFloat()
        player = PlayerEntity(
            x = (worldWidth / 2f + spawnOffsetX).coerceIn(40f, worldWidth - 40f),
            y = worldHeight / 2f,
            hp = maxHp,
            maxHp = maxHp,
            weapon = 1,
            angleDeg = 180f,
            ammoGuitar = maxGuitarAmmo(),
            ammoVinyl = maxVinylAmmo(),
            ammoWaterBomb = maxWaterBombAmmo(),
            ammoTeddy = 1
        )

        remotePlayer.apply {
            name = partnerName.ifBlank { if (asHost) "Player 2" else "Host" }
            val rx = (worldWidth / 2f - spawnOffsetX).coerceIn(40f, worldWidth - 40f)
            renderX = rx
            renderY = worldHeight / 2f
            targetX = rx
            targetY = worldHeight / 2f
            angleDeg = 180f
            weapon = 1
            moving = false
            attackState = "NONE"
            animTime = 0f
            attackAnimTime = 0f
            hp = 1000f
            this.maxHp = 1000f
            dead = false
            deathAnimTime = 0f
            invuln = false
            connected = multiplayer
            initialized = multiplayer
        }

        cameraX = player.x
        cameraY = player.y - 20f
        isActive = true

        audio.stopAllSfx()
        audio.resumeGameAudio()
        audio.playMusic("MUSIC_In_Game", restartIfSame = false)

        if (isAuthoritativeWorld) {
            startNextWave()
        } else {
            phase = GamePhase.WAVE
            showBanner(if (survival) "CO-OP SURVIVAL" else "CO-OP STAGE ${levelIndex + 1}")
        }
    }

    fun stopGame() {
        cancelActiveAttackState()
        audio.stopAllSfx()
        isActive = false
        isMultiplayer = false
        remotePlayer.connected = false
        moveStick = StickInput()
        attackPressed = false
        attackTapQueued = false
    }

    fun cancelActiveAttackState() {
        isFiringFoam = false
        isGuitarSpinning = false
        fireAnimTimer = 0f
        throwAnimTimer = 0f
        attackAnimTime = 0f
        attackTapQueued = false
        audio.stopWeaponSfx()
    }

    private fun stopContinuousWeaponIfNeeded() {
        if (isFiringFoam || isGuitarSpinning) {
            isFiringFoam = false
            isGuitarSpinning = false
            fireAnimTimer = 0f
            audio.stopWeaponSfx()
        }
    }

    fun selectWeapon(weaponIndex: Int) {
        if (!isActive || !profile.isWeaponUnlocked(weaponIndex)) return
        if (player.weapon != weaponIndex) {
            cancelActiveAttackState()
            fireCooldown = 0f
            player.weapon = weaponIndex
            audio.playUiSfx("SFX_Button_Click", 0.38f)
            audio.vibrate(HapticStrength.LIGHT)
        }
    }

    fun finishMidWaveShop() {
        if (!isActive || phase != GamePhase.SHOP) return
        cancelActiveAttackState()
        player.maxHp = GameData.hpMaxTiers[profile.hpLevel.coerceIn(0, 3)].toFloat()
        player.hp = player.maxHp
        player.ammoGuitar = maxGuitarAmmo()
        player.ammoVinyl = maxVinylAmmo()
        player.ammoWaterBomb = maxWaterBombAmmo()
        player.ammoTeddy = 1
        audio.playMusic("MUSIC_In_Game")
        if (isAuthoritativeWorld) {
            startNextWave()
        } else {
            phase = GamePhase.WAVE
        }
        callbacks.onExitMidWaveShop()
    }

    fun currentAttackStateName(): String = when {
        player.dead -> "NONE"
        player.weapon == 2 && isGuitarSpinning -> "GUITAR"
        player.weapon == 1 && (isFiringFoam || fireAnimTimer > 0f) -> "FIRE"
        (player.weapon == 3 || player.weapon == 4 || player.weapon == 5) && throwAnimTimer > 0f -> "THROW"
        else -> "NONE"
    }

    fun exportLocalPlayerState(playerName: String): NetPlayerState = NetPlayerState(
        name = playerName,
        x = player.x,
        y = player.y,
        angleDeg = player.angleDeg,
        weapon = player.weapon,
        moving = player.moving,
        attackState = currentAttackStateName(),
        hp = player.hp,
        maxHp = player.maxHp,
        dead = player.dead,
        invuln = player.invulnTimer > 0f
    )

    fun applyRemotePlayerState(state: NetPlayerState) {
        if (!isActive || !isMultiplayer) return
        val prevAttack = remotePlayer.attackState
        remotePlayer.name = state.name.ifBlank { remotePlayer.name }
        remotePlayer.targetX = state.x.coerceIn(14f, worldWidth - 14f)
        remotePlayer.targetY = state.y.coerceIn(14f, worldHeight - 14f)
        if (!remotePlayer.initialized) {
            remotePlayer.renderX = remotePlayer.targetX
            remotePlayer.renderY = remotePlayer.targetY
            remotePlayer.initialized = true
        }
        remotePlayer.angleDeg = state.angleDeg
        remotePlayer.weapon = state.weapon.coerceIn(1, 5)
        remotePlayer.moving = state.moving
        remotePlayer.attackState = state.attackState
        if (state.attackState != "NONE" && state.attackState != prevAttack) {
            remotePlayer.attackAnimTime = 0f
        }
        remotePlayer.hp = state.hp
        remotePlayer.maxHp = state.maxHp.coerceAtLeast(1f)
        if (state.dead && !remotePlayer.dead) {
            remotePlayer.deathAnimTime = 0f
        }
        remotePlayer.dead = state.dead
        remotePlayer.invuln = state.invuln
        remotePlayer.connected = true
    }

    fun setPartnerDisconnected(reason: String) {
        remotePlayer.connected = false
        remotePlayer.attackState = "NONE"
        mpStatusBanner = reason
    }

    fun applyRemoteAttack(event: NetAttackEvent) {
        if (!isActive || !isMultiplayer) return
        val (vx, vy) = vectorFromAngle(event.angleDeg)
        when (event.weapon) {
            1 -> {
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBulletFireExtinguisher",
                        x = event.x + vx * 30f,
                        y = event.y + vy * 30f - 30f,
                        vx = vx * 450f,
                        vy = vy * 450f,
                        remainingRange = if (event.upgradeLevel > 1) 200f else 150f,
                        damage = if (event.upgradeLevel > 2) 30f else 20f,
                        hitsLeft = 1,
                        fromRemote = true
                    )
                )
            }

            2 -> {
                if (isAuthoritativeWorld) {
                    applyAoe(event.x, event.y, 50f, if (event.upgradeLevel > 2) 30f else 20f)
                }
            }

            3 -> {
                val spread = when (event.upgradeLevel) {
                    1 -> listOf(0f)
                    2 -> listOf(-7f, 7f)
                    else -> listOf(-12f, 0f, 12f)
                }
                for (offset in spread) {
                    val (ux, uy) = vectorFromAngle(event.angleDeg + offset)
                    playerBullets.add(
                        PlayerBulletEntity(
                            spriteKey = "GrBulletVinyl",
                            x = event.x + ux * 25f,
                            y = event.y + uy * 25f - 30f,
                            vx = ux * 500f,
                            vy = uy * 500f,
                            remainingRange = 500f,
                            damage = 250f,
                            hitsLeft = 3,
                            fromRemote = true
                        )
                    )
                }
                audio.playSfx("SFX_Weapon_Vinyl_Throw", 0.25f, 120L)
            }

            4 -> {
                val range = if (event.upgradeLevel > 2) 240f else 190f
                val radius = if (event.upgradeLevel > 2) 100f else 70f
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBulletWaterBomb",
                        x = event.x,
                        y = event.y,
                        isLob = true,
                        startX = event.x,
                        startY = event.y,
                        targetX = (event.x + vx * range).coerceIn(20f, worldWidth - 20f),
                        targetY = (event.y + vy * range).coerceIn(20f, worldHeight - 20f),
                        blastRadius = radius,
                        fromRemote = true
                    )
                )
                audio.playSfx("SFX_Weapon_Throw", 0.25f, 120L)
            }

            5 -> {
                val radius = when (event.upgradeLevel) {
                    2 -> 200f
                    3 -> 300f
                    else -> 110f
                }
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBomb",
                        x = event.x + vx * 20f,
                        y = event.y + vy * 20f,
                        isBomb = true,
                        fuseTimer = 2.5f,
                        blastRadius = radius,
                        fromRemote = true
                    )
                )
                audio.playSfx("SFX_Weapon_Teddy", 0.25f, 120L)
            }
        }
    }

    fun applyGuestDamageEnemy(enemyId: Int, damage: Float) {
        if (!isAuthoritativeWorld) return
        val target = enemies.firstOrNull { it.id == enemyId && !it.dead } ?: return
        hurtEnemy(target, damage)
    }

    fun applyGuestDamageBoss(damage: Float) {
        if (!isAuthoritativeWorld) return
        hurtBoss(damage)
    }

    fun exportWorldSnapshot(): NetWorldSnapshot {
        val enemySnaps = enemies.asSequence().filter { !it.dead }.take(60).map { e ->
            NetEnemySnapshot(
                id = e.id,
                code = e.archetype.code,
                chName = e.chName,
                x = e.x,
                y = e.y,
                hp = e.hp,
                angleDeg = e.angleDeg,
                slow = e.slowTimer > 0f
            )
        }.toList()

        val b = boss
        val bossSnap = if (b != null && !b.dead) {
            NetBossSnapshot(
                key = b.archetype.key,
                x = b.x,
                y = b.y,
                hp = b.hp,
                maxHp = b.maxHp,
                angleDeg = b.angleDeg,
                state = b.state
            )
        } else null

        return NetWorldSnapshot(
            waveIndex = waveIndex,
            survivalRound = survivalRound,
            score = score,
            phase = phase.name,
            bannerText = bannerText,
            enemies = enemySnaps,
            boss = bossSnap
        )
    }

    fun applyWorldSnapshot(snap: NetWorldSnapshot) {
        if (!isActive || isAuthoritativeWorld) return
        waveIndex = snap.waveIndex
        survivalRound = snap.survivalRound
        score = snap.score
        if (snap.bannerText.isNotEmpty() && snap.bannerText != bannerText) {
            showBanner(snap.bannerText)
        }

        val incomingPhase = GamePhase.entries.firstOrNull { it.name == snap.phase } ?: GamePhase.WAVE
        if (incomingPhase == GamePhase.SHOP && phase != GamePhase.SHOP) {
            enterShopPhase()
        } else if (incomingPhase != GamePhase.SHOP && phase == GamePhase.SHOP) {
            finishMidWaveShop()
        } else {
            phase = incomingPhase
        }

        // Reconcile enemy list smoothly by ID
        val byId = enemies.associateBy { it.id }
        val seenIds = HashSet<Int>(snap.enemies.size)
        for (se in snap.enemies) {
            seenIds.add(se.id)
            val existing = byId[se.id]
            if (existing != null) {
                existing.targetX = se.x
                existing.targetY = se.y
                if (se.hp < existing.hp) existing.flashTimer = 0.06f
                existing.hp = se.hp
                existing.angleDeg = se.angleDeg
                existing.slowTimer = if (se.slow) 0.5f else 0f
            } else {
                val arch = GameData.enemies[se.code] ?: continue
                enemies.add(
                    EnemyEntity(
                        id = se.id,
                        archetype = arch,
                        chName = se.chName,
                        x = se.x,
                        y = se.y,
                        hp = se.hp,
                        maxHp = arch.maxHp,
                        angleDeg = se.angleDeg,
                        animTime = rnd(0f, 3f),
                        targetX = se.x,
                        targetY = se.y
                    )
                )
            }
        }
        val iter = enemies.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (!seenIds.contains(e.id)) {
                effects.add(FxEntity("ENEMY_DEATH", "SPLAT_1", e.x, e.y))
                iter.remove()
            }
        }

        // Reconcile boss
        val sb = snap.boss
        if (sb != null) {
            val existingBoss = boss
            if (existingBoss != null && existingBoss.archetype.key == sb.key) {
                existingBoss.targetX = sb.x
                existingBoss.targetY = sb.y
                if (sb.hp < existingBoss.hp) existingBoss.flashTimer = 0.05f
                existingBoss.hp = sb.hp
                existingBoss.angleDeg = sb.angleDeg
                existingBoss.state = sb.state
            } else {
                val arch = GameData.bosses[sb.key]
                if (arch != null) {
                    boss = BossEntity(
                        archetype = arch,
                        x = sb.x,
                        y = sb.y,
                        hp = sb.hp,
                        maxHp = sb.maxHp,
                        angleDeg = sb.angleDeg,
                        state = sb.state,
                        targetX = sb.x,
                        targetY = sb.y
                    )
                    audio.playSfx(arch.introSfx, 0.7f)
                }
            }
        } else if (boss != null) {
            effects.add(FxEntity("MAGIC_EXPLODE", "EXPLODE_1", boss!!.x, boss!!.y))
            audio.playSfx("SFX_Ghost_Explosion", 0.6f)
            boss = null
        }
    }

    fun step(rawDt: Float, allowCombat: Boolean) {
        if (!isActive) return
        val dt = rawDt.coerceIn(0f, 0.05f)
        elapsedTime += dt
        player.animTime += dt
        attackAnimTime += dt

        if (player.hurtSfxTimer > 0f) player.hurtSfxTimer -= dt
        if (player.invulnTimer > 0f) player.invulnTimer -= dt
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerText = ""
        }
        if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)
        if (damageVignette > 0f) damageVignette = max(0f, damageVignette - dt * 2.2f)

        // Interpolate remote partner smoothly at 60fps
        if (isMultiplayer && remotePlayer.connected) {
            val lerpFactor = (dt * 14f).coerceIn(0f, 1f)
            remotePlayer.renderX += (remotePlayer.targetX - remotePlayer.renderX) * lerpFactor
            remotePlayer.renderY += (remotePlayer.targetY - remotePlayer.renderY) * lerpFactor
            remotePlayer.animTime += dt
            remotePlayer.attackAnimTime += dt
            if (remotePlayer.dead) {
                remotePlayer.deathAnimTime += dt
            }
            if (isAuthoritativeWorld && remotePlayer.attackState == "GUITAR" && !remotePlayer.dead) {
                remoteGuitarTimer -= dt
                if (remoteGuitarTimer <= 0f) {
                    remoteGuitarTimer = 0.08f
                    applyAoe(remotePlayer.renderX, remotePlayer.renderY, 50f, 22f)
                }
            }
        }

        // Deferred win/lose/respawn timers managed inside simulation loop
        if (winDelayTimer > 0f) {
            winDelayTimer -= dt
            if (winDelayTimer <= 0f) {
                cancelActiveAttackState()
                callbacks.onStoryWin(levelIndex, score, earnedCoins)
                return
            }
        }
        if (loseDelayTimer > 0f) {
            loseDelayTimer -= dt
            if (loseDelayTimer <= 0f) {
                cancelActiveAttackState()
                callbacks.onGameOver(levelIndex, isSurvival, score, earnedCoins)
                return
            }
        }
        if (respawnTimer > 0f) {
            respawnTimer -= dt
            if (respawnTimer <= 0f && player.dead) {
                player.dead = false
                player.hp = player.maxHp
                player.invulnTimer = 2.5f
                player.x = worldWidth / 2f
                player.y = worldHeight / 2f
            }
        }
        if (player.dead) {
            player.deathAnimTime += dt
        }

        if (phase == GamePhase.SHOP) {
            stopContinuousWeaponIfNeeded()
            if (isAuthoritativeWorld) {
                shopTimer -= dt
                if (shopTimer <= 0f) {
                    finishMidWaveShop()
                }
            } else {
                shopTimer = max(0f, shopTimer - dt)
            }
            updateCamera()
            return
        }

        if (!allowCombat) {
            stopContinuousWeaponIfNeeded()
            updateCamera()
            return
        }

        // 1. Virtual Movement Joystick (Movement ONLY) + Dedicated Attack Button (Attack ONLY)
        var mx = moveStick.x
        var my = moveStick.y
        val ml = hypot(mx, my)
        if (ml > 1f) {
            mx /= ml
            my /= ml
        }

        if (!player.dead) {
            val isMoving = ml > 0.1f
            player.moving = isMoving
            if (isMoving) {
                player.angleDeg = angleFromVector(mx, my)
                player.x = (player.x + mx * 175f * dt).coerceIn(14f, worldWidth - 14f)
                player.y = (player.y + my * 175f * dt).coerceIn(14f, worldHeight - 14f)
                slidePlayer(10f)
            }
            handleWeaponFire(dt, fireNow = attackPressed || attackTapQueued)
            attackTapQueued = false
        } else {
            cancelActiveAttackState()
        }

        if (throwAnimTimer > 0f) {
            throwAnimTimer = max(0f, throwAnimTimer - dt)
        }
        if (fireAnimTimer > 0f) {
            fireAnimTimer = max(0f, fireAnimTimer - dt)
            if (fireAnimTimer <= 0f && !isFiringFoam && player.weapon == 1) {
                audio.stopWeaponSfx()
            }
        }

        // 2. Wave progression (authoritative host or single player)
        if (isAuthoritativeWorld) {
            stepWaves(dt)

            // 3. Weapon crates
            crateTimer -= dt
            if (crateTimer <= 0f && crates.size < 3 && phase != GamePhase.SHOP) {
                crateTimer = rnd(10f, 15f)
                val unlocked = listOf(2, 3, 4, 5).filter { profile.isWeaponUnlocked(it) }
                if (unlocked.isNotEmpty()) {
                    val chosen = unlocked[Random.nextInt(unlocked.size)]
                    val cx = (player.x + rnd(-200f, 200f)).coerceIn(40f, worldWidth - 40f)
                    val cy = (player.y + rnd(-150f, 150f)).coerceIn(40f, worldHeight - 40f)
                    val spriteKey = GameData.crateSpriteKeys[chosen] ?: "GrCrateGuitar"
                    crates.add(CrateEntity(chosen, spriteKey, cx, cy))
                }
            }
        }

        // 4. Enemies update & touch damage
        var touchDamageRate = 0f
        for (i in 0 until enemies.size) {
            val e = enemies[i]
            if (e.dead) continue
            e.animTime += dt
            if (e.flashTimer > 0f) e.flashTimer -= dt
            if (e.slowTimer > 0f) e.slowTimer -= dt

            if (isAuthoritativeWorld) {
                // Chase nearest alive player (Host or Co-op Partner)
                val (targetX, targetY, hasTarget) = nearestAlivePlayerTarget(e.x, e.y)
                val dx = targetX - e.x
                val dy = targetY - e.y
                val dist = hypot(dx, dy).coerceAtLeast(0.001f)
                val speed = e.archetype.speed * if (e.slowTimer > 0f) 0.5f else 1f
                if (hasTarget && dist > 6f) {
                    e.x += (dx / dist) * speed * dt
                    e.y += (dy / dist) * speed * dt
                    e.angleDeg = angleFromVector(dx, dy)
                }
                slideEnemy(e)
            } else {
                // Client smoothly interpolates host enemy positions
                val factor = (dt * 12f).coerceIn(0f, 1f)
                e.x += (e.targetX - e.x) * factor
                e.y += (e.targetY - e.y) * factor
            }

            val distToLocal = hypot(player.x - e.x, player.y - e.y)
            if (!player.dead && distToLocal < e.archetype.radius + 12f) {
                touchDamageRate += e.archetype.touchDamage
            }
            if (isAuthoritativeWorld && Random.nextFloat() < dt * 0.05f && distToLocal < 500f) {
                val ambient = when (e.archetype.code) {
                    'W' -> "SFX_Werewolf_Grunt_1"
                    'M' -> "SFX_Mummy_Moan_1"
                    else -> "SFX_Zombie_Laugh_1"
                }
                audio.playSfx(ambient, 0.14f, 450L)
            }
        }

        // Soft separation between enemies (authoritative)
        if (isAuthoritativeWorld) {
            for (i in 0 until enemies.size) {
                val a = enemies[i]
                if (a.dead) continue
                for (j in i + 1 until enemies.size) {
                    val b = enemies[j]
                    if (b.dead) continue
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val minDist = a.archetype.radius + b.archetype.radius - 4f
                    val d2 = dx * dx + dy * dy
                    if (d2 < minDist * minDist && d2 > 0.01f) {
                        val d = kotlin.math.sqrt(d2)
                        val push = ((minDist - d) / 2f) * 0.3f
                        val nx = dx / d
                        val ny = dy / d
                        a.x -= nx * push
                        a.y -= ny * push
                        b.x += nx * push
                        b.y += ny * push
                    }
                }
            }
        }

        // 5. Boss update & touch damage
        val currentBoss = boss
        if (currentBoss != null && !currentBoss.dead) {
            if (isAuthoritativeWorld) {
                stepBoss(currentBoss, dt)
            } else {
                currentBoss.animTime += dt
                if (currentBoss.flashTimer > 0f) currentBoss.flashTimer -= dt
                val factor = (dt * 12f).coerceIn(0f, 1f)
                currentBoss.x += (currentBoss.targetX - currentBoss.x) * factor
                currentBoss.y += (currentBoss.targetY - currentBoss.y) * factor
            }
            if (!player.dead) {
                val distToBoss = hypot(currentBoss.x - player.x, currentBoss.y - player.y)
                if (distToBoss < currentBoss.archetype.radius + 12f) {
                    val mult = if (currentBoss.state == "spin") 1.5f else 1f
                    touchDamageRate += currentBoss.archetype.touchDamage * mult
                }
            }
        }
        if (touchDamageRate > 0f) {
            damagePlayer(touchDamageRate * 6f * dt)
        }

        // 6. Player projectiles
        stepPlayerBullets(dt)

        // 7. Enemy projectiles
        for (i in 0 until enemyBullets.size) {
            val eb = enemyBullets[i]
            if (eb.dead) continue
            eb.x += eb.vx * dt
            eb.y += eb.vy * dt
            eb.life -= dt
            if (eb.life <= 0f || hitScenery(eb.x, eb.y, 2f) != null) {
                eb.dead = true
            } else if (!player.dead && hypot(eb.x - player.x, eb.y - player.y) < 18f) {
                eb.dead = true
                damagePlayer(eb.damage)
            }
        }

        // 8. Coins magnetic pickup
        for (i in 0 until coins.size) {
            val c = coins[i]
            if (c.dead) continue
            c.animTime += dt
            val dx = player.x - c.x
            val dy = player.y - c.y
            val dist = hypot(dx, dy)
            if (!player.dead && dist < 90f && dist > 0.1f) {
                c.x += (dx / dist) * 260f * dt
                c.y += (dy / dist) * 260f * dt
            }
            if (!player.dead && dist < 22f) {
                c.dead = true
                audio.playSfx("SFX_Collect_Coin", 0.3f, 65L)
                audio.vibrate(HapticStrength.LIGHT)
                effects.add(FxEntity("COLLECTABLE_COIN", "COLLECT", c.x, c.y))
            }
        }

        // 9. Weapon crates pickup
        for (i in 0 until crates.size) {
            val cr = crates[i]
            if (cr.dead) continue
            if (!player.dead && hypot(player.x - cr.x, player.y - cr.y) < 32f) {
                cr.dead = true
                audio.playSfx("SFX_Collect_Weapon", 0.5f)
                audio.vibrate(HapticStrength.MEDIUM)
                when (cr.weaponIndex) {
                    2 -> player.ammoGuitar = maxGuitarAmmo()
                    3 -> player.ammoVinyl = maxVinylAmmo()
                    4 -> player.ammoWaterBomb = maxWaterBombAmmo()
                    5 -> player.ammoTeddy = 1
                }
            }
        }

        // 10. FX expiration
        for (i in 0 until effects.size) {
            val fx = effects[i]
            fx.animTime += dt
            val seq = assets.getSequence(fx.chName, fx.seqName, 0f)
            if (seq == null || fx.animTime * seq.rate >= seq.count) {
                fx.dead = true
            }
        }

        // Prune dead entities
        enemies.removeAll { it.dead }
        playerBullets.removeAll { it.dead }
        enemyBullets.removeAll { it.dead }
        coins.removeAll { it.dead }
        crates.removeAll { it.dead }
        effects.removeAll { it.dead }

        updateCamera()
    }

    private fun nearestAlivePlayerTarget(fromX: Float, fromY: Float): Triple<Float, Float, Boolean> {
        val localAlive = !player.dead
        val remoteAlive = isMultiplayer && remotePlayer.connected && !remotePlayer.dead
        return when {
            localAlive && remoteAlive -> {
                val dLocal = hypot(player.x - fromX, player.y - fromY)
                val dRemote = hypot(remotePlayer.renderX - fromX, remotePlayer.renderY - fromY)
                if (dRemote < dLocal) {
                    Triple(remotePlayer.renderX, remotePlayer.renderY, true)
                } else {
                    Triple(player.x, player.y, true)
                }
            }

            localAlive -> Triple(player.x, player.y, true)
            remoteAlive -> Triple(remotePlayer.renderX, remotePlayer.renderY, true)
            else -> Triple(player.x, player.y, false)
        }
    }

    private fun handleWeaponFire(dt: Float, fireNow: Boolean) {
        if (fireCooldown > 0f) fireCooldown -= dt
        val w = player.weapon

        // Weapon 2: Continuous Guitar Spin
        if (w == 2) {
            if (isFiringFoam) {
                isFiringFoam = false
                audio.stopWeaponSfx()
            }
            val active = player.ammoGuitar > 0 && fireNow
            if (active) {
                if (!isGuitarSpinning) {
                    isGuitarSpinning = true
                    attackAnimTime = 0f
                    guitarTickAccum = 0f
                    audio.startContinuousWeaponSfx("SFX_Weapon_Guitar_Spin", 0.44f)
                }
                guitarTickAccum -= dt
                val dmg = if (profile.gtLevel > 2) 30f else 20f
                while (guitarTickAccum <= 0f) {
                    guitarTickAccum += 1f / 30f
                    player.ammoGuitar--
                    applyAoe(player.x, player.y, 50f, dmg)
                    if (player.ammoGuitar <= 0) {
                        isGuitarSpinning = false
                        audio.stopWeaponSfx()
                        break
                    }
                }
            } else if (isGuitarSpinning) {
                isGuitarSpinning = false
                audio.stopWeaponSfx()
            }
            return
        }

        if (isGuitarSpinning) {
            isGuitarSpinning = false
            audio.stopWeaponSfx()
        }

        // Weapon 1: Continuous Fire Extinguisher
        if (w == 1) {
            if (fireNow) {
                if (!isFiringFoam) {
                    isFiringFoam = true
                    attackAnimTime = 0f
                    audio.startContinuousWeaponSfx("SFX_FireExtinguisher", 0.34f)
                }
                if (fireCooldown <= 0f) {
                    fireCooldown = 0.11f
                    fireAnimTimer = 0.13f
                    val (vx, vy) = vectorFromAngle(player.angleDeg)
                    playerBullets.add(
                        PlayerBulletEntity(
                            spriteKey = "GrBulletFireExtinguisher",
                            x = player.x + vx * 30f,
                            y = player.y + vy * 30f - 30f,
                            vx = vx * 450f,
                            vy = vy * 450f,
                            remainingRange = if (profile.feLevel > 1) 200f else 150f,
                            damage = if (profile.feLevel > 2) 30f else 20f,
                            hitsLeft = 1
                        )
                    )
                    if (isMultiplayer) {
                        callbacks.onLocalAttack(NetAttackEvent(1, player.x, player.y, player.angleDeg, profile.feLevel))
                    }
                }
            } else if (isFiringFoam) {
                isFiringFoam = false
                fireAnimTimer = 0f
                audio.stopWeaponSfx()
            }
            return
        }

        if (isFiringFoam) {
            isFiringFoam = false
            audio.stopWeaponSfx()
        }

        // Weapons 3, 4, 5: Triggered one-shot throws/drops
        if (!fireNow || fireCooldown > 0f) return
        val (vx, vy) = vectorFromAngle(player.angleDeg)

        when (w) {
            3 -> if (player.ammoVinyl > 0) {
                fireCooldown = 0.85f
                player.ammoVinyl--
                val spread = when (profile.viLevel) {
                    1 -> listOf(0f)
                    2 -> listOf(-7f, 7f)
                    else -> listOf(-12f, 0f, 12f)
                }
                for (offset in spread) {
                    val (ux, uy) = vectorFromAngle(player.angleDeg + offset)
                    playerBullets.add(
                        PlayerBulletEntity(
                            spriteKey = "GrBulletVinyl",
                            x = player.x + ux * 25f,
                            y = player.y + uy * 25f - 30f,
                            vx = ux * 500f,
                            vy = uy * 500f,
                            remainingRange = 500f,
                            damage = 250f,
                            hitsLeft = 3
                        )
                    )
                }
                attackAnimTime = 0f
                throwAnimTimer = 0.32f
                audio.playOneShotWeaponSfx("SFX_Weapon_Vinyl_Throw", 0.52f)
                audio.vibrate(HapticStrength.MEDIUM)
                if (isMultiplayer) {
                    callbacks.onLocalAttack(NetAttackEvent(3, player.x, player.y, player.angleDeg, profile.viLevel))
                }
            } else {
                fireCooldown = 0.25f
            }

            4 -> if (player.ammoWaterBomb > 0) {
                fireCooldown = 0.65f
                player.ammoWaterBomb--
                val range = if (profile.wbLevel > 2) 235f else 185f
                val radius = if (profile.wbLevel > 2) 100f else 70f
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBulletWaterBomb",
                        x = player.x,
                        y = player.y,
                        isLob = true,
                        startX = player.x,
                        startY = player.y,
                        targetX = (player.x + vx * range).coerceIn(20f, worldWidth - 20f),
                        targetY = (player.y + vy * range).coerceIn(20f, worldHeight - 20f),
                        blastRadius = radius
                    )
                )
                attackAnimTime = 0f
                throwAnimTimer = 0.32f
                audio.playOneShotWeaponSfx("SFX_Weapon_Throw", 0.52f)
                audio.vibrate(HapticStrength.MEDIUM)
                if (isMultiplayer) {
                    callbacks.onLocalAttack(NetAttackEvent(4, player.x, player.y, player.angleDeg, profile.wbLevel))
                }
            } else {
                fireCooldown = 0.25f
            }

            5 -> if (player.ammoTeddy > 0) {
                fireCooldown = 0.5f
                player.ammoTeddy--
                val radius = when (profile.tbLevel) {
                    2 -> 200f
                    3 -> 300f
                    else -> 110f
                }
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBomb",
                        x = player.x + vx * 20f,
                        y = player.y + vy * 20f,
                        isBomb = true,
                        fuseTimer = 2.5f,
                        blastRadius = radius
                    )
                )
                attackAnimTime = 0f
                throwAnimTimer = 0.28f
                audio.playOneShotWeaponSfx("SFX_Weapon_Teddy", 0.52f)
                audio.vibrate(HapticStrength.MEDIUM)
                if (isMultiplayer) {
                    callbacks.onLocalAttack(NetAttackEvent(5, player.x, player.y, player.angleDeg, profile.tbLevel))
                }
            } else {
                fireCooldown = 0.25f
            }
        }
    }

    private fun stepPlayerBullets(dt: Float) {
        for (i in 0 until playerBullets.size) {
            val b = playerBullets[i]
            if (b.dead) continue
            if (b.isLob) {
                b.lobProgress += dt / 0.55f
                val k = min(1f, b.lobProgress)
                b.x = b.startX + (b.targetX - b.startX) * k
                b.y = b.startY + (b.targetY - b.startY) * k
                b.zHeight = sin(k * PI).toFloat() * 90f
                if (k >= 1f) {
                    b.dead = true
                    if (!b.fromRemote) {
                        applyAoe(b.targetX, b.targetY, b.blastRadius, 250f)
                        audio.vibrate(HapticStrength.MEDIUM)
                        triggerShake(0.18f, 6f)
                    } else if (isAuthoritativeWorld) {
                        applyAoe(b.targetX, b.targetY, b.blastRadius, 250f)
                    }
                    effects.add(FxEntity("WATER_EXPLODE", "EXPLODE_1", b.targetX, b.targetY))
                    audio.playSfx("SFX_Water_Bomb_Explode", if (b.fromRemote) 0.3f else 0.5f)
                    for (e in enemies) {
                        if (!e.dead && hypot(e.x - b.targetX, e.y - b.targetY) < b.blastRadius + 40f) {
                            e.slowTimer = 3f
                        }
                    }
                }
                continue
            }
            if (b.isBomb) {
                b.fuseTimer -= dt
                if (b.fuseTimer <= 0f) {
                    b.dead = true
                    if (!b.fromRemote) {
                        applyAoe(b.x, b.y, b.blastRadius, 250f)
                        audio.vibrate(HapticStrength.HEAVY)
                        triggerShake(0.32f, 12f)
                    } else if (isAuthoritativeWorld) {
                        applyAoe(b.x, b.y, b.blastRadius, 250f)
                    }
                    effects.add(FxEntity("BOMB_EXPLODE", "EXPLODE_1", b.x, b.y))
                    audio.playSfx("SFX_Weapon_Teddy_Explode", if (b.fromRemote) 0.4f else 0.7f)
                }
                continue
            }

            val stepDist = hypot(b.vx, b.vy) * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.remainingRange -= stepDist
            if (b.remainingRange <= 0f || b.x < 0f || b.y < 0f || b.x > worldWidth || b.y > worldHeight ||
                hitScenery(b.x, b.y + 30f, 2f) != null
            ) {
                b.dead = true
                continue
            }

            for (e in enemies) {
                if (e.dead || b.hitEntityIds.contains(e.id)) continue
                if (hypot(e.x - b.x, e.y - b.y) < e.archetype.radius + 10f) {
                    b.hitEntityIds.add(e.id)
                    if (isAuthoritativeWorld) {
                        hurtEnemy(e, b.damage)
                    } else if (!b.fromRemote) {
                        e.flashTimer = 0.06f
                        callbacks.onGuestDamageEnemy(e.id, b.damage)
                    }
                    if (b.spriteKey == "GrBulletVinyl") {
                        audio.playSfx("SFX_Weapon_Vinyl_Smash", 0.3f)
                    } else {
                        e.slowTimer = 0.4f
                    }
                    b.hitsLeft--
                    if (b.hitsLeft <= 0) {
                        b.dead = true
                        break
                    }
                }
            }

            val currentBoss = boss
            if (!b.dead && currentBoss != null && !currentBoss.dead && !b.hitBoss) {
                if (hypot(currentBoss.x - b.x, currentBoss.y - b.y) < currentBoss.archetype.radius + 10f) {
                    b.hitBoss = true
                    if (isAuthoritativeWorld) {
                        hurtBoss(b.damage)
                    } else if (!b.fromRemote) {
                        currentBoss.flashTimer = 0.05f
                        callbacks.onGuestDamageBoss(b.damage)
                    }
                    b.hitsLeft--
                    if (b.hitsLeft <= 0) b.dead = true
                }
            }
        }
    }

    private fun stepWaves(dt: Float) {
        if (phase != GamePhase.WAVE) return
        spawnTimer -= dt
        if (spawnQueue.isNotEmpty() && spawnTimer <= 0f) {
            val code = spawnQueue.removeAt(spawnQueue.lastIndex)
            spawnEnemy(code)
            spawnTimer = if (isSurvival) max(0.3f, 1f - survivalRound * 0.05f) else 0.18f
        }
        val aliveCount = enemies.count { !it.dead }
        if (!isSurvival) {
            val level = GameData.levels[levelIndex]
            val subCount = level.z.getOrNull(waveIndex)?.size ?: 0
            val threshold = if (subWaveIndex + 1 < subCount) 3 else 0
            if (spawnQueue.isEmpty() && aliveCount <= threshold) {
                if (subWaveIndex + 1 < subCount) {
                    subWaveIndex++
                    fillSubWave()
                } else if (aliveCount == 0) {
                    if (waveIndex + 1 < level.z.size) {
                        waveIndex++
                        enterShopPhase()
                    } else {
                        spawnBoss()
                    }
                }
            }
        } else {
            if (spawnQueue.isEmpty() && aliveCount == 0) {
                enterShopPhase()
            }
            bossSurvivalTimer -= dt
            if (bossSurvivalTimer <= 0f && boss == null) {
                spawnBoss()
            }
        }
    }

    private fun enterShopPhase() {
        cancelActiveAttackState()
        phase = GamePhase.SHOP
        shopTimer = 10f
        moveStick = StickInput()
        attackPressed = false
        audio.playMusic("MUSIC_Shop")
        callbacks.onEnterMidWaveShop()
    }

    private fun startNextWave() {
        phase = GamePhase.WAVE
        subWaveIndex = 0
        spawnQueue.clear()
        if (isSurvival) {
            survivalRound++
            val round = survivalRound
            val types = listOf('Z', 'W', 'M', 'B')
            types.forEachIndexed { idx, code ->
                val base = when (code) {
                    'Z' -> 8
                    'W' -> 3
                    'M' -> 2
                    else -> 1
                }
                val unlocked = if (idx > 1 && round < 3) 0f else 1f
                val count = ceil(base * (1f + round * 0.35f) * unlocked).toInt()
                repeat(count) { spawnQueue.add(code) }
            }
            spawnQueue.shuffle()
            showBanner("WAVE $round")
        } else {
            fillSubWave()
            val totalWaves = GameData.levels[levelIndex].z.size
            showBanner("WAVE ${waveIndex + 1} OF $totalWaves")
        }
    }

    private fun fillSubWave() {
        val level = GameData.levels[levelIndex]
        val zCount = level.z.getOrNull(waveIndex)?.getOrNull(subWaveIndex) ?: 0
        val wCount = level.w.getOrNull(waveIndex)?.getOrNull(subWaveIndex) ?: 0
        val mCount = level.m.getOrNull(waveIndex)?.getOrNull(subWaveIndex) ?: 0
        val bCount = level.b.getOrNull(waveIndex)?.getOrNull(subWaveIndex) ?: 0
        repeat(zCount) { spawnQueue.add('Z') }
        repeat(wCount) { spawnQueue.add('W') }
        repeat(mCount) { spawnQueue.add('M') }
        repeat(bCount) { spawnQueue.add('B') }
        spawnQueue.shuffle()
    }

    private fun spawnEnemy(code: Char) {
        val archetype = GameData.enemies[code] ?: return
        val (sx, sy) = findSpawnPos()
        val chName = if (code == 'Z') "ZOMBIE${Random.nextInt(1, 5)}" else archetype.baseCh
        enemies.add(
            EnemyEntity(
                id = nextEnemyId++,
                archetype = archetype,
                chName = chName,
                x = sx,
                y = sy,
                hp = archetype.maxHp,
                maxHp = archetype.maxHp,
                animTime = rnd(0f, 3f)
            )
        )
    }

    private fun spawnBoss() {
        val key = if (isSurvival) {
            GameData.survivalBossOrder[(survivalRound - 1).coerceAtLeast(0) % GameData.survivalBossOrder.size]
        } else {
            GameData.levels[levelIndex].bossKey
        }
        val archetype = GameData.bosses[key] ?: return
        val (bx, by) = if (key == "frankie") {
            worldWidth / 2f to worldHeight / 2f
        } else {
            findSpawnPos()
        }
        boss = BossEntity(
            archetype = archetype,
            x = bx,
            y = by,
            hp = archetype.maxHp,
            maxHp = archetype.maxHp
        )
        phase = GamePhase.BOSS
        showBanner("BOSS: ${archetype.displayName.uppercase()}")
        audio.playSfx(archetype.introSfx, 0.8f)
        audio.vibrate(HapticStrength.HEAVY)
        triggerShake(0.28f, 9f)
    }

    private fun stepBoss(b: BossEntity, dt: Float) {
        b.animTime += dt
        b.cooldown -= dt
        if (b.flashTimer > 0f) b.flashTimer -= dt

        val (targetX, targetY, _) = nearestAlivePlayerTarget(b.x, b.y)
        val dx = targetX - b.x
        val dy = targetY - b.y
        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
        var speed = b.archetype.speed

        when (b.archetype.key) {
            "wolf" -> {
                when (b.state) {
                    "walk" -> if (b.cooldown <= 0f) {
                        b.state = "howl"
                        b.stateTimer = 2f
                        audio.playSfx("SFX_Werewolf_Howl", 0.8f)
                    }

                    "howl" -> {
                        speed = 0f
                        b.stateTimer -= dt
                        if (b.stateTimer <= 0f) {
                            b.state = "charge"
                            b.stateTimer = 0.8f
                        }
                    }

                    else -> {
                        speed *= 2.6f
                        b.stateTimer -= dt
                        if (b.stateTimer <= 0f) {
                            b.state = "walk"
                            b.cooldown = 5f
                        }
                    }
                }
            }

            "mummy" -> {
                if (b.state == "walk") {
                    if (b.cooldown <= 0f) {
                        b.state = "spin"
                        b.stateTimer = 3.5f
                        b.spinDirDeg = rnd(0f, 360f)
                        audio.playSfx("SFX_Mummy_Spin", 0.6f)
                    }
                } else {
                    speed *= 1.5f
                    b.stateTimer -= dt
                    if (Random.nextFloat() < dt) b.spinDirDeg = rnd(0f, 360f)
                    if (b.stateTimer <= 0f) {
                        b.state = "walk"
                        b.cooldown = 7f
                    }
                }
            }

            "zombie" -> {
                if (b.state == "walk") {
                    if (b.cooldown <= 0f) {
                        b.state = "throw"
                        b.stateTimer = 0.5f
                        b.cooldown = 4f
                        val ang = angleFromVector(dx, dy)
                        val (vx, vy) = vectorFromAngle(ang)
                        enemyBullets.add(
                            EnemyBulletEntity(
                                spriteKey = "GrBulletLipstick",
                                x = b.x,
                                y = b.y - 40f,
                                vx = vx * 260f,
                                vy = vy * 260f,
                                damage = 150f,
                                life = 3f
                            )
                        )
                        audio.playSfx("SFX_Zombie_Lipstick_Throw", 0.6f)
                    }
                } else {
                    speed = 0f
                    b.stateTimer -= dt
                    if (b.stateTimer <= 0f) b.state = "walk"
                }
            }

            "frankie" -> {
                speed = 0f
                if (b.cooldown <= 0f) {
                    b.state = "attack"
                    b.stateTimer = 2f
                    b.cooldown = 6.7f
                    audio.playSfx("SFX_Frankie_Fire_Bolts", 0.7f)
                    for (i in 0 until 12) {
                        val ang = i * 30f + if (survivalRound > 0) 15f else 0f
                        val (vx, vy) = vectorFromAngle(ang)
                        enemyBullets.add(
                            EnemyBulletEntity(
                                spriteKey = "GrBulletBolt",
                                x = b.x,
                                y = b.y - 60f,
                                vx = vx * 220f,
                                vy = vy * 220f,
                                damage = 150f,
                                life = 4f
                            )
                        )
                    }
                }
                if (b.state == "attack") {
                    b.stateTimer -= dt
                    if (b.stateTimer <= 0f) b.state = "walk"
                }
            }

            "ghost" -> {
                val wp = GameData.ghostWaypoints[b.ghostWaypointIndex % GameData.ghostWaypoints.size]
                val tx = min(wp.first, worldWidth - 30f)
                val ty = min(wp.second, worldHeight - 30f)
                val ddx = tx - b.x
                val ddy = ty - b.y
                val dd = hypot(ddx, ddy)
                if (dd < 10f) {
                    b.ghostWaypointIndex = Random.nextInt(GameData.ghostWaypoints.size)
                    if (Random.nextFloat() < 0.4f) {
                        b.x = rnd(60f, worldWidth - 60f)
                        b.y = rnd(60f, worldHeight - 60f)
                        audio.playSfx("SFX_Ghost_Teleport", 0.5f)
                    }
                } else {
                    b.x += (ddx / dd) * speed * dt
                    b.y += (ddy / dd) * speed * dt
                }
                if (b.cooldown <= 0f) {
                    b.cooldown = 1f
                    val ang = angleFromVector(dx, dy)
                    val (vx, vy) = vectorFromAngle(ang)
                    enemyBullets.add(
                        EnemyBulletEntity(
                            spriteKey = "GrBulletLipstick",
                            x = b.x,
                            y = b.y - 40f,
                            vx = vx * 240f,
                            vy = vy * 240f,
                            damage = 90f,
                            life = 3f
                        )
                    )
                    audio.playSfx("SFX_Ghost_Laugh_${Random.nextInt(1, 5)}", 0.3f)
                }
                b.angleDeg = angleFromVector(ddx, ddy)
                return
            }
        }

        val angle = angleFromVector(dx, dy)
        val (mvx, mvy) = if (b.state == "spin") {
            vectorFromAngle(b.spinDirDeg)
        } else {
            (dx / dist) to (dy / dist)
        }
        if (speed > 0f) {
            b.x = (b.x + mvx * speed * dt).coerceIn(40f, worldWidth - 40f)
            b.y = (b.y + mvy * speed * dt).coerceIn(40f, worldHeight - 40f)
            slideBoss(b)
        }
        b.angleDeg = angle
    }

    private fun applyAoe(x: Float, y: Float, radius: Float, damage: Float) {
        for (e in enemies) {
            if (!e.dead && hypot(e.x - x, e.y - y) < radius + e.archetype.radius) {
                if (isAuthoritativeWorld) {
                    hurtEnemy(e, damage)
                } else {
                    e.flashTimer = 0.06f
                    callbacks.onGuestDamageEnemy(e.id, damage)
                }
            }
        }
        val b = boss
        if (b != null && !b.dead && hypot(b.x - x, b.y - y) < radius + b.archetype.radius) {
            if (isAuthoritativeWorld) {
                hurtBoss(damage)
            } else {
                b.flashTimer = 0.05f
                callbacks.onGuestDamageBoss(damage)
            }
        }
    }

    private fun hurtEnemy(e: EnemyEntity, damage: Float) {
        if (e.dead) return
        e.hp -= damage
        e.flashTimer = 0.06f
        if (e.hp <= 0f) {
            e.dead = true
            val c = e.archetype.coinReward
            score += c * 10
            earnedCoins += c
            callbacks.onCoinsEarned(c)
            effects.add(FxEntity("ENEMY_DEATH", "SPLAT_1", e.x, e.y))
            audio.playSfx("SFX_Splat", 0.35f, 55L)
            val count = min(6, ceil(c / 3f).toInt())
            val perCoin = max(1, (c.toFloat() / count).toInt())
            repeat(count) {
                coins.add(CoinEntity(e.x + rnd(-18f, 18f), e.y + rnd(-18f, 18f), perCoin, rnd(0f, 1f)))
            }
        }
    }

    private fun hurtBoss(damage: Float) {
        val b = boss ?: return
        if (b.dead) return
        b.hp -= damage
        b.flashTimer = 0.05f
        if (b.hp <= 0f) {
            b.dead = true
            val c = b.archetype.coinReward
            score += c * 10
            earnedCoins += c
            callbacks.onCoinsEarned(c)
            repeat(14) {
                coins.add(CoinEntity(b.x + rnd(-50f, 50f), b.y + rnd(-50f, 50f), c / 14, rnd(0f, 1f)))
            }
            effects.add(FxEntity("MAGIC_EXPLODE", "EXPLODE_1", b.x, b.y))
            audio.playSfx("SFX_Ghost_Explosion", 0.65f)
            audio.vibrate(HapticStrength.HEAVY)
            triggerShake(0.45f, 14f)
            boss = null
            if (!isSurvival) {
                phase = GamePhase.DONE
                winDelayTimer = 1.8f
            } else {
                phase = GamePhase.WAVE
                bossSurvivalTimer = 90f
            }
        }
    }

    private fun damagePlayer(amount: Float) {
        if (player.dead || player.invulnTimer > 0f) return
        player.hp -= amount
        damageVignette = min(1f, damageVignette + 0.35f)
        if (player.hurtSfxTimer <= 0f) {
            audio.playSfx("SFX_Grunt_${Random.nextInt(1, 3)}", 0.4f)
            audio.vibrate(HapticStrength.MEDIUM)
            triggerShake(0.14f, 5f)
            player.hurtSfxTimer = 0.5f
        }
        if (player.hp <= 0f) {
            player.hp = 0f
            player.dead = true
            player.deathAnimTime = 0f
            cancelActiveAttackState()
            lives--
            audio.playSfx("SFX_Splat", 0.55f)
            audio.vibrate(HapticStrength.HEAVY)
            triggerShake(0.35f, 11f)
            if (lives <= 0) {
                loseDelayTimer = 1.6f
            } else {
                respawnTimer = 1.8f
            }
        }
    }

    private fun findSpawnPos(): Pair<Float, Float> {
        val minClear = max(viewportWidth, viewportHeight) * 0.62f
        repeat(30) {
            val x = rnd(30f, worldWidth - 30f)
            val y = rnd(30f, worldHeight - 30f)
            if (hypot(x - player.x, y - player.y) > minClear && hitScenery(x, y, 14f) == null) {
                return x to y
            }
        }
        return rnd(30f, worldWidth - 30f) to rnd(30f, worldHeight - 30f)
    }

    private fun hitScenery(x: Float, y: Float, r: Float): StageScenery? {
        for (i in 0 until scenery.size) {
            val s = scenery[i].def
            if (x > s.x - s.hitW / 2f - r &&
                x < s.x + s.hitW / 2f + r &&
                y > s.y - s.hitH / 2f - r &&
                y < s.y + s.hitH / 2f + r
            ) {
                return scenery[i]
            }
        }
        return null
    }

    private fun slidePlayer(r: Float) {
        val hit = hitScenery(player.x, player.y, r)?.def ?: return
        val dx = player.x - hit.x
        val dy = player.y - hit.y
        val px = hit.hitW / 2f + r - abs(dx)
        val py = hit.hitH / 2f + r - abs(dy)
        if (px < py) {
            player.x += (if (dx == 0f) 1f else sign(dx)) * px
        } else {
            player.y += (if (dy == 0f) 1f else sign(dy)) * py
        }
    }

    private fun slideEnemy(e: EnemyEntity) {
        val r = e.archetype.radius
        val hit = hitScenery(e.x, e.y, r)?.def ?: return
        val dx = e.x - hit.x
        val dy = e.y - hit.y
        val px = hit.hitW / 2f + r - abs(dx)
        val py = hit.hitH / 2f + r - abs(dy)
        if (px < py) {
            e.x += (if (dx == 0f) 1f else sign(dx)) * px
        } else {
            e.y += (if (dy == 0f) 1f else sign(dy)) * py
        }
    }

    private fun slideBoss(b: BossEntity) {
        val r = b.archetype.radius
        val hit = hitScenery(b.x, b.y, r)?.def ?: return
        val dx = b.x - hit.x
        val dy = b.y - hit.y
        val px = hit.hitW / 2f + r - abs(dx)
        val py = hit.hitH / 2f + r - abs(dy)
        if (px < py) {
            b.x += (if (dx == 0f) 1f else sign(dx)) * px
        } else {
            b.y += (if (dy == 0f) 1f else sign(dy)) * py
        }
    }

    private fun updateCamera() {
        val halfW = viewportWidth / 2f
        val halfH = viewportHeight / 2f
        cameraX = if (worldWidth <= viewportWidth) {
            worldWidth / 2f
        } else {
            player.x.coerceIn(halfW, worldWidth - halfW)
        }
        cameraY = if (worldHeight <= viewportHeight) {
            worldHeight / 2f
        } else {
            (player.y - 20f).coerceIn(halfH, worldHeight - halfH)
        }
    }

    private fun showBanner(text: String) {
        bannerText = text
        bannerTimer = 3f
    }

    private fun triggerShake(duration: Float, intensity: Float) {
        shakeTimer = max(shakeTimer, duration)
        shakeIntensity = max(shakeIntensity, intensity)
    }

    private fun maxGuitarAmmo(): Int = if (profile.gtLevel > 1) 150 else 75
    private fun maxVinylAmmo(): Int = when (profile.viLevel) {
        1 -> 5
        2 -> 10
        3 -> 15
        else -> 0
    }

    private fun maxWaterBombAmmo(): Int = when (profile.wbLevel) {
        1 -> 3
        2, 3 -> 5
        else -> 0
    }

    fun buildHudSnapshot(): HudSnapshot {
        if (!isActive) return HudSnapshot(coins = profile.coins)
        val guitarMax = if (profile.gtLevel > 1) 1.5f else 0.75f
        val weaponLabels = listOf(
            "INF",
            if (profile.isWeaponUnlocked(2)) "${ceil(player.ammoGuitar / guitarMax).toInt().coerceIn(0, 100)}%" else "LOCK",
            if (profile.isWeaponUnlocked(3)) "${player.ammoVinyl}" else "LOCK",
            if (profile.isWeaponUnlocked(4)) "${player.ammoWaterBomb}" else "LOCK",
            if (profile.isWeaponUnlocked(5)) "${player.ammoTeddy}" else "LOCK"
        )
        val prefix = if (isMultiplayer) "2P " else ""
        val stageLabel = if (isSurvival) {
            "${prefix}SURVIVAL • WAVE ${max(1, survivalRound)}"
        } else {
            "${prefix}STAGE ${levelIndex + 1} • WAVE ${waveIndex + 1}"
        }
        val b = boss
        return HudSnapshot(
            hpFraction = (player.hp / player.maxHp).coerceIn(0f, 1f),
            hpCurrent = player.hp.toInt().coerceAtLeast(0),
            hpMax = player.maxHp.toInt(),
            stageLabel = stageLabel,
            coins = profile.coins,
            score = score,
            lives = lives.coerceAtLeast(0),
            activeWeapon = player.weapon,
            weaponLabels = weaponLabels,
            weaponUnlocked = (1..5).map { profile.isWeaponUnlocked(it) },
            bossVisible = b != null && !b.dead,
            bossName = b?.archetype?.displayName?.uppercase() ?: "",
            bossHpFraction = if (b != null && b.maxHp > 0f) (b.hp / b.maxHp).coerceIn(0f, 1f) else 0f,
            bannerText = bannerText,
            shopCountdownSec = ceil(shopTimer).toInt().coerceAtLeast(0),
            damageVignetteAlpha = damageVignette,
            isMultiplayer = isMultiplayer,
            partnerConnected = isMultiplayer && remotePlayer.connected,
            partnerName = remotePlayer.name,
            partnerHpFraction = (remotePlayer.hp / remotePlayer.maxHp).coerceIn(0f, 1f),
            mpStatusBanner = mpStatusBanner
        )
    }

    private fun angleFromVector(dx: Float, dy: Float): Float =
        (atan2(dx.toDouble(), -dy.toDouble()) * 180.0 / PI).toFloat()

    private fun vectorFromAngle(deg: Float): Pair<Float, Float> {
        val rad = deg * PI / 180.0
        return sin(rad).toFloat() to (-cos(rad)).toFloat()
    }

    private fun rnd(min: Float, max: Float): Float =
        min + Random.nextFloat() * (max - min)
}
