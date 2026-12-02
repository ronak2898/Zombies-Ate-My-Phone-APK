package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class SpriteSeq(
    val sheetKey: String,
    val count: Int,
    val rate: Float,
    val width: Int,
    val height: Int,
    val flip: Boolean,
    val offsetX: Float,
    val offsetY: Float,
    val playOnce: Boolean
)

data class SceneryDef(
    val name: String,
    val x: Float,
    val y: Float,
    val hitW: Float,
    val hitH: Float,
    val flip: Boolean,
    val spriteKey: String
)

data class StageSize(val width: Float, val height: Float)

class AssetRepository(private val context: Context) {

    private val spriteCache = ConcurrentHashMap<String, Bitmap>()
    private var activeBgKey: String? = null
    private var activeBgBitmap: Bitmap? = null

    val bgSizes = HashMap<Int, StageSize>()
    val characters = HashMap<String, Map<String, SpriteSeq>>()
    val sceneryByLevel = HashMap<Int, List<SceneryDef>>()

    @Volatile
    var isLoaded: Boolean = false
        private set

    private val scnMap = mapOf(
        "BENCH1" to "Sc_bench1",
        "BIN" to "Sc_bin",
        "CAR" to "Sc_car",
        "GUMBALL" to "Sc_gumball",
        "PHOTOBOOTH" to "Sc_photobooth",
        "PLANT1" to "Sc_plant1",
        "PLANT2" to "Sc_plant2",
        "PLANT3" to "Sc_plant3",
        "SIGN1" to "Sc_sign1",
        "SIGN2" to "Sc_sign2",
        "VEND" to "Sc_vend",
        "EDGE1" to "Sc_edge1",
        "EDGE2" to "Sc_edge2",
        "EDGE3" to "Sc_edge3",
        "EDGE4" to "Sc_edge4",
        "EDGE5" to "Sc_edge5",
        "ESCALATOR1" to "Sc_escalator1",
        "TRAILER" to "Sc_trailer",
        "TRAILER2" to "Sc_trailer2",
        "INFORMATION" to "Sc_infomation",
        "CASHMACHINE" to "Sc_cashmachine"
    )

    private val dirKeys = arrayOf(
        "WALK_0", "WALK_45", "WALK_90", "WALK_135",
        "WALK_180", "WALK_225", "WALK_270", "WALK_315"
    )

