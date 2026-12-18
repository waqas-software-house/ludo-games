package com.example.games.bubble

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Whatshot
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.VioletAccent

@Composable
fun BubbleScreen(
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
    val viewModel: BubbleViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    val scene3D = remember { Bubble3DScene() }
    var activePreset by remember { mutableStateOf(CameraPreset.CINEMATIC_3D) }
    var orbitEnabled by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(launchNonce) {
        if (recoverySnapshot != null && dailySeed == null) {
            viewModel.restoreFromRecovery(recoverySnapshot)
        } else if (dailySeed != null) {
            viewModel.startNewGame(dailySeed)
        }
    }

    LaunchedEffect(
        state.grid,
        state.currentBubble,
        state.nextBubble,
        state.aimAngleRad,
        state.activePowerUp,
        state.flyingBubble,
        state.burstEvents,
        state.gameOver,
        state.levelCleared
    ) {
        scene3D.renderState = Bubble3DRenderState(
            grid = state.grid,
            currentBubble = state.currentBubble,
            nextBubble = state.nextBubble,
            aimAngleRad = state.aimAngleRad,
            activePowerUp = state.activePowerUp,
            flyingBubble = state.flyingBubble,
            burstEvents = state.burstEvents,
            gameOver = state.gameOver,
            levelCleared = state.levelCleared
        )
    }

    DisposableEffect(Unit) {
        onDispose { onSaveRecovery(viewModel.buildRecoverySnapshot()) }
    }

    BackHandler {
        onSaveRecovery(viewModel.buildRecoverySnapshot())
        onBack()
    }

    val reportResult: (Long, MatchOutcome, Long, Long) -> Unit = { score, outcome, level, dur ->
        onSaveRecovery(null)
        onRecordMatch(if (state.isDailyChallenge) "Daily Lv.$level" else "Level $level", score, outcome, level, dur)
    }

    CinematicStudioStage(
        accentColor = ArcadeCyan,
        is3DActive = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = if (state.isDailyChallenge) "Daily Bubble 3D" else "Bubble Shooter",
                subtitle = "Level ${state.level} • ${activePreset.label}",
                accentColor = ArcadeCyan,
                onBack = {
                    onSaveRecovery(viewModel.buildRecoverySnapshot())
                    onBack()
                },
                onRestart = { viewModel.startNewGame(state.dailySeed) },
                onNewGame = {
                    onSaveRecovery(null)
                    viewModel.startNewGame(null)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScorePill(
                        label = "Score",
                        value = "${state.score}",
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Level",
                        value = "${state.level}",
                        accent = ArcadeCyan,
                        modifier = Modifier.weight(0.75f)
                    )
                    ScorePill(
                        label = "Drop In",
                        value = "${state.shotsUntilDescent} shots",
                        accent = if (state.shotsUntilDescent <= 2) CrimsonAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Power-up Selector Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PowerUpChip(
                        label = "Bomb (${state.bombCharges})",
                        icon = Icons.Rounded.Whatshot,
                        selected = state.activePowerUp == BubblePowerUp.BOMB,
                        enabled = state.bombCharges > 0,
                        accent = RoyalGold,
                        testTag = "bubble_power_bomb",
                        onClick = { viewModel.selectPowerUp(BubblePowerUp.BOMB) }
                    )
                    PowerUpChip(
                        label = "Prism (${state.rainbowCharges})",
                        icon = Icons.Rounded.AutoAwesome,
                        selected = state.activePowerUp == BubblePowerUp.RAINBOW,
                        enabled = state.rainbowCharges > 0,
                        accent = VioletAccent,
                        testTag = "bubble_power_prism",
                        onClick = { viewModel.selectPowerUp(BubblePowerUp.RAINBOW) }
                    )
                    PowerUpChip(
                        label = "Laser (${state.laserCharges})",
                        icon = Icons.Rounded.Bolt,
                        selected = state.activePowerUp == BubblePowerUp.LASER,
                        enabled = state.laserCharges > 0,
                        accent = ArcadeCyan,
                        testTag = "bubble_power_laser",
                        onClick = { viewModel.selectPowerUp(BubblePowerUp.LASER) }
                    )
                }

                CameraControlsBar(
                    currentPreset = activePreset,
                    orbitMode = orbitEnabled,
                    accentColor = ArcadeCyan,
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
                            .testTag("bubble_arena_canvas"),
                        onTap = { sx, sy ->
                            scene3D.screenToArena(sx, sy)?.let { (ax, ay) ->
                                viewModel.updateAimFromArenaPoint(ax, ay)
                                soundFx.triggerHaptic(haptics)
                                viewModel.shoot(soundFx, reportResult)
                            }
                        },
                        onDragStart = { sx, sy ->
                            scene3D.screenToArena(sx, sy)?.let { (ax, ay) ->
                                viewModel.updateAimFromArenaPoint(ax, ay)
                            }
                        },
                        onDragMove = { sx, sy ->
                            scene3D.screenToArena(sx, sy)?.let { (ax, ay) ->
                                viewModel.updateAimFromArenaPoint(ax, ay)
                            }
                        },
                        onDragEnd = { _, _ ->
                            soundFx.triggerHaptic(haptics)
                            viewModel.shoot(soundFx, reportResult)
                        }
                    )

                    if (state.lastComboText != null && !state.levelCleared && !state.gameOver) {
                        Surface(
                            color = RoyalGold.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = state.lastComboText ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF1A1200),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    this@Column.AnimatedVisibility(
                        visible = state.levelCleared || state.gameOver,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        if (state.levelCleared) {
                            GameResultBanner(
                                title = "Level ${state.level} Cleared!",
                                subtitle = "All 3D orbs popped cleanly",
                                scoreText = "Score: ${state.score}",
                                accentColor = ArcadeCyan,
                                primaryActionLabel = "Next Level",
                                onPrimaryAction = { viewModel.nextLevel() },
                                onBackToHub = onBack
                            )
                        } else {
                            GameResultBanner(
                                title = "Board Overflowed",
                                subtitle = "Bubbles crossed the danger line",
                                scoreText = "Final Score: ${state.score}",
                                accentColor = CrimsonAccent,
                                primaryActionLabel = "Try Again",
                                onPrimaryAction = { viewModel.startNewGame(state.dailySeed) },
                                onBackToHub = onBack
                            )
                        }
                    }
                }

                // Bottom Cannon Controls: Next Preview + Power Charge + Swap + Shoot
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(state.nextBubble.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(state.nextBubble.highlight.copy(alpha = 0.75f))
                                )
                            }
                            Column {
                                Text(
                                    text = "NEXT • CHARGE ${state.powerChargePct}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (state.activePowerUp == BubblePowerUp.NONE) {
                                        "Drag or tap 3D arena"
                                    } else {
                                        "${state.activePowerUp.label} Armed"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.swapBubbles() },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("bubble_swap_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Swap Bubble",
                                    tint = ArcadeCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Swap", color = MaterialTheme.colorScheme.onSurface)
                            }

                            Button(
                                onClick = {
                                    soundFx.triggerHaptic(haptics)
                                    viewModel.shoot(soundFx, reportResult)
                                },
                                enabled = state.flyingBubble == null && !state.gameOver && !state.levelCleared,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ArcadeCyan,
                                    contentColor = Color(0xFF001C29)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("bubble_shoot_button")
                            ) {
                                Text("Fire", fontWeight = FontWeight.Bold)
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

@Composable
private fun PowerUpChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(16.dp)
            )
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.24f),
            selectedLabelColor = accent,
            selectedLeadingIconColor = accent
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = accent
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    )
}
