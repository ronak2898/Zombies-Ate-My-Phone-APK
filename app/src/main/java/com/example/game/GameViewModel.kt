package com.example.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHapticsManager
import com.example.audio.HapticStrength
import com.example.data.AssetRepository
import com.example.data.SaveProfile
import com.example.data.SaveRepository
import com.example.multiplayer.MultiplayerCallbacks
import com.example.multiplayer.MultiplayerManager
import com.example.multiplayer.RoomState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface UiScreen {
    data object Loading : UiScreen
    data object Menu : UiScreen
    data object Multiplayer : UiScreen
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
    private var volumeSaveJob: Job? = null
    private var playerSyncAccum = 0f
    private var worldSyncAccum = 0f

    private val mpCallbacks: MultiplayerCallbacks = object : MultiplayerCallbacks {
        override fun onMatchStarted(
            levelIndex: Int,
            isSurvival: Boolean,
            isHost: Boolean,
            partnerName: String
        ) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                launchStage(
                    levelIndex = levelIndex,
                    isSurvival = isSurvival,
                    multiplayer = true,
                    asHost = isHost,
                    partnerName = partnerName
                )
            }
        }

        override fun onRemotePlayerState(state: NetPlayerState) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.applyRemotePlayerState(state)
            }
        }

        override fun onRemoteAttack(event: NetAttackEvent) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.applyRemoteAttack(event)
            }
        }

        override fun onWorldSync(snapshot: NetWorldSnapshot) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.applyWorldSnapshot(snapshot)
            }
        }

        override fun onGuestEnemyHit(enemyId: Int, damage: Float) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.applyGuestDamageEnemy(enemyId, damage)
            }
        }

        override fun onGuestBossHit(damage: Float) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.applyGuestDamageBoss(damage)
            }
        }

        override fun onPartnerDisconnected(reason: String) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.setPartnerDisconnected(reason)
                _hudState.value = engine.buildHudSnapshot()
            }
        }

        override fun onRoomClosedByPeer(reason: String) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.setPartnerDisconnected(reason)
                _hudState.value = engine.buildHudSnapshot()
            }
        }

        override fun onConnectionBanner(message: String) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                engine.mpStatusBanner = message
                if (engine.isActive) {
                    _hudState.value = engine.buildHudSnapshot()
                }
            }
        }
    }

    val multiplayerManager: MultiplayerManager = MultiplayerManager(viewModelScope, mpCallbacks)
    val roomState: StateFlow<RoomState> = multiplayerManager.roomState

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
            engine.cancelActiveAttackState()
            persistProfile(_uiState.value.profile)
            _uiState.update { it.copy(screen = UiScreen.Shop(inGame = true)) }
        }

        override fun onExitMidWaveShop() {
            _uiState.update { it.copy(screen = UiScreen.Playing) }
        }

        override fun onStoryWin(levelIndex: Int, score: Int, earnedCoins: Int) {
            engine.cancelActiveAttackState()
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
            audio.stopAllSfx()
            audio.playMusic("MUSIC_Game_Over_Success", restartIfSame = true)
        }

        override fun onGameOver(levelIndex: Int, isSurvival: Boolean, score: Int, earnedCoins: Int) {
            engine.cancelActiveAttackState()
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
            audio.stopAllSfx()
            audio.playMusic("MUSIC_Game_Over_Fail", restartIfSame = true)
        }

        override fun onLocalAttack(event: NetAttackEvent) {
            multiplayerManager.sendAttackEvent(event)
        }

        override fun onGuestDamageEnemy(enemyId: Int, damage: Float) {
            multiplayerManager.sendEnemyHit(enemyId, damage)
        }

        override fun onGuestDamageBoss(damage: Float) {
            multiplayerManager.sendBossHit(damage)
        }
    }

    val engine: GameEngine = GameEngine(assets, audio, callbacks)

    init {
        initializeApp()
    }

    private fun initializeApp() {
        viewModelScope.launch {
            val loadedProfile = saveRepo.loadCurrent()
            audio.applyAudioSettings(
                soundOn = loadedProfile.soundEnabled,
                musicVol = loadedProfile.musicVolume,
                sfxVol = loadedProfile.sfxVolume
            )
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
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        multiplayerManager.leaveRoom()
        launchStage(levelIndex.coerceIn(0, 4), isSurvival = false)
    }

    fun startSurvival() {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        multiplayerManager.leaveRoom()
        launchStage(Random.nextInt(0, 5), isSurvival = true)
    }

    fun restartCurrentStage() {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        audio.stopAllSfx()
        audio.resumeGameAudio()
        if (engine.isMultiplayer) {
            multiplayerManager.leaveRoom()
        }
        launchStage(engine.levelIndex, engine.isSurvival)
    }

    fun openMultiplayer() {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        multiplayerManager.clearError()
        _uiState.update { it.copy(screen = UiScreen.Multiplayer) }
    }

    fun createLocalRoom(playerName: String, levelIndex: Int, isSurvival: Boolean) {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        savePlayerMeta(playerName, null)
        multiplayerManager.createLocalRoom(playerName, levelIndex, isSurvival)
    }

    fun createOnlineRoom(relayUrl: String, playerName: String, levelIndex: Int, isSurvival: Boolean) {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        savePlayerMeta(playerName, relayUrl)
        multiplayerManager.createOnlineRoom(relayUrl, playerName, levelIndex, isSurvival)
    }

    fun joinMultiplayerRoom(serverUrl: String, roomId: String, playerName: String) {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        savePlayerMeta(playerName, serverUrl)
        multiplayerManager.joinRoom(serverUrl, roomId, playerName)
    }

    fun updateMultiplayerStage(levelIndex: Int, isSurvival: Boolean) {
        audio.playUiSfx("SFX_Button_Click", 0.35f)
        multiplayerManager.updateLobbyStage(levelIndex, isSurvival)
    }

    fun startMultiplayerMatch() {
        audio.playUiSfx("SFX_Button_Click", 0.5f)
        audio.vibrate(HapticStrength.MEDIUM)
        multiplayerManager.startMatch()
    }

    fun closeMultiplayerRoom() {
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        multiplayerManager.closeRoom()
    }

    fun leaveMultiplayerRoom() {
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        multiplayerManager.leaveRoom()
    }

    fun exitMultiplayerLobby() {
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        multiplayerManager.leaveRoom()
        _uiState.update { it.copy(screen = UiScreen.Menu) }
        audio.playMusic("MUSIC_Menu_Loop")
    }

    private fun savePlayerMeta(playerName: String, relayUrl: String?) {
        val current = _uiState.value.profile
        val cleanName = playerName.trim().take(18).ifBlank { current.playerName }
        val updated = current.copy(
            playerName = cleanName,
            relayServerUrl = relayUrl?.trim() ?: current.relayServerUrl
        )
        if (updated != current) {
            _uiState.update { it.copy(profile = updated) }
            persistProfile(updated)
        }
    }

    private fun launchStage(
        levelIndex: Int,
        isSurvival: Boolean,
        multiplayer: Boolean = false,
        asHost: Boolean = true,
        partnerName: String = "Player 2"
    ) {
        viewModelScope.launch {
            assets.loadStageBackground(levelIndex + 1)
            val currentProfile = _uiState.value.profile
            playerSyncAccum = 0f
            worldSyncAccum = 0f
            engine.startGame(
                levelIdx = levelIndex,
                survival = isSurvival,
                saveProfile = currentProfile,
                multiplayer = multiplayer,
                asHost = asHost,
                partnerName = partnerName
            )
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
                if (engine.isMultiplayer) {
                    playerSyncAccum += dt
                    if (playerSyncAccum >= 0.05f) {
                        playerSyncAccum = 0f
                        multiplayerManager.sendPlayerState(
                            engine.exportLocalPlayerState(_uiState.value.profile.playerName)
                        )
                    }
                    if (engine.isMultiplayerHost) {
                        worldSyncAccum += dt
                        if (worldSyncAccum >= 0.10f) {
                            worldSyncAccum = 0f
                            multiplayerManager.sendWorldSync(engine.exportWorldSnapshot())
                        }
                    }
                }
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

    fun updateAttackPressed(pressed: Boolean) {
        engine.setAttackButtonState(pressed)
    }

    fun selectWeapon(slot: Int) {
        engine.selectWeapon(slot)
        _hudState.value = engine.buildHudSnapshot()
    }

    fun pauseGame() {
        if (_uiState.value.screen != UiScreen.Playing) return
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        audio.vibrate(HapticStrength.LIGHT)
        engine.moveStick = StickInput()
        engine.setAttackButtonState(false)
        engine.cancelActiveAttackState()
        audio.pauseGameAudio()
        persistProfile(_uiState.value.profile)
        _uiState.update { it.copy(screen = UiScreen.Paused) }
    }

    fun resumeGame() {
        if (_uiState.value.screen != UiScreen.Paused) return
        audio.resumeGameAudio()
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        audio.vibrate(HapticStrength.LIGHT)
        _uiState.update { it.copy(screen = UiScreen.Playing) }
    }

    fun openMenuShop() {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
        audio.vibrate(HapticStrength.LIGHT)
        audio.resumeGameAudio()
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
        audio.playUiSfx("SFX_Spend_Coins", 0.55f)
        audio.vibrate(HapticStrength.MEDIUM)
    }

    fun onShopContinue() {
        audio.playUiSfx("SFX_Button_Click", 0.45f)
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
        audio.playUiSfx("SFX_Button_Click", 0.4f)
        multiplayerManager.leaveRoom()
        engine.stopGame()
        audio.stopAllSfx()
        audio.resumeGameAudio()
        persistProfile(_uiState.value.profile)
        _uiState.update { it.copy(screen = UiScreen.Menu) }
        audio.playMusic("MUSIC_Menu_Loop")
    }

    fun toggleSound() {
        val current = _uiState.value.profile
        val next = !current.soundEnabled
        val updated = current.copy(soundEnabled = next)
        audio.applyAudioSettings(next, updated.musicVolume, updated.sfxVolume)
        if (next) {
            audio.playUiSfx("SFX_Button_Click", 0.4f)
        }
        _uiState.update { it.copy(profile = updated) }
        persistProfile(updated)
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val updated = _uiState.value.profile.copy(musicVolume = clamped)
        audio.applyAudioSettings(updated.soundEnabled, updated.musicVolume, updated.sfxVolume)
        _uiState.update { it.copy(profile = updated) }
        scheduleVolumePersist(updated)
    }

    fun setSfxVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val updated = _uiState.value.profile.copy(sfxVolume = clamped)
        audio.applyAudioSettings(updated.soundEnabled, updated.musicVolume, updated.sfxVolume)
        _uiState.update { it.copy(profile = updated) }
        scheduleVolumePersist(updated)
    }

    fun toggleHaptics() {
        val current = _uiState.value.profile
        val next = !current.hapticsEnabled
        val updated = current.copy(hapticsEnabled = next)
        audio.hapticsEnabled = next
        if (next) {
            audio.vibrate(HapticStrength.LIGHT)
        }
        audio.playUiSfx("SFX_Button_Click", 0.35f)
        _uiState.update { it.copy(profile = updated) }
        persistProfile(updated)
    }

    fun onAppBackground() {
        if (_uiState.value.screen == UiScreen.Playing) {
            engine.moveStick = StickInput()
            engine.setAttackButtonState(false)
            engine.cancelActiveAttackState()
            persistProfile(_uiState.value.profile)
            if (!engine.isMultiplayer) {
                _uiState.update { it.copy(screen = UiScreen.Paused) }
            }
        }
        audio.pauseForLifecycle()
    }

    fun onAppForeground() {
        audio.resumeForLifecycle()
    }

    private fun scheduleVolumePersist(profile: SaveProfile) {
        volumeSaveJob?.cancel()
        volumeSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(250L)
            saveRepo.save(profile)
        }
    }

    private fun persistProfile(profile: SaveProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            saveRepo.save(profile)
        }
    }

    override fun onCleared() {
        super.onCleared()
        multiplayerManager.shutdown()
        audio.release()
        assets.release()
    }
}
