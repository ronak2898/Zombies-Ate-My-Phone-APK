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
    var worldWidth: Float = 1982f
        private set
    var worldHeight: Float = 979f
        private set
    var elapsedTime: Float = 0f
        private set

    lateinit var player: PlayerEntity
        private set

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

    private var fireCooldown: Float = 0f
    var throwAnimTimer: Float = 0f
        private set
    var fireAnimTimer: Float = 0f
        private set
    var isGuitarSpinning: Boolean = false
        private set
    private var guitarTickAccum: Float = 0f
    private var guitarSfxTimer: Float = 0f
    private var foamSfxCounter: Int = 0

    private var bannerText: String = ""
    private var bannerTimer: Float = 0f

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

    // Live touch stick inputs
    @Volatile
    var moveStick: StickInput = StickInput()

    @Volatile
    var aimStick: StickInput = StickInput()

    private var profile: SaveProfile = SaveProfile()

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

    fun startGame(levelIdx: Int, survival: Boolean, saveProfile: SaveProfile) {
        profile = saveProfile
        levelIndex = levelIdx.coerceIn(0, 4)
        isSurvival = survival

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
        fireCooldown = 0f
        throwAnimTimer = 0f
        fireAnimTimer = 0f
        isGuitarSpinning = false
        guitarTickAccum = 0f
        guitarSfxTimer = 0f
        foamSfxCounter = 0
        bannerText = ""
        bannerTimer = 0f
        respawnTimer = -1f
        winDelayTimer = -1f
        loseDelayTimer = -1f
        shakeTimer = 0f
        shakeIntensity = 0f
        damageVignette = 0f
        moveStick = StickInput()
        aimStick = StickInput()

        val maxHp = GameData.hpMaxTiers[profile.hpLevel.coerceIn(0, 3)].toFloat()
        player = PlayerEntity(
            x = worldWidth / 2f,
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
        cameraX = player.x
        cameraY = player.y - 20f
        isActive = true

        audio.playMusic("MUSIC_In_Game")
        startNextWave()
    }

    fun stopGame() {
        isActive = false
        moveStick = StickInput()
        aimStick = StickInput()
    }

    fun selectWeapon(weaponIndex: Int) {
        if (!isActive || !profile.isWeaponUnlocked(weaponIndex)) return
        if (player.weapon != weaponIndex) {
            player.weapon = weaponIndex
            audio.playSfx("SFX_Button_Click", 0.35f)
            audio.vibrate(HapticStrength.LIGHT)
        }
    }

    fun finishMidWaveShop() {
        if (!isActive || phase != GamePhase.SHOP) return
        player.maxHp = GameData.hpMaxTiers[profile.hpLevel.coerceIn(0, 3)].toFloat()
        player.hp = player.maxHp
        player.ammoGuitar = maxGuitarAmmo()
        player.ammoVinyl = maxVinylAmmo()
        player.ammoWaterBomb = maxWaterBombAmmo()
        player.ammoTeddy = 1
        audio.playMusic("MUSIC_In_Game")
        startNextWave()
        callbacks.onExitMidWaveShop()
    }

    fun step(rawDt: Float, allowCombat: Boolean) {
        if (!isActive) return
        val dt = rawDt.coerceIn(0f, 0.05f)
        elapsedTime += dt
        player.animTime += dt
        if (player.hurtSfxTimer > 0f) player.hurtSfxTimer -= dt
        if (player.invulnTimer > 0f) player.invulnTimer -= dt
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerText = ""
        }
        if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)
        if (damageVignette > 0f) damageVignette = max(0f, damageVignette - dt * 2.2f)

        // Deferred win/lose/respawn timers managed inside simulation loop
        if (winDelayTimer > 0f) {
            winDelayTimer -= dt
            if (winDelayTimer <= 0f) {
                callbacks.onStoryWin(levelIndex, score, earnedCoins)
                return
            }
        }
        if (loseDelayTimer > 0f) {
            loseDelayTimer -= dt
            if (loseDelayTimer <= 0f) {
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
            shopTimer -= dt
            if (shopTimer <= 0f) {
                finishMidWaveShop()
            }
            updateCamera()
            return
        }

        if (!allowCombat) {
            updateCamera()
            return
        }

        // 1. Player movement & aiming
        var mx = moveStick.x
        var my = moveStick.y
        val ml = hypot(mx, my)
        if (ml > 1f) {
            mx /= ml
            my /= ml
        }

        val aim = aimStick
        val fireNow = aim.active
        val aimDist = if (aim.active) hypot(aim.x, aim.y) * 300f else 220f
        if (aim.active) {
            player.angleDeg = angleFromVector(aim.x, aim.y)
        } else if (ml > 0.1f) {
            player.angleDeg = angleFromVector(mx, my)
        }

        if (!player.dead) {
            player.moving = ml > 0.1f
            player.x = (player.x + mx * 170f * dt).coerceIn(14f, worldWidth - 14f)
            player.y = (player.y + my * 170f * dt).coerceIn(14f, worldHeight - 14f)
            slidePlayer(10f)
            handleWeaponFire(dt, fireNow, aimDist)
        } else {
            isGuitarSpinning = false
        }
        if (throwAnimTimer > 0f) throwAnimTimer -= dt
        if (fireAnimTimer > 0f) fireAnimTimer -= dt

        // 2. Wave progression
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

        // 4. Enemies update & touch damage
        var touchDamageRate = 0f
        for (i in 0 until enemies.size) {
            val e = enemies[i]
            if (e.dead) continue
            e.animTime += dt
            if (e.flashTimer > 0f) e.flashTimer -= dt
            if (e.slowTimer > 0f) e.slowTimer -= dt

            val dx = player.x - e.x
            val dy = player.y - e.y
            val dist = hypot(dx, dy).coerceAtLeast(0.001f)
            val speed = e.archetype.speed * if (e.slowTimer > 0f) 0.5f else 1f
            if (!player.dead && dist > 6f) {
                e.x += (dx / dist) * speed * dt
                e.y += (dy / dist) * speed * dt
                e.angleDeg = angleFromVector(dx, dy)
            }
            slideEnemy(e)
            if (!player.dead && dist < e.archetype.radius + 12f) {
                touchDamageRate += e.archetype.touchDamage
            }
            if (Random.nextFloat() < dt * 0.05f && dist < 500f) {
                val ambient = when (e.archetype.code) {
                    'W' -> "SFX_Werewolf_Grunt_1"
                    'M' -> "SFX_Mummy_Moan_1"
                    else -> "SFX_Zombie_Laugh_1"
                }
                audio.playSfx(ambient, 0.15f, 400L)
            }
        }

        // Soft separation between enemies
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

        // 5. Boss update & touch damage
        val currentBoss = boss
        if (currentBoss != null && !currentBoss.dead) {
            stepBoss(currentBoss, dt)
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
                audio.playSfx("SFX_Collect_Coin", 0.3f, 55L)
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

    private fun handleWeaponFire(dt: Float, fireNow: Boolean, aimDist: Float) {
        fireCooldown -= dt
        val w = player.weapon

        if (w == 2) {
            val active = player.ammoGuitar > 0 && fireNow
            isGuitarSpinning = active
            if (active) {
                guitarTickAccum -= dt
                val dmg = if (profile.gtLevel > 2) 30f else 20f
                while (guitarTickAccum <= 0f) {
                    guitarTickAccum += 1f / 30f
                    player.ammoGuitar--
                    applyAoe(player.x, player.y, 50f, dmg)
                    if (player.ammoGuitar <= 0) break
                }
                if (guitarSfxTimer <= 0f) {
                    audio.playSfx("SFX_Weapon_Guitar_Spin", 0.4f)
                    guitarSfxTimer = 0.5f
                }
                guitarSfxTimer -= dt
            }
            return
        }

        isGuitarSpinning = false
        if (!fireNow || fireCooldown > 0f) return

        val (vx, vy) = vectorFromAngle(player.angleDeg)
        when (w) {
            1 -> {
                fireCooldown = 0.11f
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
                fireAnimTimer = 0.25f
                foamSfxCounter--
                if (foamSfxCounter <= 0) {
                    audio.playSfx("SFX_FireExtinguisher", 0.3f)
                    foamSfxCounter = 6
                }
            }

            3 -> if (player.ammoVinyl > 0) {
                fireCooldown = 1f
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
                audio.playSfx("SFX_Weapon_Vinyl_Throw", 0.5f)
                audio.vibrate(HapticStrength.MEDIUM)
                throwAnimTimer = 0.35f
            } else {
                fireCooldown = 0.3f
            }

            4 -> if (player.ammoWaterBomb > 0) {
                fireCooldown = 0.7f
                player.ammoWaterBomb--
                val range = if (profile.wbLevel > 2) 250f else 200f
                val dist = min(range, aimDist.coerceAtLeast(80f))
                val radius = if (profile.wbLevel > 2) 100f else 70f
                playerBullets.add(
                    PlayerBulletEntity(
                        spriteKey = "GrBulletWaterBomb",
                        x = player.x,
                        y = player.y,
                        isLob = true,
                        startX = player.x,
                        startY = player.y,
                        targetX = (player.x + vx * dist).coerceIn(20f, worldWidth - 20f),
                        targetY = (player.y + vy * dist).coerceIn(20f, worldHeight - 20f),
                        blastRadius = radius
                    )
                )
                audio.playSfx("SFX_Weapon_Throw", 0.5f)
                audio.vibrate(HapticStrength.MEDIUM)
                throwAnimTimer = 0.35f
            } else {
                fireCooldown = 0.3f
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
                audio.playSfx("SFX_Weapon_Teddy", 0.5f)
                audio.vibrate(HapticStrength.MEDIUM)
                throwAnimTimer = 0.3f
            } else {
                fireCooldown = 0.3f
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
                    applyAoe(b.targetX, b.targetY, b.blastRadius, 250f)
                    effects.add(FxEntity("WATER_EXPLODE", "EXPLODE_1", b.targetX, b.targetY))
                    audio.playSfx("SFX_Water_Bomb_Explode", 0.5f)
                    audio.vibrate(HapticStrength.MEDIUM)
                    triggerShake(0.18f, 6f)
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
                    applyAoe(b.x, b.y, b.blastRadius, 250f)
                    effects.add(FxEntity("BOMB_EXPLODE", "EXPLODE_1", b.x, b.y))
                    audio.playSfx("SFX_Weapon_Teddy_Explode", 0.7f)
                    audio.vibrate(HapticStrength.HEAVY)
                    triggerShake(0.32f, 12f)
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
                    hurtEnemy(e, b.damage)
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
                    hurtBoss(b.damage)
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
        phase = GamePhase.SHOP
        shopTimer = 10f
        moveStick = StickInput()
        aimStick = StickInput()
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

        val dx = player.x - b.x
        val dy = player.y - b.y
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
                hurtEnemy(e, damage)
            }
        }
        val b = boss
        if (b != null && !b.dead && hypot(b.x - x, b.y - y) < radius + b.archetype.radius) {
            hurtBoss(damage)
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
            audio.playSfx("SFX_Splat", 0.35f, 45L)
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
        val stageLabel = if (isSurvival) {
            "SURVIVAL • WAVE $survivalRound"
        } else {
            "STAGE ${levelIndex + 1} • WAVE ${waveIndex + 1}"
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
            damageVignetteAlpha = damageVignette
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
