package com.example.games.casual2048

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.LocalSoundFx
import com.example.data.ArcadeSettings
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import com.example.engine3d.ArcadeGLSurfaceView
import com.example.engine3d.CameraPreset
import com.example.ui.hub.ArcadeQuickSettingsDialog
import com.example.ui.hub.CameraControlsBar
import com.example.ui.hub.GameResultBanner
import com.example.ui.hub.GameTopBar
import com.example.ui.hub.ScorePill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.RoyalGold
import kotlin.math.abs

@Composable
fun Casual2048Screen(
    settings: ArcadeSettings = ArcadeSettings(),
    soundEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    dailySeed: Int? = null,
    recoverySnapshot: MatchRecoverySnapshot? = null,
    savedRecoverySnapshot: MatchRecoverySnapshot? = recoverySnapshot,
    launchNonce: Long = 0L,
    onUpdateSettings: (ArcadeSettings) -> Unit = {},
    onToggleAudio: (sound: Boolean, haptics: Boolean) -> Unit = { _, _ -> },
    onSaveRecovery: (MatchRecoverySnapshot?) -> Unit = {},
    onBack: () -> Unit,
    onRecordMatch: (modeLabel: String, score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
) {
    val viewModel: Casual2048ViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    val scene3D = remember { Casual20483DScene() }
    var activePreset by remember { mutableStateOf(CameraPreset.CINEMATIC_3D) }
    var orbitEnabled by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(launchNonce) {
        if (recoverySnapshot != null && dailySeed == null) {
            viewModel.restoreFromRecovery(recoverySnapshot)
        } else if (dailySeed != null) {
            viewModel.startNewGame(CasualMode.CLASSIC_4X4, dailySeed)
        }
    }

    LaunchedEffect(state.grid, state.lastSpawnedCoord, state.moveSeq) {
        scene3D.renderState = Casual20483DRenderState(
            grid = state.grid,
            lastSpawnedCoord = state.lastSpawnedCoord,
            moveSeq = state.moveSeq
        )
    }

    DisposableEffect(Unit) {
        onDispose { onSaveRecovery(viewModel.buildRecoverySnapshot()) }
    }

    BackHandler {
        onSaveRecovery(viewModel.buildRecoverySnapshot())
        onBack()
    }

    var swipeAccum by remember { mutableStateOf(Offset.Zero) }
    var swipeHandled by remember { mutableStateOf(false) }

    val triggerMove: (MoveDirection) -> Unit = { dir ->
        soundFx.triggerHaptic(haptics)
        viewModel.swipe(dir, soundFx) { score, outcome, dur ->
            onSaveRecovery(null)
            onRecordMatch(state.mode.label, score, outcome, dur)
        }
    }

    CinematicStudioStage(
        accentColor = AmberAccent,
        is3DActive = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = if (state.isDailyChallenge) "Daily 2048 3D" else "Casual 2048",
                subtitle = "${state.mode.label} • ${activePreset.label}",
                accentColor = AmberAccent,
                onBack = {
                    onSaveRecovery(viewModel.buildRecoverySnapshot())
                    onBack()
                },
                onRestart = { viewModel.startNewGame(state.mode, state.dailySeed) },
                onNewGame = {
                    onSaveRecovery(null)
                    viewModel.startNewGame(state.mode, null)
                },
                canResume = savedRecoverySnapshot != null,
                onResumeMatch = {
                    savedRecoverySnapshot?.let { viewModel.restoreFromRecovery(it) }
                },
                onOpenSettings = { showSettingsDialog = true }
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    CasualMode.entries.forEach { mode ->
                        val selected = state.mode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.startNewGame(mode, null) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberAccent.copy(alpha = 0.24f),
                                selectedLabelColor = AmberAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = AmberAccent
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("casual_mode_${mode.gridSize}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScorePill(
                        label = "Score",
                        value = "${state.score}",
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Best Tile",
                        value = "${state.bestTile}",
                        accent = AmberAccent,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Moves",
                        value = "${state.moves}",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                CameraControlsBar(
                    currentPreset = activePreset,
                    orbitMode = orbitEnabled,
                    accentColor = AmberAccent,
                    onSelectPreset = { preset ->
                        activePreset = preset
                        orbitEnabled = false
                        scene3D.camera.applyPreset(preset)
                    },
                    onToggleOrbit = { orbitEnabled = !orbitEnabled },
                    onResetCamera = {
                        orbitEnabled = false
                        activePreset = CameraPreset.CINEMATIC_3D
                        scene3D.camera.applyPreset(CameraPreset.CINEMATIC_3D)
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ArcadeGLSurfaceView(
                        scene = scene3D,
                        cameraController = scene3D.camera,
                        settings = settings,
                        orbitEnabled = orbitEnabled,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("casual_2048_board")
                    )

                    if (!orbitEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(state.mode, state.gameOver, state.reached2048, state.keepPlayingPast2048) {
                                    detectDragGestures(
                                        onDragStart = {
                                            swipeAccum = Offset.Zero
                                            swipeHandled = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            if (swipeHandled) return@detectDragGestures
                                            swipeAccum += dragAmount
                                            val threshold = 44f
                                            if (abs(swipeAccum.x) > threshold || abs(swipeAccum.y) > threshold) {
                                                swipeHandled = true
                                                val dir = if (abs(swipeAccum.x) > abs(swipeAccum.y)) {
                                                    if (swipeAccum.x > 0f) MoveDirection.RIGHT else MoveDirection.LEFT
                                                } else {
                                                    if (swipeAccum.y > 0f) MoveDirection.DOWN else MoveDirection.UP
                                                }
                                                triggerMove(dir)
                                            }
                                        }
                                    )
                                }
                        )
                    }

                    this@Column.AnimatedVisibility(
                        visible = (state.reached2048 && !state.keepPlayingPast2048) || state.gameOver,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        if (state.reached2048 && !state.keepPlayingPast2048) {
                            GameResultBanner(
                                title = "2048 Reached!",
                                subtitle = "Royal merge milestone unlocked",
                                scoreText = "Score: ${state.score}",
                                accentColor = RoyalGold,
                                primaryActionLabel = "Keep Playing",
                                onPrimaryAction = { viewModel.continuePast2048() },
                                onBackToHub = onBack
                            )
                        } else {
                            GameResultBanner(
                                title = "No Moves Left",
                                subtitle = "Highest tile: ${state.bestTile}",
                                scoreText = "Final Score: ${state.score}",
                                accentColor = AmberAccent,
                                primaryActionLabel = "New Game",
                                onPrimaryAction = { viewModel.startNewGame(state.mode, state.dailySeed) },
                                onBackToHub = onBack
                            )
                        }
                    }
                }

                // Bottom Undo + Quick D-Pad Controls
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.undo() },
                            enabled = state.undoStack.isNotEmpty() && !state.gameOver,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("casual_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo Move",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Undo (${state.undoStack.size})")
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { triggerMove(MoveDirection.LEFT) },
                                modifier = Modifier.testTag("casual_left_btn")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Swipe Left")
                            }
                            IconButton(
                                onClick = { triggerMove(MoveDirection.UP) },
                                modifier = Modifier.testTag("casual_up_btn")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Swipe Up")
                            }
                            IconButton(
                                onClick = { triggerMove(MoveDirection.DOWN) },
                                modifier = Modifier.testTag("casual_down_btn")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Swipe Down")
                            }
                            IconButton(
                                onClick = { triggerMove(MoveDirection.RIGHT) },
                                modifier = Modifier.testTag("casual_right_btn")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Swipe Right")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        ArcadeQuickSettingsDialog(
            settings = settings,
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled,
            onUpdateSettings = onUpdateSettings,
            onToggleAudio = onToggleAudio,
            onDismiss = { showSettingsDialog = false }
        )
    }
}
