package com.example.ui.game

import android.graphics.Bitmap
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.AssetRepository
import com.example.data.SpriteSeq
import com.example.game.GameEngine
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

private class DrawCmd {
    var bitmap: Bitmap? = null
    var srcL: Int = 0
    var srcT: Int = 0
    var srcR: Int = 0
    var srcB: Int = 0
    var dstL: Float = 0f
    var dstT: Float = 0f
    var dstR: Float = 0f
    var dstB: Float = 0f
    var flipX: Boolean = false
    var flash: Boolean = false
    var rotationDeg: Float = 0f
    var sortY: Float = 0f
}

private class CanvasRenderPool {
    private val pool = ArrayList<DrawCmd>(256)
    val active = ArrayList<DrawCmd>(256)
    var count = 0
        private set

    val srcRect = Rect()
    val dstRect = RectF()
    val normalPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val flashPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = LightingColorFilter(0xFFFF9999.toInt(), 0x00451010)
    }
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55000000
    }
    val bgFillPaint = Paint().apply {
        color = 0xFF120A1F.toInt()
    }
    val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC1E1230.toInt()
    }
    val tagBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF27C47D.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
    }
    val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF5EEFF.toInt()
        textSize = 11.5f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    val hpBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC0A0512.toInt()
    }
    val hpFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF27C47D.toInt()
    }

    fun reset() {
        active.clear()
        count = 0
    }

    fun push(
        bmp: Bitmap,
        srcL: Int,
        srcT: Int,
        srcR: Int,
        srcB: Int,
        dstL: Float,
        dstT: Float,
        dstR: Float,
        dstB: Float,
        flipX: Boolean,
        flash: Boolean,
        rotationDeg: Float,
        sortY: Float
    ) {
        val cmd = if (count < pool.size) {
            pool[count]
        } else {
            DrawCmd().also { pool.add(it) }
        }
        count++
        cmd.bitmap = bmp
        cmd.srcL = srcL
        cmd.srcT = srcT
        cmd.srcR = srcR
        cmd.srcB = srcB
        cmd.dstL = dstL
        cmd.dstT = dstT
        cmd.dstR = dstR
        cmd.dstB = dstB
        cmd.flipX = flipX
        cmd.flash = flash
        cmd.rotationDeg = rotationDeg
        cmd.sortY = sortY
        active.add(cmd)
    }
}

