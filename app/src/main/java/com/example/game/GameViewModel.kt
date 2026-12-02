package com.example.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHapticsManager
import com.example.audio.HapticStrength
import com.example.data.AssetRepository
import com.example.data.SaveProfile
import com.example.data.SaveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface UiScreen {
    data object Loading : UiScreen
    data object Menu : UiScreen
    data object Playing : UiScreen
    data object Paused : UiScreen
    data class Shop(val inGame: Boolean) : UiScreen
    data class Victory(
        val levelIndex: Int,
        val score: Int,
        val earnedCoins: Int
    ) : UiScreen

    data class GameOver(
        val levelIndex: Int,
        val isSurvival: Boolean,
        val score: Int,
        val earnedCoins: Int,
        val isNewRecord: Boolean
    ) : UiScreen
}

data class AppUiState(
    val screen: UiScreen = UiScreen.Loading,
    val loadingProgress: Float = 0f,
    val profile: SaveProfile = SaveProfile()
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    val assets = AssetRepository(application)
    private val saveRepo = SaveRepository(application)
    val audio = AudioHapticsManager(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    private var unsavedCoinsCounter = 0

    private val callbacks: EngineCallbacks = object : EngineCallbacks {
        override fun onCoinsEarned(delta: Int) {
            if (delta <= 0) return
            val updated = _uiState.value.profile.let { it.copy(coins = it.coins + delta) }
            _uiState.update { it.copy(profile = updated) }
            engine.syncProfile(updated)
            unsavedCoinsCounter += delta
            if (unsavedCoinsCounter >= 15) {
                unsavedCoinsCounter = 0
                persistProfile(updated)
            }
        }

        override fun onEnterMidWaveShop() {
            persistProfile(_uiState.value.profile)
            _uiState.update { it.copy(screen = UiScreen.Shop(inGame = true)) }
        }

        override fun onExitMidWaveShop() {
            _uiState.update { it.copy(screen = UiScreen.Playing) }
        }

        override fun onStoryWin(levelIndex: Int, score: Int, earnedCoins: Int) {
            val current = _uiState.value.profile
            val updated = current.copy(
                completedLevels = maxOf(current.completedLevels, levelIndex + 1).coerceAtMost(5)
            )
            _uiState.update {
                it.copy(
                    profile = updated,
                    screen = UiScreen.Victory(
                        levelIndex = levelIndex,
                        score = score,
                        earnedCoins = earnedCoins
                    )
                )
            }
            persistProfile(updated)
            audio.playMusic("MUSIC_Game_Over_Success")
        }

        override fun onGameOver(levelIndex: Int, isSurvival: Boolean, score: Int, earnedCoins: Int) {
            val current = _uiState.value.profile
            val isNewRecord = isSurvival && score > current.bestSurvivalScore
            val updated = if (isNewRecord) {
                current.copy(bestSurvivalScore = score)
            } else {
                current
            }
            _uiState.update {
                it.copy(
                    profile = updated,
                    screen = UiScreen.GameOver(
                        levelIndex = levelIndex,
                        isSurvival = isSurvival,
                        score = score,
                        earnedCoins = earnedCoins,
                        isNewRecord = isNewRecord
                    )
                )
            }
            persistProfile(updated)
            audio.playMusic("MUSIC_Game_Over_Fail")
        }
    }

    val engine: GameEngine = GameEngine(assets, audio, callbacks)

    init {
        initializeApp()
    }

    private fun initializeApp() {
        viewModelScope.launch {
            val loadedProfile = saveRepo.loadCurrent()
            audio.soundEnabled = loadedProfile.soundEnabled
            audio.hapticsEnabled = loadedProfile.hapticsEnabled
            _uiState.update { it.copy(profile = loadedProfile) }

            launch(Dispatchers.IO) {
                audio.preloadSfx()
            }

            assets.loadCoreAssets { progress ->
                _uiState.update { it.copy(loadingProgress = progress) }
            }

            _uiState.update { it.copy(loadingProgress = 1f, screen = UiScreen.Menu) }
            audio.playMusic("MUSIC_Menu_Loop")
        }
    }

    fun startStoryLevel(levelIndex: Int) {
        audio.playSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        launchStage(levelIndex.coerceIn(0, 4), isSurvival = false)
    }

    fun startSurvival() {
        audio.playSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        launchStage(Random.nextInt(0, 5), isSurvival = true)
    }

    fun restartCurrentStage() {
        audio.playSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        launchStage(engine.levelIndex, engine.isSurvival)
    }

    private fun launchStage(levelIndex: Int, isSurvival: Boolean) {
        viewModelScope.launch {
            assets.loadStageBackground(levelIndex + 1)
            val currentProfile = _uiState.value.profile
            engine.startGame(levelIndex, isSurvival, currentProfile)
            _hudState.value = engine.buildHudSnapshot()
            _uiState.update { it.copy(screen = UiScreen.Playing) }
            _frameTick.value = _frameTick.value + 1L
        }
    }

    fun onFrame(dt: Float) {
        val screen = _uiState.value.screen
        when (screen) {
            UiScreen.Playing -> {
                engine.step(dt, allowCombat = true)
                _hudState.value = engine.buildHudSnapshot()
                _frameTick.value = _frameTick.value + 1L
            }

            is UiScreen.Shop -> if (screen.inGame) {
                engine.step(dt, allowCombat = false)
                _hudState.value = engine.buildHudSnapshot()
                _frameTick.value = _frameTick.value + 1L
            }

            else -> Unit
        }
    }

    fun updateMoveStick(stick: StickInput) {
        engine.moveStick = stick
    }

    fun updateAimStick(stick: StickInput) {
        engine.aimStick = stick
    }

    fun selectWeapon(slot: Int) {
        engine.selectWeapon(slot)
        _hudState.value = engine.buildHudSnapshot()
    }

    fun pauseGame() {
        if (_uiState.value.screen != UiScreen.Playing) return
        audio.playSfx("SFX_Button_Click", 0.4f)
        audio.vibrate(HapticStrength.LIGHT)
        engine.moveStick = StickInput()
        engine.aimStick = StickInput()
        persistProfile(_uiState.value.profile)
        _uiState.update { it.copy(screen = UiScreen.Paused) }
    }

    fun resumeGame() {
        if (_uiState.value.screen != UiScreen.Paused) return
        audio.playSfx("SFX_Button_Click", 0.4f)
        audio.vibrate(HapticStrength.LIGHT)
        _uiState.update { it.copy(screen = UiScreen.Playing) }
    }

    fun openMenuShop() {
        audio.playSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        audio.playMusic("MUSIC_Shop")
        _uiState.update { it.copy(screen = UiScreen.Shop(inGame = false)) }
    }

    fun buyUpgrade(key: String) {
        val item = GameData.shopItems.firstOrNull { it.key == key } ?: return
        val current = _uiState.value.profile
        val tier = current.upgradeLevel(key)
        if (tier >= 3) return
        val cost = item.costs[tier]
        if (current.coins < cost) return

        val updated = current.withUpgrade(key, tier + 1, current.coins - cost)
        _uiState.update { it.copy(profile = updated) }
        val inGameShop = (_uiState.value.screen as? UiScreen.Shop)?.inGame == true
        engine.syncProfile(updated, refreshHealth = inGameShop)
        if (inGameShop) {
            _hudState.value = engine.buildHudSnapshot()
        }
        persistProfile(updated)
        audio.playSfx("SFX_Spend_Coins", 0.55f)
        audio.vibrate(HapticStrength.MEDIUM)
    }

    fun onShopContinue() {
        audio.playSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        val screen = _uiState.value.screen as? UiScreen.Shop ?: return
        if (screen.inGame) {
            engine.finishMidWaveShop()
            _hudState.value = engine.buildHudSnapshot()
        } else {
            returnToMenu()
        }
    }

    fun returnToMenu() {
        audio.playSfx("SFX_Button_Click", 0.4f)
        engine.stopGame()
        persistProfile(_uiState.value.profile)
        _uiState.update { it.copy(screen = UiScreen.Menu) }
        audio.playMusic("MUSIC_Menu_Loop")
    }

    fun toggleSound() {
        val current = _uiState.value.profile
        val next = !current.soundEnabled
        val updated = current.copy(soundEnabled = next)
        audio.setSound(next)
        if (next) {
            audio.playSfx("SFX_Button_Click", 0.4f)
        }
        _uiState.update { it.copy(profile = updated) }
        persistProfile(updated)
    }

    fun toggleHaptics() {
        val current = _uiState.value.profile
        val next = !current.hapticsEnabled
        val updated = current.copy(hapticsEnabled = next)
        audio.hapticsEnabled = next
        if (next) {
            audio.vibrate(HapticStrength.LIGHT)
        }
        audio.playSfx("SFX_Button_Click", 0.35f)
        _uiState.update { it.copy(profile = updated) }
        persistProfile(updated)
    }

    fun onAppBackground() {
        if (_uiState.value.screen == UiScreen.Playing) {
            engine.moveStick = StickInput()
            engine.aimStick = StickInput()
            persistProfile(_uiState.value.profile)
            _uiState.update { it.copy(screen = UiScreen.Paused) }
        }
        audio.pauseForLifecycle()
    }

    fun onAppForeground() {
        audio.resumeForLifecycle()
    }

    private fun persistProfile(profile: SaveProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            saveRepo.save(profile)
        }
    }

    override fun onCleared() {
        super.onCleared()
        audio.release()
        assets.release()
    }
}
