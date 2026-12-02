package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameViewModel
import com.example.game.UiScreen
import com.example.ui.game.GameCanvas
import com.example.ui.game.GameHud
import com.example.ui.game.TwinStickControls
import com.example.ui.overlays.GameOverOverlay
import com.example.ui.overlays.LoadingOverlay
import com.example.ui.overlays.MenuOverlay
import com.example.ui.overlays.PauseOverlay
import com.example.ui.overlays.ShopOverlay
import com.example.ui.overlays.VictoryOverlay
import com.example.ui.theme.DeepNightCanvas
import com.example.ui.theme.ZampTheme

class MainActivity : ComponentActivity() {

    private val gameViewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveMode()

        setContent {
            ZampTheme {
                ZampAppRoot(viewModel = gameViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        configureImmersiveMode()
        gameViewModel.onAppForeground()
    }

    override fun onPause() {
        super.onPause()
        gameViewModel.onAppBackground()
    }

    private fun configureImmersiveMode() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun ZampAppRoot(viewModel: GameViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val frameTick by viewModel.frameTick.collectAsStateWithLifecycle()

    val screen = uiState.screen
    val shouldRunLoop = screen is UiScreen.Playing || (screen is UiScreen.Shop && screen.inGame)

    LaunchedEffect(shouldRunLoop) {
        if (!shouldRunLoop) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    viewModel.onFrame(dt)
                }
                lastNanos = now
            }
        }
    }

    if (screen is UiScreen.Playing) {
        BackHandler {
            viewModel.pauseGame()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNightCanvas)
    ) {
        // Live game canvas stays mounted whenever a stage is active
        if (screen !is UiScreen.Loading && screen !is UiScreen.Menu &&
            !(screen is UiScreen.Shop && !screen.inGame)
        ) {
            GameCanvas(
                engine = viewModel.engine,
                assets = viewModel.assets,
                frameTick = frameTick
            )
        }

        // Gameplay HUD & dual thumbsticks
        if (screen is UiScreen.Playing) {
            TwinStickControls(
                onMoveChange = viewModel::updateMoveStick,
                onAimChange = viewModel::updateAimStick
            )
            GameHud(
                hud = hudState,
                assets = viewModel.assets,
                onSelectWeapon = viewModel::selectWeapon,
                onPauseClick = viewModel::pauseGame
            )
        }

        // Modal overlays
        when (screen) {
            UiScreen.Loading -> LoadingOverlay(progress = uiState.loadingProgress)

            UiScreen.Menu -> MenuOverlay(
                profile = uiState.profile,
                onStartStoryLevel = viewModel::startStoryLevel,
                onStartSurvival = viewModel::startSurvival,
                onOpenShop = viewModel::openMenuShop,
                onToggleSound = viewModel::toggleSound,
                onToggleHaptics = viewModel::toggleHaptics
            )

            UiScreen.Playing -> Unit

            UiScreen.Paused -> PauseOverlay(
                profile = uiState.profile,
                onResume = viewModel::resumeGame,
                onRestart = viewModel::restartCurrentStage,
                onQuitToMenu = viewModel::returnToMenu,
                onToggleSound = viewModel::toggleSound,
                onToggleHaptics = viewModel::toggleHaptics
            )

            is UiScreen.Shop -> ShopOverlay(
                profile = uiState.profile,
                inGame = screen.inGame,
                countdownSec = hudState.shopCountdownSec,
                assets = viewModel.assets,
                onBuyUpgrade = viewModel::buyUpgrade,
                onContinue = viewModel::onShopContinue
            )

            is UiScreen.Victory -> VictoryOverlay(
                levelNumber = screen.levelIndex + 1,
                score = screen.score,
                earnedCoins = screen.earnedCoins,
                totalCoins = uiState.profile.coins,
                hasNextLevel = screen.levelIndex < 4,
                onNextOrMenu = {
                    if (screen.levelIndex < 4) {
                        viewModel.startStoryLevel(screen.levelIndex + 1)
                    } else {
                        viewModel.returnToMenu()
                    }
                },
                onOpenShop = viewModel::openMenuShop
            )

            is UiScreen.GameOver -> GameOverOverlay(
                score = screen.score,
                bestSurvivalScore = uiState.profile.bestSurvivalScore,
                isSurvival = screen.isSurvival,
                isNewRecord = screen.isNewRecord,
                totalCoins = uiState.profile.coins,
                onRetry = viewModel::restartCurrentStage,
                onOpenShop = viewModel::openMenuShop,
                onMenu = viewModel::returnToMenu
            )
        }
    }
}
