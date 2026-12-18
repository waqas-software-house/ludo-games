package com.example.games.ballsort

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.VioletAccent

@Composable
fun BallSortScreen(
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
    onRecordMatch: (modeLabel: String, score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
) {
    val viewModel: BallSortViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    val scene3D = remember { BallSort3DScene() }
    var activePreset by remember { mutableStateOf(CameraPreset.LOW_ANGLE) }
    var orbitEnabled by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(launchNonce) {
        if (recoverySnapshot != null && dailySeed == null) {
            viewModel.restoreFromRecovery(recoverySnapshot)
        } else if (dailySeed != null) {
            viewModel.startLevel(1, BallSortDifficulty.NORMAL, dailySeed)
        }
    }

    LaunchedEffect(state.vials, state.selectedVialIndex, state.hintMove, state.activeTransfer) {
        scene3D.renderState = BallSort3DRenderState(
            vials = state.vials,
            selectedVialIndex = state.selectedVialIndex,
            hintMove = state.hintMove,
            activeTransfer = state.activeTransfer
        )
    }

    DisposableEffect(Unit) {
        onDispose { onSaveRecovery(viewModel.buildRecoverySnapshot()) }
    }

    BackHandler {
        onSaveRecovery(viewModel.buildRecoverySnapshot())
        onBack()
    }

    CinematicStudioStage(
        accentColor = VioletAccent,
        is3DActive = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = if (state.isDailyChallenge) "Daily Ball Sort" else "Ball Sort",
                subtitle = "Level ${state.level} • ${state.difficulty.label} • ${activePreset.label}",
                accentColor = VioletAccent,
                onBack = {
                    onSaveRecovery(viewModel.buildRecoverySnapshot())
                    onBack()
                },
                onRestart = { viewModel.restartLevel() },
                onNewGame = {
                    onSaveRecovery(null)
                    viewModel.startLevel(1, state.difficulty, null)
                },
                canResume = savedRecoverySnapshot != null,
                onResumeMatch = {
                    savedRecoverySnapshot?.let { viewModel.restoreFromRecovery(it) }
                },
                onOpenSettings = { showSettingsDialog = true }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScorePill(
                        label = "Level",
                        value = "${state.level}",
                        accent = VioletAccent,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Moves",
                        value = "${state.moves}",
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Sorted",
                        value = "${state.vials.count { BallSortGenerator.isVialComplete(it) }}/${state.vials.count { it.isNotEmpty() || BallSortGenerator.isVialComplete(it) }.coerceAtLeast(1)}",
                        accent = EmeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Difficulty Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    BallSortDifficulty.entries.forEach { diff ->
                        val selected = state.difficulty == diff
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setDifficulty(diff) },
                            label = { Text(diff.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VioletAccent.copy(alpha = 0.24f),
                                selectedLabelColor = VioletAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = VioletAccent
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ball_sort_diff_${diff.name.lowercase()}")
                        )
                    }
                }

                CameraControlsBar(
                    currentPreset = activePreset,
                    orbitMode = orbitEnabled,
                    accentColor = VioletAccent,
                    onSelectPreset = { preset ->
                        activePreset = preset
                        orbitEnabled = false
                        scene3D.camera.applyPreset(preset)
                    },
                    onToggleOrbit = { orbitEnabled = !orbitEnabled },
                    onResetCamera = {
                        orbitEnabled = false
                        activePreset = CameraPreset.LOW_ANGLE
                        scene3D.camera.applyPreset(CameraPreset.LOW_ANGLE)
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
                            .testTag("ball_sort_3d_canvas"),
                        onTap = { sx, sy ->
                            val picked = scene3D.pickVialAtScreen(sx, sy) ?: return@ArcadeGLSurfaceView
                            soundFx.triggerHaptic(haptics)
                            viewModel.onVialTapped(picked, soundFx) { score, outcome, lvl, dur ->
                                onSaveRecovery(null)
                                onRecordMatch("${state.difficulty.label} Lv.$lvl", score, outcome, lvl, dur)
                            }
                        }
                    )

                    state.hintMove?.let { (fromIdx, toIdx) ->
                        Surface(
                            color = RoyalGold.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = "Hint: Move Tube #${fromIdx + 1} → Tube #${toIdx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF1A1200),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    this@Column.AnimatedVisibility(
                        visible = state.isSolved,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        GameResultBanner(
                            title = "Level ${state.level} Sorted!",
                            subtitle = "Completed in ${state.moves} moves",
                            scoreText = "Level ${state.level + 1} Unlocked",
                            accentColor = VioletAccent,
                            primaryActionLabel = "Next Level",
                            onPrimaryAction = { viewModel.nextLevel() },
                            onBackToHub = onBack
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.undoMove() },
                            enabled = state.undoStack.isNotEmpty() && !state.isSolved && state.activeTransfer == null,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ball_sort_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo Move",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Undo (${state.undoStack.size})")
                        }

                        OutlinedButton(
                            onClick = {
                                soundFx.triggerHaptic(haptics)
                                viewModel.requestHint()
                            },
                            enabled = state.hintsRemaining > 0 && !state.isSolved && state.activeTransfer == null,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ball_sort_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = "Hint Move",
                                tint = RoyalGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Hint (${state.hintsRemaining})", color = RoyalGold)
                        }

                        Button(
                            onClick = { viewModel.addExtraVial() },
                            enabled = !state.extraVialUsed && !state.isSolved && state.activeTransfer == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VioletAccent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ball_sort_add_vial_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddCircleOutline,
                                contentDescription = "Add Extra Vial",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.extraVialUsed) "Added" else "+1 Tube", fontWeight = FontWeight.Bold)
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
