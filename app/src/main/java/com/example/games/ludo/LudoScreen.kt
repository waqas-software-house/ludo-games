package com.example.games.ludo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.LocalSoundFx
import com.example.data.ArcadeSettings
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import com.example.engine3d.ArcadeGLSurfaceView
import com.example.engine3d.CameraPreset
import com.example.ui.hub.CameraControlsBar
import com.example.ui.hub.GameResultBanner
import com.example.ui.hub.GameTopBar
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.RoyalGold

@Composable
fun LudoScreen(
    settings: ArcadeSettings = ArcadeSettings(),
    recoverySnapshot: MatchRecoverySnapshot? = null,
    onSaveRecovery: (MatchRecoverySnapshot) -> Unit = {},
    onBack: () -> Unit,
    onRecordMatch: (modeLabel: String, score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit,
    viewModel: LudoViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    var showCustomDialog by remember { mutableStateOf(false) }
    var orbitMode by remember { mutableStateOf(false) }
    var cameraPreset by remember { mutableStateOf(CameraPreset.CINEMATIC_3D) }

    val scene = remember { Ludo3DScene() }
    scene.renderState = Ludo3DRenderState(
        tokens = state.tokens,
        currentTurnColor = state.currentTurnColor,
        legalTokenIndices = state.legalTokenIndices,
        isCurrentHuman = state.isCurrentHuman,
        hasRolled = state.hasRolled,
        isRolling = state.isRolling,
        diceValue = state.diceValue,
        movingTokenKey = state.movingTokenKey
    )

    // Restore saved match on open if provided
    LaunchedEffect(recoverySnapshot) {
        if (recoverySnapshot != null && state.turnCount == 0 && state.winner == null) {
            viewModel.restoreFromRecovery(recoverySnapshot)
        }
    }

    // Persist auto-recovery snapshot on dispose if match is ongoing
    DisposableEffect(Unit) {
        onDispose {
            viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
        }
    }

    LaunchedEffect(state.currentTurnIndex, state.mode, state.winner, state.turnCount) {
        viewModel.triggerAiTurnIfNeeded(soundFx) { score, outcome, dur ->
            onRecordMatch(state.matchConfig.title, score, outcome, dur)
        }
    }

    val activeColor = state.currentTurnColor
    val accent = activeColor.primaryColor

    CinematicStudioStage(accentColor = accent, is3DActive = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "Ludo Royal 3D",
                subtitle = "${state.matchConfig.title} • ${state.matchConfig.difficulty.label}",
                accentColor = accent,
                onBack = {
                    viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
                    onBack()
                },
                onRestart = { viewModel.startCustomGame(state.matchConfig) },
                actions = {
                    IconButton(
                        onClick = { showCustomDialog = true },
                        modifier = Modifier.testTag("ludo_custom_players_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Custom Players & Difficulty",
                            tint = RoyalGold
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Quick Modes + Custom button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LudoMode.entries.forEach { m ->
                        val selected = state.mode == m && !state.matchConfig.title.contains("Custom") &&
                            !state.matchConfig.title.contains("Manual")
                        Surface(
                            color = if (selected) RoyalGold.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.startNewGame(m, state.matchConfig.difficulty) }
                                .testTag("ludo_mode_${m.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = m.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Surface(
                        color = if (state.matchConfig.title.contains("Custom") || state.matchConfig.title.contains("Manual"))
                            RoyalGold.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showCustomDialog = true }
                            .testTag("ludo_manual_setup_chip")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = "Custom",
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Active player scoreboard pills
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.matchConfig.activeSeats.forEach { seat ->
                        val color = seat.color
                        val finishedCount = state.tokens.count { it.color == color && it.isFinished }
                        val isTurn = color == state.currentTurnColor && state.winner == null
                        Surface(
                            color = if (isTurn) color.primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isTurn) 1.5.dp else 1.dp,
                                color = if (isTurn) color.primaryColor else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(color.primaryColor)
                                    )
                                    Text(
                                        text = seat.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$finishedCount/4 Home",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color.primaryColor
                                )
                            }
                        }
                    }
                }

                // 3D Camera Controls Bar
                CameraControlsBar(
                    currentPreset = cameraPreset,
                    orbitMode = orbitMode,
                    accentColor = accent,
                    onSelectPreset = {
                        cameraPreset = it
                        scene.camera.applyPreset(it)
                    },
                    onToggleOrbit = { orbitMode = !orbitMode },
                    onResetCamera = { scene.camera.reset() }
                )

                // Genuine OpenGL ES 3.0 3D Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ArcadeGLSurfaceView(
                        scene = scene,
                        cameraController = scene.camera,
                        settings = settings,
                        orbitEnabled = orbitMode,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ludo_3d_viewport"),
                        onTap = { sx, sy ->
                            val picked = scene.pickTokenAtScreen(sx, sy)
                            if (picked != null) {
                                soundFx.triggerHaptic(haptics)
                                viewModel.selectToken(picked, soundFx) { score, outcome, dur ->
                                    onRecordMatch(state.matchConfig.title, score, outcome, dur)
                                }
                            }
                        }
                    )

                    this@Column.AnimatedVisibility(
                        visible = state.winner != null,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        val winColor = state.winner ?: LudoColor.RED
                        val winName = state.nameFor(winColor)
                        val isHumanWin = winColor in state.matchConfig.humanColors
                        GameResultBanner(
                            title = "$winName Wins!",
                            subtitle = if (isHumanWin) "Royal Ludo Champion" else "AI claimed the board",
                            scoreText = "Captures: ${state.capturesByPlayer[winColor] ?: 0} • Turns: ${state.turnCount}",
                            accentColor = winColor.primaryColor,
                            primaryActionLabel = "Play Again",
                            onPrimaryAction = { viewModel.startCustomGame(state.matchConfig) },
                            onBackToHub = onBack
                        )
                    }
                }

                // Bottom Dice & Action Console
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.nameFor(activeColor).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                            Text(
                                text = state.statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        DiceFaceView(
                            value = state.diceValue,
                            accent = accent,
                            isRolling = state.isRolling
                        )
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = {
                                soundFx.triggerHaptic(haptics, heavy = true)
                                viewModel.rollDice(soundFx) { score, outcome, dur ->
                                    onRecordMatch(state.matchConfig.title, score, outcome, dur)
                                }
                            },
                            enabled = state.isCurrentHuman && !state.hasRolled && !state.isRolling && !state.isAnimatingMove && state.winner == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ludo_roll_button")
                        ) {
                            Icon(Icons.Rounded.Casino, contentDescription = "Roll Dice", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.hasRolled && state.legalTokenIndices.isNotEmpty()) "Pick" else "Roll",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        LudoCustomPlayersDialog(
            initialConfig = state.matchConfig,
            onDismiss = { showCustomDialog = false },
            onConfirm = { newConfig ->
                showCustomDialog = false
                viewModel.startCustomGame(newConfig)
            }
        )
    }
}

