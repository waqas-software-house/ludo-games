package com.example.games.carrom

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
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
import com.example.ui.hub.ArcadeQuickSettingsDialog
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
    soundEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    recoverySnapshot: MatchRecoverySnapshot? = null,
    savedRecoverySnapshot: MatchRecoverySnapshot? = recoverySnapshot,
    initialManualPlayers: Int? = null,
    openSetupInitially: Boolean = false,
    launchNonce: Long = 0L,
    onUpdateSettings: (ArcadeSettings) -> Unit = {},
    onToggleAudio: (sound: Boolean, haptics: Boolean) -> Unit = { _, _ -> },
    onSaveRecovery: (MatchRecoverySnapshot?) -> Unit = {},
    onBack: () -> Unit,
    onRecordMatch: (modeLabel: String, score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit,
    viewModel: CarromViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val soundFx = LocalSoundFx.current
    val haptics = LocalHapticFeedback.current

    var showSetupDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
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
        strikerRgb = state.activeSeat.seatColor.rgb,
        isHumanTurn = state.isHumanTurn,
        isShooting = state.isShooting,
        dragPullWorld = dragPullBoard,
        shotPowerPct = state.shotPowerPct,
        sparkEvents = state.sparkEvents
    )

    LaunchedEffect(launchNonce) {
        when {
            initialManualPlayers != null -> {
                viewModel.startManualPlayers(initialManualPlayers)
            }
            openSetupInitially -> {
                viewModel.startManualPlayers(2)
                showSetupDialog = true
            }
            recoverySnapshot != null -> {
                viewModel.restoreFromRecovery(recoverySnapshot)
            }
        }
    }

    LaunchedEffect(state.matchNonce, state.turnNonce, state.currentSeatIndex, state.isShooting, state.winnerTeam) {
        viewModel.triggerAiTurnIfNeeded(soundFx) { score, outcome, dur ->
            onSaveRecovery(null)
            onRecordMatch(state.matchConfig.title, score, outcome, dur)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
        }
    }

    BackHandler {
        viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
        onBack()
    }

    CinematicStudioStage(accentColor = state.activeSeat.seatColor.composeColor, is3DActive = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GameTopBar(
                title = "Carrom Board 3D",
                subtitle = "${state.matchConfig.title} • ${state.activeSeat.name}",
                accentColor = state.activeSeat.seatColor.composeColor,
                onBack = {
                    viewModel.buildRecoverySnapshot()?.let(onSaveRecovery)
                    onBack()
                },
                onRestart = {
                    onSaveRecovery(null)
                    viewModel.startCustomGame(state.matchConfig)
                },
                onNewGame = {
                    onSaveRecovery(null)
                    viewModel.startCustomGame(state.matchConfig)
                },
                canResume = savedRecoverySnapshot != null,
                onResumeMatch = {
                    savedRecoverySnapshot?.let { viewModel.restoreFromRecovery(it) }
                },
                onOpenSettings = { showSettingsDialog = true },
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Mode chips with explicit 2P / 3P / 4P Manual + AI + Players Studio
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val quickModes = listOf(
                        Triple("2P Manual", state.activeSeats.size == 2 && state.mode == CarromMode.PASS_AND_PLAY, "carrom_mode_manual_2p") to {
                            viewModel.startManualPlayers(2)
                        },
                        Triple("3P Manual", state.activeSeats.size == 3 && state.activeSeats.all { it.effectiveIsHuman }, "carrom_mode_manual_3p") to {
                            viewModel.startManualPlayers(3)
                        },
                        Triple("4P Doubles", state.activeSeats.size == 4 && state.mode == CarromMode.DOUBLES_4P, "carrom_mode_manual_4p") to {
                            viewModel.startManualPlayers(4)
                        },
                        Triple("2P vs AI", state.mode == CarromMode.FREESTYLE_AI, "carrom_mode_ai_2p") to {
                            viewModel.startNewGame(CarromMode.FREESTYLE_AI, state.matchConfig.difficulty)
                        },
                        Triple("4P vs AI", state.mode == CarromMode.DOUBLES_AI && state.activeSeats.size == 4, "carrom_mode_ai_4p") to {
                            viewModel.startNewGame(CarromMode.DOUBLES_AI, state.matchConfig.difficulty)
                        }
                    )
                    items(quickModes.size) { idx ->
                        val (info, onClick) = quickModes[idx]
                        val (label, sel, tag) = info
                        Surface(
                            color = if (sel) EmeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (sel) EmeraldAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onClick)
                                .testTag(tag)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    item {
                        Surface(
                            color = EmeraldAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showSetupDialog = true }
                                .testTag("carrom_setup_chip")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = "Players Studio",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Active Seat Turn Roster (Name, Avatar, Color, Manual/AI)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.activeSeats.forEachIndexed { idx, seat ->
                        val isTurn = idx == (state.currentSeatIndex % state.activeSeats.size) && state.winnerTeam == null
                        val seatColor = seat.seatColor.composeColor
                        Surface(
                            color = if (isTurn) seatColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isTurn) 1.6.dp else 1.dp,
                                color = if (isTurn) seatColor else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("carrom_seat_pill_${seat.seatNumber}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(seatColor)
                                )
                                Icon(
                                    imageVector = com.example.ui.hub.avatarVectorIcon(seat.avatar),
                                    contentDescription = seat.avatar.label,
                                    tint = seatColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = seat.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (seat.effectiveIsHuman) "Manual" else "AI"} • ${if (seat.team == 1) "Ivory" else "Onyx"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = seatColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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
                        .fillMaxWidth(),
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
                                        onSaveRecovery(null)
                                        onRecordMatch(state.matchConfig.title, score, outcome, dur)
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
                            onPrimaryAction = {
                                onSaveRecovery(null)
                                viewModel.startCustomGame(state.matchConfig)
                            },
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = com.example.ui.hub.avatarVectorIcon(state.activeSeat.avatar),
                                contentDescription = state.activeSeat.avatar.label,
                                tint = state.activeSeat.seatColor.composeColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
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
                                        onSaveRecovery(null)
                                        onRecordMatch(state.matchConfig.title, score, outcome, dur)
                                    }
                                },
                                enabled = state.isHumanTurn && !state.isShooting && state.winnerTeam == null,
                                colors = ButtonDefaults.buttonColors(containerColor = state.activeSeat.seatColor.composeColor, contentColor = Color(0xFF0A0F1F)),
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
            settings = settings,
            onDismiss = { showSetupDialog = false },
            onConfirm = { newCfg ->
                showSetupDialog = false
                onSaveRecovery(null)
                viewModel.startCustomGame(newCfg)
            }
        )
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