@Composable
fun GameCanvas(
    engine: GameEngine,
    assets: AssetRepository,
    frameTick: Long,
    modifier: Modifier = Modifier
) {
    val renderPool = remember { CanvasRenderPool() }

    Canvas(modifier = modifier.fillMaxSize()) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick

        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 1f || canvasH <= 1f) return@Canvas

        engine.updateViewport(canvasW, canvasH)

        drawIntoCanvas { composeCanvas ->
            val native = composeCanvas.nativeCanvas
            native.drawRect(0f, 0f, canvasW, canvasH, renderPool.bgFillPaint)

            if (!engine.isActive) return@drawIntoCanvas

            val scaleX = canvasW / engine.viewportWidth
            val scaleY = canvasH / engine.viewportHeight

            val shakeX = if (engine.shakeTimer > 0f) {
                (Random.nextFloat() * 2f - 1f) * engine.shakeIntensity
            } else 0f
            val shakeY = if (engine.shakeTimer > 0f) {
                (Random.nextFloat() * 2f - 1f) * engine.shakeIntensity
            } else 0f

            val camLeft = engine.cameraX - engine.viewportWidth / 2f + shakeX
            val camTop = engine.cameraY - engine.viewportHeight / 2f + shakeY

            native.save()
            native.scale(scaleX, scaleY)
            native.translate(-camLeft, -camTop)

            // 1. Stage background
            val bg = assets.getActiveBackground()
            if (bg != null) {
                renderPool.srcRect.set(0, 0, bg.width, bg.height)
                renderPool.dstRect.set(0f, 0f, engine.worldWidth, engine.worldHeight)
                native.drawBitmap(bg, renderPool.srcRect, renderPool.dstRect, renderPool.normalPaint)
            }

            // 2. Collect all Y-sorted sprites
            renderPool.reset()
            val cullMargin = 180f
            val minVisX = camLeft - cullMargin
            val maxVisX = camLeft + engine.viewportWidth + cullMargin
            val minVisY = camTop - cullMargin
            val maxVisY = camTop + engine.viewportHeight + cullMargin

            fun enqueueSeq(
                x: Float,
                y: Float,
                seq: SpriteSeq?,
                animTime: Float,
                flash: Boolean,
                sortY: Float
            ) {
                if (seq == null) return
                val bmp = assets.getSprite(seq.sheetKey) ?: return
                val fr = assets.computeFrameGrid(bmp, seq, animTime)
                val left = x + seq.offsetX
                val top = y + seq.offsetY
                val right = left + seq.width
                val bottom = top + seq.height
                if (right < minVisX || left > maxVisX || bottom < minVisY || top > maxVisY) return
                renderPool.push(
                    bmp = bmp,
                    srcL = fr.left,
                    srcT = fr.top,
                    srcR = fr.right,
                    srcB = fr.bottom,
                    dstL = left,
                    dstT = top,
                    dstR = right,
                    dstB = bottom,
                    flipX = seq.flip,
                    flash = flash,
                    rotationDeg = 0f,
                    sortY = sortY
                )
            }

            fun resolvePlayerChar(
                weapon: Int,
                moving: Boolean,
                attackState: String
            ): Pair<String, Boolean> {
                val set = when (weapon) {
                    1 -> "FIRE"
                    2 -> "GUITAR"
                    3 -> "VINYL"
                    4 -> "WATERBOMB"
                    else -> "BOMB"
                }
                val mvg = if (moving) "WALK" else "IDLE"
                val (primary, isAttackAnim) = when {
                    weapon == 2 && attackState == "GUITAR" -> "PLAYER_GUITAR_ATTACK_$mvg" to true
                    weapon == 1 && attackState == "FIRE" -> "PLAYER_FIRE_SHOOT_$mvg" to true
                    (weapon == 3 || weapon == 4 || weapon == 5) && attackState == "THROW" -> "PLAYER_THROW_$mvg" to true
                    else -> "PLAYER_${set}_$mvg" to false
                }
                val resolved = if (assets.characters.containsKey(primary)) {
                    primary
                } else {
                    "PLAYER_${set}_$mvg"
                }
                return resolved to isAttackAnim
            }

            // Scenery props
            for (i in 0 until engine.scenery.size) {
                val sc = engine.scenery[i]
                val bmp = assets.getSprite(sc.def.spriteKey) ?: continue
                val left = sc.def.x - bmp.width / 2f
                val top = sc.def.y - bmp.height / 2f
                val right = left + bmp.width
                val bottom = top + bmp.height
                if (right < minVisX || left > maxVisX || bottom < minVisY || top > maxVisY) continue
                renderPool.push(
                    bmp = bmp,
                    srcL = 0,
                    srcT = 0,
                    srcR = bmp.width,
                    srcB = bmp.height,
                    dstL = left,
                    dstT = top,
                    dstR = right,
                    dstB = bottom,
                    flipX = sc.def.flip,
                    flash = false,
                    rotationDeg = 0f,
                    sortY = sc.def.y
                )
            }

            // Local Player (using dedicated attackAnimTime during attacks so animations start cleanly at frame 0)
            val p = engine.player
            if (p.dead) {
                val deathSeq = assets.getSequence("ENEMY_DEATH", "SPLAT_1", 0f)
                enqueueSeq(p.x, p.y, deathSeq, p.deathAnimTime, false, p.y)
            } else {
                val blinkVisible = p.invulnTimer <= 0f || (floor(p.animTime * 12f).toInt() % 2 == 0)
                if (blinkVisible) {
                    val (resolvedName, useAttackClock) = resolvePlayerChar(
                        weapon = p.weapon,
                        moving = p.moving,
                        attackState = engine.currentAttackStateName()
                    )
                    val seq = assets.getSequence(resolvedName, null, p.angleDeg)
                    val clock = if (useAttackClock) engine.attackAnimTime else p.animTime
                    enqueueSeq(p.x, p.y, seq, clock, false, p.y)
                }
            }

            // Remote Co-op Partner (Player 2 / Host)
            val rp = engine.remotePlayer
            if (engine.isMultiplayer && rp.connected) {
                if (rp.dead) {
                    val deathSeq = assets.getSequence("ENEMY_DEATH", "SPLAT_1", 0f)
                    enqueueSeq(rp.renderX, rp.renderY, deathSeq, rp.deathAnimTime, false, rp.renderY)
                } else {
                    val blinkVisible = !rp.invuln || (floor(rp.animTime * 12f).toInt() % 2 == 0)
                    if (blinkVisible) {
                        val (resolvedName, useAttackClock) = resolvePlayerChar(
                            weapon = rp.weapon,
                            moving = rp.moving,
                            attackState = rp.attackState
                        )
                        val seq = assets.getSequence(resolvedName, null, rp.angleDeg)
                        val clock = if (useAttackClock) rp.attackAnimTime else rp.animTime
                        enqueueSeq(rp.renderX, rp.renderY, seq, clock, false, rp.renderY)
                    }
                }
            }

            // Enemies
            for (i in 0 until engine.enemies.size) {
                val e = engine.enemies[i]
                if (e.dead) continue
                val seq = assets.getSequence(e.chName, null, e.angleDeg)
                enqueueSeq(e.x, e.y, seq, e.animTime, e.flashTimer > 0f, e.y)
            }

            // Boss
            val b = engine.boss
            if (b != null && !b.dead) {
                val seqOverride = when {
                    b.archetype.key == "frankie" -> if (b.state == "attack") "ATTACK" else "IDLE"
                    b.archetype.key == "mummy" && b.state == "spin" -> "SPIN_ATTACK"
                    b.archetype.key == "wolf" && b.state == "howl" -> if (b.angleDeg > 180f) "HOWL_2" else "HOWL_1"
                    else -> null
                }
                val chName = when {
                    b.archetype.key == "zombie" && b.state == "throw" -> "ZOMBIE_BOSS_THROW"
                    b.archetype.key == "wolf" && b.state == "charge" -> "WEREWOLF_BOSS_FAST"
                    else -> b.archetype.baseCh
                }
                val seq = assets.getSequence(chName, seqOverride, b.angleDeg)
                enqueueSeq(b.x, b.y, seq, b.animTime, b.flashTimer > 0f, b.y)
            }

            // Player bullets (+ ground shadows for lobbed water bombs)
            for (i in 0 until engine.playerBullets.size) {
                val q = engine.playerBullets[i]
                if (q.dead) continue
                val bmp = assets.getSprite(q.spriteKey) ?: continue
                if (q.isLob) {
                    native.drawOval(
                        q.x - 10f,
                        q.y - 4f,
                        q.x + 10f,
                        q.y + 4f,
                        renderPool.shadowPaint
                    )
                }
                val left = q.x - bmp.width / 2f
                val top = when {
                    q.isBomb -> q.y - bmp.height + 10f
                    q.isLob -> q.y - q.zHeight - bmp.height / 2f
                    else -> q.y - bmp.height / 2f - 30f
                }
                val sortY = if (q.isLob) q.y + 500f else q.y
                val rot = if (q.spriteKey == "GrBulletVinyl") (engine.elapsedTime * 720f) % 360f else 0f
                renderPool.push(
                    bmp = bmp,
                    srcL = 0,
                    srcT = 0,
                    srcR = bmp.width,
                    srcB = bmp.height,
                    dstL = left,
                    dstT = top,
                    dstR = left + bmp.width,
                    dstB = top + bmp.height,
                    flipX = false,
                    flash = false,
                    rotationDeg = rot,
                    sortY = sortY
                )
            }

            // Enemy bullets
            for (i in 0 until engine.enemyBullets.size) {
                val q = engine.enemyBullets[i]
                if (q.dead) continue
                val bmp = assets.getSprite(q.spriteKey) ?: continue
                val left = q.x - bmp.width / 2f
                val top = q.y - bmp.height / 2f
                renderPool.push(
                    bmp = bmp,
                    srcL = 0,
                    srcT = 0,
                    srcR = bmp.width,
                    srcB = bmp.height,
                    dstL = left,
                    dstT = top,
                    dstR = left + bmp.width,
                    dstB = top + bmp.height,
                    flipX = false,
                    flash = false,
                    rotationDeg = 0f,
                    sortY = q.y
                )
            }

            // Coins
            val coinSeq = assets.getSequence("COLLECTABLE_COIN", "SPIN", 0f)
            for (i in 0 until engine.coins.size) {
                val c = engine.coins[i]
                if (c.dead) continue
                enqueueSeq(c.x, c.y, coinSeq, c.animTime, false, c.y)
            }

            // Weapon crates
            for (i in 0 until engine.crates.size) {
                val c = engine.crates[i]
                if (c.dead) continue
                val bmp = assets.getSprite(c.spriteKey) ?: continue
                val bob = sin(engine.elapsedTime * 3f + c.x) * 3f
                val left = c.x - bmp.width / 2f
                val top = c.y + bob - bmp.height
                renderPool.push(
                    bmp = bmp,
                    srcL = 0,
                    srcT = 0,
                    srcR = bmp.width,
                    srcB = bmp.height,
                    dstL = left,
                    dstT = top,
                    dstR = left + bmp.width,
                    dstB = top + bmp.height,
                    flipX = false,
                    flash = false,
                    rotationDeg = 0f,
                    sortY = c.y
                )
            }

            // Effects (always on top)
            for (i in 0 until engine.effects.size) {
                val fx = engine.effects[i]
                if (fx.dead) continue
                val seq = assets.getSequence(fx.chName, fx.seqName, 0f)
                enqueueSeq(fx.x, fx.y, seq, fx.animTime, false, 100000f + i)
            }

            // 3. Y-sort & flush all draw commands
            renderPool.active.sortBy { it.sortY }
            for (i in 0 until renderPool.active.size) {
                val cmd = renderPool.active[i]
                val bmp = cmd.bitmap ?: continue
                renderPool.srcRect.set(cmd.srcL, cmd.srcT, cmd.srcR, cmd.srcB)
                renderPool.dstRect.set(cmd.dstL, cmd.dstT, cmd.dstR, cmd.dstB)
                val paint = if (cmd.flash) renderPool.flashPaint else renderPool.normalPaint

                if (cmd.flipX || cmd.rotationDeg != 0f) {
                    val cx = (cmd.dstL + cmd.dstR) * 0.5f
                    val cy = (cmd.dstT + cmd.dstB) * 0.5f
                    native.save()
                    if (cmd.rotationDeg != 0f) {
                        native.rotate(cmd.rotationDeg, cx, cy)
                    }
                    if (cmd.flipX) {
                        native.scale(-1f, 1f, cx, cy)
                    }
                    native.drawBitmap(bmp, renderPool.srcRect, renderPool.dstRect, paint)
                    native.restore()
                } else {
                    native.drawBitmap(bmp, renderPool.srcRect, renderPool.dstRect, paint)
                }
            }

            // 4. Floating Co-op Partner Nametag & Health Bar
            if (engine.isMultiplayer && rp.connected && !rp.dead) {
                val label = rp.name.take(14)
                val tagW = (renderPool.tagTextPaint.measureText(label) + 14f).coerceAtLeast(46f)
                val tagX = rp.renderX
                val tagTop = rp.renderY - 94f
                renderPool.dstRect.set(tagX - tagW / 2f, tagTop, tagX + tagW / 2f, tagTop + 16f)
                native.drawRoundRect(renderPool.dstRect, 5f, 5f, renderPool.tagBgPaint)
                native.drawRoundRect(renderPool.dstRect, 5f, 5f, renderPool.tagBorderPaint)
                native.drawText(label, tagX, tagTop + 12f, renderPool.tagTextPaint)

                // Partner mini health bar
                val hpFrac = (rp.hp / rp.maxHp).coerceIn(0f, 1f)
                val barW = 42f
                val barTop = tagTop + 19f
                renderPool.dstRect.set(tagX - barW / 2f, barTop, tagX + barW / 2f, barTop + 5f)
                native.drawRoundRect(renderPool.dstRect, 2.5f, 2.5f, renderPool.hpBgPaint)
                if (hpFrac > 0.01f) {
                    renderPool.dstRect.set(tagX - barW / 2f, barTop, tagX - barW / 2f + barW * hpFrac, barTop + 5f)
                    native.drawRoundRect(renderPool.dstRect, 2.5f, 2.5f, renderPool.hpFillPaint)
                }
            }

            native.restore()
        }
    }
}