@Composable
fun DiceFaceView(value: Int, accent: Color, isRolling: Boolean) {
    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(2.dp, accent),
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (value == 1) Color(0xFFDC2626) else Color(0xFF0F172A)
            )
        }
    }
}

/** OpenGL ES 3.0 Ludo Board wrapper for Online Multiplayer Arena as well. */
@Composable
fun LudoBoardCanvas(
    tokens: List<LudoToken>,
    currentTurnColor: LudoColor,
    hasRolled: Boolean,
    isCurrentHuman: Boolean,
    legalTokenIndices: Set<Int>,
    pulseAlpha: Float,
    is3DView: Boolean,
    settings: ArcadeSettings = ArcadeSettings(),
    onTokenTapped: (Int) -> Unit
) {
    val scene = remember { Ludo3DScene() }
    scene.renderState = Ludo3DRenderState(
        tokens = tokens,
        currentTurnColor = currentTurnColor,
        legalTokenIndices = legalTokenIndices,
        isCurrentHuman = isCurrentHuman,
        hasRolled = hasRolled,
        isRolling = false,
        diceValue = 6
    )
    LaunchedEffect(is3DView) {
        scene.camera.applyPreset(if (is3DView) CameraPreset.CINEMATIC_3D else CameraPreset.TOP_DOWN)
    }
    ArcadeGLSurfaceView(
        scene = scene,
        cameraController = scene.camera,
        settings = settings,
        orbitEnabled = false,
        modifier = Modifier.fillMaxSize(),
        onTap = { sx, sy ->
            scene.pickTokenAtScreen(sx, sy)?.let(onTokenTapped)
        }
    )
}
