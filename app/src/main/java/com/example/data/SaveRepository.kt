package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.zampDataStore: DataStore<Preferences> by preferencesDataStore(name = "zamp_save_v1")

data class SaveProfile(
    val coins: Int = 0,
    val feLevel: Int = 1,
    val gtLevel: Int = 1,
    val viLevel: Int = 1,
    val wbLevel: Int = 0,
    val tbLevel: Int = 0,
    val hpLevel: Int = 0,
    val completedLevels: Int = 0,
    val bestSurvivalScore: Int = 0,
    val soundEnabled: Boolean = true,
    val musicVolume: Float = 0.55f,
    val sfxVolume: Float = 0.85f,
    val hapticsEnabled: Boolean = true,
    val playerName: String = "Survivor",
    val relayServerUrl: String = ""
) {
    fun upgradeLevel(key: String): Int = when (key) {
        "fe" -> feLevel
        "gt" -> gtLevel
        "vi" -> viLevel
        "wb" -> wbLevel
        "tb" -> tbLevel
        "hp" -> hpLevel
        else -> 0
    }

    fun isWeaponUnlocked(weaponIndex: Int): Boolean = when (weaponIndex) {
        1 -> true
        2 -> gtLevel > 0
        3 -> viLevel > 0
        4 -> wbLevel > 0
        5 -> tbLevel > 0
        else -> false
    }

    fun withUpgrade(key: String, newLevel: Int, newCoins: Int): SaveProfile = when (key) {
        "fe" -> copy(coins = newCoins, feLevel = newLevel)
        "gt" -> copy(coins = newCoins, gtLevel = newLevel)
        "vi" -> copy(coins = newCoins, viLevel = newLevel)
        "wb" -> copy(coins = newCoins, wbLevel = newLevel)
        "tb" -> copy(coins = newCoins, tbLevel = newLevel)
        "hp" -> copy(coins = newCoins, hpLevel = newLevel)
        else -> this
    }
}

class SaveRepository(private val context: Context) {

    private object Keys {
        val COINS = intPreferencesKey("coins")
        val FE = intPreferencesKey("fe")
        val GT = intPreferencesKey("gt")
        val VI = intPreferencesKey("vi")
        val WB = intPreferencesKey("wb")
        val TB = intPreferencesKey("tb")
        val HP = intPreferencesKey("hp")
        val DONE = intPreferencesKey("done")
        val BEST = intPreferencesKey("best")
        val SOUND = booleanPreferencesKey("sound")
        val MUSIC_VOL = floatPreferencesKey("music_vol")
        val SFX_VOL = floatPreferencesKey("sfx_vol")
        val HAPTICS = booleanPreferencesKey("haptics")
        val PLAYER_NAME = stringPreferencesKey("player_name")
        val RELAY_URL = stringPreferencesKey("relay_url")
    }

    val profileFlow: Flow<SaveProfile> = context.zampDataStore.data.map { prefs ->
        SaveProfile(
            coins = prefs[Keys.COINS] ?: 0,
            feLevel = (prefs[Keys.FE] ?: 1).coerceIn(1, 3),
            gtLevel = (prefs[Keys.GT] ?: 1).coerceIn(0, 3),
            viLevel = (prefs[Keys.VI] ?: 1).coerceIn(0, 3),
            wbLevel = (prefs[Keys.WB] ?: 0).coerceIn(0, 3),
            tbLevel = (prefs[Keys.TB] ?: 0).coerceIn(0, 3),
            hpLevel = (prefs[Keys.HP] ?: 0).coerceIn(0, 3),
            completedLevels = (prefs[Keys.DONE] ?: 0).coerceIn(0, 5),
            bestSurvivalScore = prefs[Keys.BEST] ?: 0,
            soundEnabled = prefs[Keys.SOUND] ?: true,
            musicVolume = (prefs[Keys.MUSIC_VOL] ?: 0.55f).coerceIn(0f, 1f),
            sfxVolume = (prefs[Keys.SFX_VOL] ?: 0.85f).coerceIn(0f, 1f),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            playerName = (prefs[Keys.PLAYER_NAME] ?: "Survivor").ifBlank { "Survivor" },
            relayServerUrl = prefs[Keys.RELAY_URL] ?: ""
        )
    }

    suspend fun loadCurrent(): SaveProfile = profileFlow.first()

    suspend fun save(profile: SaveProfile) {
        context.zampDataStore.edit { prefs ->
            prefs[Keys.COINS] = profile.coins
            prefs[Keys.FE] = profile.feLevel
            prefs[Keys.GT] = profile.gtLevel
            prefs[Keys.VI] = profile.viLevel
            prefs[Keys.WB] = profile.wbLevel
            prefs[Keys.TB] = profile.tbLevel
            prefs[Keys.HP] = profile.hpLevel
            prefs[Keys.DONE] = profile.completedLevels
            prefs[Keys.BEST] = profile.bestSurvivalScore
            prefs[Keys.SOUND] = profile.soundEnabled
            prefs[Keys.MUSIC_VOL] = profile.musicVolume.coerceIn(0f, 1f)
            prefs[Keys.SFX_VOL] = profile.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.HAPTICS] = profile.hapticsEnabled
            prefs[Keys.PLAYER_NAME] = profile.playerName.take(18).ifBlank { "Survivor" }
            prefs[Keys.RELAY_URL] = profile.relayServerUrl.trim()
        }
    }
}
