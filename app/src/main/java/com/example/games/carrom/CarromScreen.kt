package com.example.games.carrom

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.ui.hub.ScorePill
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CarromQueenRed
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold
import kotlin.math.hypot

@Composable
fun CarromScreen(
    settings: ArcadeSettings = ArcadeSettings(),
    recoverySnapshot: MatchRecoverySnapshot? = null,
    onSaveRecovery: (MatchRecoverySnapshot) -> Unit = {},
    onBack: () -> Unit,
    onRecordMatch: (modeLabel: String, score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit,
    viewModel: CarromViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    var showSetupDialog by remember { mutableStateOf(false) }
    var orbitMode by remember { mutableStateOf(false) }
    var cameraPreset by remember { mutableStateOf(CameraPreset.CINEMATIC_3D) }
    var dragPullBoard by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    val scene = remember { Carrom3DScene() }
    val (sx, sy) = state.strikerCoords
    scene.renderState = Carrom3DRenderState(
        pieces = state.pieces,
        strikerX = sx,
        strikerY = sy,
        activeSide = state.activeSeat.side,
        isHumanTurn = state.isHumanTurn,
        isShooting = state.isShooting,
        dragPullWorld = dragPullBoard,
        shotPowerPct = state.shotPowerPct,
        sparkEvents = state.sparkEvents
    )

    LaunchedEffect(recoverySnapshot) {
        if (recoverySnapshot != null && state.turnCount == 0 && state.winnerTeam == null) {
            viewModel.restoreFromRecovery(recoverySnapshot)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
        }
    }

    CinematicStudioStage(accentColor = EmeraldAccent, is3DActive = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "Carrom Board 3D",
                subtitle = "${state.mode.label} • ${state.activeSeat.name}",
                accentColor = EmeraldAccent,
                onBack = {
                    viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
                    onBack()
                },
                onRestart = { viewModel.startCustomGame(state.matchConfig) },
                actions = {
                    IconButton(
                        onClick = { showSetupDialog = true },
                        modifier = Modifier.testTag("carrom_setup_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Match Setup", tint = RoyalGold)
                    }
                }
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Mode chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(CarromMode.FREESTYLE_AI, CarromMode.PASS_AND_PLAY, CarromMode.DOUBLES_4P).forEach { m ->
                        val sel = state.mode == m
                        Surface(
                            color = if (sel) EmeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (sel) EmeraldAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.startNewGame(m, state.matchConfig.difficulty) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = m.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Scores
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScorePill(
                        label = state.p1Name,
                        value = "${state.team1Score} pts",
                        accent = if (state.activeSeat.team == 1) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Queen",
                        value = when {
                            state.queenOwnerTeam == 1 -> "T1"
                            state.queenOwnerTeam == 2 -> "T2"
                            state.queenPendingTeam != null -> "Cover!"
                            else -> "Center"
                        },
                        accent = CarromQueenRed
                    )
                    ScorePill(
                        label = state.p2Name,
                        value = "${state.team2Score} pts",
                        accent = if (state.activeSeat.team == 2) ArcadeCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                CameraControlsBar(
                    currentPreset = cameraPreset,
                    orbitMode = orbitMode,
                    accentColor = EmeraldAccent,
                    onSelectPreset = {
                        cameraPreset = it
                        scene.camera.applyPreset(it)
                    },
                    onToggleOrbit = { orbitMode = !orbitMode },
                    onResetCamera = { scene.camera.reset() }
                )

                // OpenGL ES 3.0 3D Board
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
                            .testTag("carrom_3d_viewport"),
                        onDragStart = { screenX, screenY ->
                            if (!state.isHumanTurn || state.isShooting || state.winnerTeam != null) return@ArcadeGLSurfaceView
                            val boardPt = scene.screenToBoard(screenX, screenY) ?: return@ArcadeGLSurfaceView
                            val (curX, curY) = state.strikerCoords
                            if (hypot(boardPt.first - curX, boardPt.second - curY) < 165f) {
                                dragPullBoard = boardPt
                            }
                        },
                        onDragMove = { screenX, screenY ->
                            if (dragPullBoard != null) {
                                dragPullBoard = scene.screenToBoard(screenX, screenY)
                            }
                        },
                        onDragEnd = { _, _ ->
                            val pull = dragPullBoard
                            dragPullBoard = null
                            if (pull != null) {
                                val (curX, curY) = state.strikerCoords
                                val dx = curX - pull.first
                                val dy = curY - pull.second
                                val pullDist = hypot(dx, dy)
                                if (pullDist > 26f) {
                                    soundFx.triggerHaptic(haptics, heavy = true)
                                    val speed = ((pullDist / 16f) * (0.65f + state.shotPowerPct * 0.65f)).coerceIn(6f, 34f)
                                    viewModel.shootStriker(
                                        vx = (dx / pullDist) * speed,
                                        vy = (dy / pullDist) * speed,
                                        soundFx = soundFx
                                    ) { score, outcome, dur ->
                                        onRecordMatch(state.mode.label, score, outcome, dur)
                                    }
                                }
                            }
                        }
                    )

                    this@Column.AnimatedVisibility(
                        visible = state.winnerTeam != null,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        val winName = if (state.winnerTeam == 1) state.p1Name else state.p2Name
                        GameResultBanner(
                            title = "$winName Wins!",
                            subtitle = "Board cleared",
                            scoreText = "Score: ${state.team1Score} - ${state.team2Score}",
                            accentColor = EmeraldAccent,
                            primaryActionLabel = "Rematch",
                            onPrimaryAction = { viewModel.startCustomGame(state.matchConfig) },
                            onBackToHub = onBack
                        )
                    }
                }

                // Bottom Controls: Striker Baseline + Power Slider + Quick Center Shoot
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Aim", style = MaterialTheme.typography.labelSmall, color = RoyalGold)
                            Slider(
                                value = state.strikerPos,
                                onValueChange = { viewModel.setStrikerPos(it) },
                                valueRange = CarromPhysics.BASELINE_MIN..CarromPhysics.BASELINE_MAX,
                                enabled = state.isHumanTurn && !state.isShooting && state.winnerTeam == null,
                                colors = SliderDefaults.colors(thumbColor = ArcadeCyan, activeTrackColor = ArcadeCyan),
                                modifier = Modifier.weight(1f).testTag("carrom_striker_slider")
                            )
                            Text("Pow", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                            Slider(
                                value = state.shotPowerPct,
                                onValueChange = { viewModel.setShotPower(it) },
                                valueRange = 0.25f..1.0f,
                                enabled = state.isHumanTurn && !state.isShooting && state.winnerTeam == null,
                                colors = SliderDefaults.colors(thumbColor = EmeraldAccent, activeTrackColor = EmeraldAccent),
                                modifier = Modifier.weight(0.85f).testTag("carrom_power_slider")
                            )
                            Button(
                                onClick = {
                                    soundFx.triggerHaptic(haptics, heavy = true)
                                    viewModel.fireStraightWithPower(500f, 500f, soundFx) { score, outcome, dur ->
                                        onRecordMatch(state.mode.label, score, outcome, dur)
                                    }
                                },
                                enabled = state.isHumanTurn && !state.isShooting && state.winnerTeam == null,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color(0xFF0A0F1F)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(48.dp).testTag("carrom_shoot_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = "Shoot", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Hit", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetupDialog) {
        CarromSetupDialog(
            initialConfig = state.matchConfig,
            onDismiss = { showSetupDialog = false },
            onConfirm = { newCfg ->
                showSetupDialog = false
                viewModel.startCustomGame(newCfg)
            }
        )
    }
}

/** OpenGL ES 3.0 Carrom Board wrapper used by OnlineArenaScreen too. */
@Composable
fun CarromBoardCanvas(
    pieces: List<CarromPiece>,
    strikerX: Float,
    activePlayer: Int,
    isHumanTurn: Boolean,
    isShooting: Boolean,
    is3DView: Boolean,
    settings: ArcadeSettings = ArcadeSettings(),
    onShoot: (vx: Float, vy: Float) -> Unit
) {
    val scene = remember { Carrom3DScene() }
    var dragPullBoard by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val activeSide = if (activePlayer == 1) CarromBaselineSide.BOTTOM else CarromBaselineSide.TOP
    val strikerY = if (activePlayer == 1) CarromPhysics.BASELINE_BOTTOM_Y else CarromPhysics.BASELINE_TOP_Y

    scene.renderState = Carrom3DRenderState(
        pieces = pieces,
        strikerX = strikerX,
        strikerY = strikerY,
        activeSide = activeSide,
        isHumanTurn = isHumanTurn,
        isShooting = isShooting,
        dragPullWorld = dragPullBoard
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
        onDragStart = { sx, sy ->
            if (!isHumanTurn || isShooting) return@ArcadeGLSurfaceView
            val pt = scene.screenToBoard(sx, sy) ?: return@ArcadeGLSurfaceView
            if (hypot(pt.first - strikerX, pt.second - strikerY) < 165f) {
                dragPullBoard = pt
            }
        },
        onDragMove = { sx, sy ->
            if (dragPullBoard != null) {
                dragPullBoard = scene.screenToBoard(sx, sy)
            }
        },
        onDragEnd = { _, _ ->
            val pull = dragPullBoard
            dragPullBoard = null
            if (pull != null) {
                val dx = strikerX - pull.first
                val dy = strikerY - pull.second
                val dist = hypot(dx, dy)
                if (dist > 26f) {
                    val speed = (dist / 13.5f).coerceIn(6f, 34f)
                    onShoot((dx / dist) * speed, (dy / dist) * speed)
                }
            }
        }
    )
}