    suspend fun loadCoreAssets(onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        if (isLoaded) {
            onProgress(1f)
            return@withContext
        }
        parseMetadata()
        val files = context.assets.list("sprites")
            ?.filter { it.endsWith(".webp") && !it.startsWith("BG") }
            ?: emptyList()

        val total = max(1, files.size)
        val decodeOpts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        files.forEachIndexed { idx, fileName ->
            val key = fileName.removeSuffix(".webp")
            try {
                context.assets.open("sprites/$fileName").use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream, null, decodeOpts)
                    if (bmp != null) {
                        spriteCache[key] = bmp
                    }
                }
            } catch (_: Exception) {
                // Skip unreadable asset safely
            }
            if (idx % 6 == 0 || idx == total - 1) {
                onProgress((idx + 1).toFloat() / total.toFloat())
            }
        }
        isLoaded = true
    }

    private fun parseMetadata() {
        val jsonText = context.assets.open("game_data.json").bufferedReader().use { it.readText() }
        val root = JSONObject(jsonText)

        val bgObj = root.getJSONObject("bgSizes")
        for (i in 1..5) {
            val arr = bgObj.getJSONArray("BGsize$i")
            bgSizes[i] = StageSize(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat())
        }

        val chObj = root.getJSONObject("CH")
        val chKeys = chObj.keys()
        while (chKeys.hasNext()) {
            val chName = chKeys.next()
            val seqObj = chObj.getJSONObject(chName)
            val seqMap = HashMap<String, SpriteSeq>()
            val seqKeys = seqObj.keys()
            while (seqKeys.hasNext()) {
                val seqName = seqKeys.next()
                val arr = seqObj.getJSONArray(seqName)
                seqMap[seqName] = SpriteSeq(
                    sheetKey = arr.getString(0),
                    count = arr.getInt(1),
                    rate = arr.getDouble(2).toFloat(),
                    width = arr.getInt(3),
                    height = arr.getInt(4),
                    flip = arr.getBoolean(5),
                    offsetX = arr.getDouble(6).toFloat(),
                    offsetY = arr.getDouble(7).toFloat(),
                    playOnce = arr.getBoolean(8)
                )
            }
            characters[chName] = seqMap
        }

        val scObj = root.getJSONObject("SC")
        for (i in 1..5) {
            val list = ArrayList<SceneryDef>()
            if (scObj.has(i.toString())) {
                val arr = scObj.getJSONArray(i.toString())
                for (j in 0 until arr.length()) {
                    val item = arr.getJSONArray(j)
                    val rawName = item.getString(0)
                    val isFlip = rawName.contains("FLIP")
                    val base = rawName.replace("FLIP", "")
                    val spriteKey = scnMap[base] ?: continue
                    list.add(
                        SceneryDef(
                            name = rawName,
                            x = item.getDouble(1).toFloat(),
                            y = item.getDouble(2).toFloat(),
                            hitW = max(item.getDouble(3).toFloat(), 10f),
                            hitH = max(item.getDouble(4).toFloat(), 10f),
                            flip = isFlip,
                            spriteKey = spriteKey
                        )
                    )
                }
            }
            sceneryByLevel[i] = list
        }
    }

    suspend fun loadStageBackground(levelOneBased: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "BG$levelOneBased"
        if (activeBgKey == key && activeBgBitmap != null && activeBgBitmap?.isRecycled == false) {
            return@withContext activeBgBitmap
        }
        val oldBg = activeBgBitmap
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val loaded = try {
            context.assets.open("sprites/$key.webp").use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
        activeBgKey = key
        activeBgBitmap = loaded
        if (oldBg != null && oldBg != loaded && !oldBg.isRecycled) {
            oldBg.recycle()
        }
        loaded
    }

    fun getActiveBackground(): Bitmap? {
        val bmp = activeBgBitmap
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun getSprite(key: String): Bitmap? = spriteCache[key]

    fun getSequence(characterName: String, seqName: String?, angleDeg: Float): SpriteSeq? {
        val map = characters[characterName] ?: return null
        if (seqName != null) {
            return map[seqName] ?: map["WALK_0"]
        }
        val normalized = ((angleDeg % 360f) + 360f) % 360f
        val idx = (normalized / 45f).roundToInt() % 8
        return map[dirKeys[idx]] ?: map["WALK_0"]
    }

    fun computeFrameGrid(bitmap: Bitmap, seq: SpriteSeq, animTime: Float): FrameRect {
        val cols = max(1, floor(bitmap.width.toDouble() / seq.width + 0.01).toInt())
        val rows = max(1, (bitmap.height.toDouble() / seq.height).roundToInt())
        val fw = bitmap.width / cols
        val fh = bitmap.height / rows
        val rawFrame = if (seq.playOnce) {
            floor(animTime * seq.rate).toInt().coerceAtMost(seq.count - 1)
        } else {
            floor(animTime * seq.rate).toInt() % max(1, seq.count)
        }
        val clamped = rawFrame.coerceIn(0, minOf(seq.count - 1, cols * rows - 1).coerceAtLeast(0))
        val col = clamped % cols
        val row = clamped / cols
        return FrameRect(
            left = col * fw,
            top = row * fh,
            right = (col + 1) * fw,
            bottom = (row + 1) * fh
        )
    }

    fun release() {
        activeBgBitmap?.recycle()
        activeBgBitmap = null
        activeBgKey = null
        spriteCache.values.forEach { if (!it.isRecycled) it.recycle() }
        spriteCache.clear()
        isLoaded = false
    }
}

data class FrameRect(val left: Int, val top: Int, val right: Int, val bottom: Int)
