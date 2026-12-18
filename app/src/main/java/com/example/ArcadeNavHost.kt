package com.example

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.audio.LocalSoundFx
import com.example.auth.signOut
import com.example.data.ArcadeRepository
import com.example.data.GameKey
import com.example.data.LocalArcadeStore
import com.example.data.UiState
import com.example.games.ballsort.BallSortScreen
import com.example.games.bubble.BubbleScreen
import com.example.games.carrom.CarromScreen
import com.example.games.casual2048.Casual2048Screen
import com.example.games.ludo.LudoScreen
import com.example.games.online.OnlineArenaScreen
import com.example.ui.hub.ArcadeHubScreen
import com.example.viewmodel.ArcadeViewModel
import com.google.firebase.firestore.FirebaseFirestore

object ArcadeRoutes {
    const val HUB = "hub"
    const val LUDO = "ludo"
    const val CARROM = "carrom"
    const val BUBBLE = "bubble"
    const val BALL_SORT = "ball_sort"
    const val CASUAL_2048 = "casual_2048"
    const val ONLINE_ARENA = "online_arena"
}

@Composable
fun ArcadeNavHost(
    localStore: LocalArcadeStore,
    currentUserId: String?,
    initialDisplayName: String,
    onRequireOnlineAuth: () -> Unit,
    onSwitchToOffline: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val soundFx = LocalSoundFx.current

    val repository = remember(currentUserId, context) {
        if (currentUserId != null) {
            val databaseId = context.getString(R.string.firestore_database_id)
            ArcadeRepository(FirebaseFirestore.getInstance(databaseId))
        } else {
            null
        }
    }

    val arcadeViewModel: ArcadeViewModel = viewModel(
        key = currentUserId ?: "offline",
        factory = viewModelFactory {
            initializer {
                checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing from CreationExtras" }
                ArcadeViewModel(
                    repository = repository,
                    localStore = localStore,
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val settings by arcadeViewModel.settingsState.collectAsStateWithLifecycle()
    val profileState by arcadeViewModel.profileState.collectAsStateWithLifecycle()
    val statsState by arcadeViewModel.gameStatsState.collectAsStateWithLifecycle()
    val historyState by arcadeViewModel.matchHistoryState.collectAsStateWithLifecycle()
    val waitingRoomsState by arcadeViewModel.waitingRoomsState.collectAsStateWithLifecycle()
    val myRoomsState by arcadeViewModel.myRoomsState.collectAsStateWithLifecycle()
    val incomingInvitesState by arcadeViewModel.incomingInvitesState.collectAsStateWithLifecycle()
    val leaderboardState by arcadeViewModel.leaderboardState.collectAsStateWithLifecycle()
    val recoverySnapshots by arcadeViewModel.recoverySnapshots.collectAsStateWithLifecycle()
    val tournamentState by arcadeViewModel.tournamentState.collectAsStateWithLifecycle()
    val dailyCompletedToday by arcadeViewModel.dailyCompletedToday.collectAsStateWithLifecycle()
    val statusMessage by arcadeViewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(profileState) {
        val prof = (profileState as? UiState.Success)?.data
        if (prof != null) {
            soundFx.soundEnabled = prof.soundEnabled
            soundFx.hapticsEnabled = prof.hapticsEnabled
        }
    }

    var launchRecoverGame by remember { mutableStateOf<GameKey?>(null) }
    var launchDailySeed by remember { mutableStateOf<Int?>(null) }
    var launchCupGame by remember { mutableStateOf<GameKey?>(null) }
    var launchManualPlayers by remember { mutableStateOf<Int?>(null) }
    var launchOpenSetup by remember { mutableStateOf(false) }
    var launchNonce by remember { mutableStateOf(0L) }

    var soundPref by remember { mutableStateOf(soundFx.soundEnabled) }
    var hapticsPref by remember { mutableStateOf(soundFx.hapticsEnabled) }

    LaunchedEffect(profileState) {
        val prof = (profileState as? UiState.Success)?.data
        if (prof != null) {
            soundFx.soundEnabled = prof.soundEnabled
            soundFx.hapticsEnabled = prof.hapticsEnabled
            soundPref = prof.soundEnabled
            hapticsPref = prof.hapticsEnabled
        }
    }

    val navController = rememberNavController()
    val profile = (profileState as? UiState.Success)?.data
    val displayName = profile?.displayName ?: initialDisplayName

    val toggleAudio: (Boolean, Boolean) -> Unit = { sound, haptics ->
        soundFx.soundEnabled = sound
        soundFx.hapticsEnabled = haptics
        soundPref = sound
        hapticsPref = haptics
        arcadeViewModel.updatePreferences(
            displayName = displayName,
            avatarColor = profile?.avatarColor ?: "amber",
            soundEnabled = sound,
            hapticsEnabled = haptics,
            avatarIcon = settings.avatarIcon,
            boardTheme = settings.boardTheme
        )
    }

    fun clearLaunchFlags() {
        launchRecoverGame = null
        launchDailySeed = null
        launchCupGame = null
        launchManualPlayers = null
        launchOpenSetup = false
    }

    fun modeWithContext(gameKey: GameKey, baseLabel: String, wasDaily: Boolean): String = buildString {
        append(baseLabel)
        if (wasDaily) append(" • Daily")
        if (launchCupGame == gameKey) append(" • Royal Cup")
    }

    NavHost(
        navController = navController,
        startDestination = ArcadeRoutes.HUB
    ) {
        composable(ArcadeRoutes.HUB) {
            ArcadeHubScreen(
                environmentMode = arcadeViewModel.environmentMode,
                currentUserId = currentUserId,
                settings = settings,
                profileState = profileState,
                statsState = statsState,
                historyState = historyState,
                recoverySnapshots = recoverySnapshots,
                dailyChallenge = arcadeViewModel.dailyChallenge,
                dailyCompletedToday = dailyCompletedToday,
                leaderboardState = leaderboardState,
                tournamentState = tournamentState,
                statusMessage = statusMessage,
                onClearStatusMessage = arcadeViewModel::clearStatusMessage,
                onLaunchGame = { opts ->
                    launchRecoverGame = if (opts.recover) opts.gameKey else null
                    launchDailySeed = opts.dailySeed
                    launchCupGame = if (opts.isCupMatch) opts.gameKey else null
                    launchManualPlayers = opts.manualPlayers
                    launchOpenSetup = opts.openPlayerSetup
                    launchNonce += 1L
                    val route = when (opts.gameKey) {
                        GameKey.LUDO -> ArcadeRoutes.LUDO
                        GameKey.CARROM -> ArcadeRoutes.CARROM
                        GameKey.BUBBLE -> ArcadeRoutes.BUBBLE
                        GameKey.BALL_SORT -> ArcadeRoutes.BALL_SORT
                        GameKey.CASUAL_2048 -> ArcadeRoutes.CASUAL_2048
                    }
                    navController.navigate(route)
                },
                onDiscardRecovery = arcadeViewModel::clearRecoverySnapshot,
                onOpenOnlineArena = {
                    navController.navigate(ArcadeRoutes.ONLINE_ARENA)
                },
                onStartTournament = arcadeViewModel::startTournament,
                onResetTournament = arcadeViewModel::clearTournament,
                onSavePreferences = { name, color, sound, haptics, avatarIcon, boardTheme ->
                    soundFx.soundEnabled = sound
                    soundFx.hapticsEnabled = haptics
                    soundPref = sound
                    hapticsPref = haptics
                    arcadeViewModel.updatePreferences(name, color, sound, haptics, avatarIcon, boardTheme)
                },
                onUpdateSettings = arcadeViewModel::updateSettings,
                onGoOnlineSignIn = onRequireOnlineAuth,
                onSignOut = {
                    signOut(credentialManager, scope) {
                        onSwitchToOffline()
                    }
                }
            )
        }

        composable(ArcadeRoutes.ONLINE_ARENA) {
            OnlineArenaScreen(
                settings = settings,
                environmentMode = arcadeViewModel.environmentMode,
                currentUserId = currentUserId,
                displayName = displayName,
                repository = repository,
                waitingRoomsState = waitingRoomsState,
                myRoomsState = myRoomsState,
                incomingInvitesState = incomingInvitesState,
                onCreateRoom = arcadeViewModel::createOnlineRoom,
                onJoinRoom = arcadeViewModel::joinOnlineRoom,
                onSendFriendInvite = arcadeViewModel::sendFriendInvite,
                onRespondInvite = arcadeViewModel::respondInvite,
                onRecordOnlineMatch = { gameKey, score, outcome ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = gameKey,
                        modeLabel = "Live Online",
                        score = score,
                        outcome = outcome
                    )
                },
                onRequireOnlineAuth = onRequireOnlineAuth,
                onBack = { navController.popBackStack() }
            )
        }

        composable(ArcadeRoutes.LUDO) {
            val savedSnap = recoverySnapshots[GameKey.LUDO]
            val recovery = if (launchRecoverGame == GameKey.LUDO) savedSnap else null
            LudoScreen(
                settings = settings,
                soundEnabled = soundPref,
                hapticsEnabled = hapticsPref,
                recoverySnapshot = recovery,
                savedRecoverySnapshot = savedSnap,
                initialManualPlayers = launchManualPlayers,
                openSetupInitially = launchOpenSetup,
                launchNonce = launchNonce,
                onUpdateSettings = arcadeViewModel::updateSettings,
                onToggleAudio = toggleAudio,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.LUDO)
                },
                onBack = {
                    clearLaunchFlags()
                    navController.popBackStack()
                },
                onRecordMatch = { modeLabel, score, outcome, durationSec ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = GameKey.LUDO,
                        modeLabel = modeWithContext(GameKey.LUDO, modeLabel, wasDaily = false),
                        score = score,
                        outcome = outcome,
                        durationSeconds = durationSec
                    )
                    launchCupGame = null
                }
            )
        }

        composable(ArcadeRoutes.CARROM) {
            val savedSnap = recoverySnapshots[GameKey.CARROM]
            val recovery = if (launchRecoverGame == GameKey.CARROM) savedSnap else null
            CarromScreen(
                settings = settings,
                soundEnabled = soundPref,
                hapticsEnabled = hapticsPref,
                recoverySnapshot = recovery,
                savedRecoverySnapshot = savedSnap,
                initialManualPlayers = launchManualPlayers,
                openSetupInitially = launchOpenSetup,
                launchNonce = launchNonce,
                onUpdateSettings = arcadeViewModel::updateSettings,
                onToggleAudio = toggleAudio,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.CARROM)
                },
                onBack = {
                    clearLaunchFlags()
                    navController.popBackStack()
                },
                onRecordMatch = { modeLabel, score, outcome, durationSec ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = GameKey.CARROM,
                        modeLabel = modeWithContext(GameKey.CARROM, modeLabel, wasDaily = false),
                        score = score,
                        outcome = outcome,
                        durationSeconds = durationSec
                    )
                    launchCupGame = null
                }
            )
        }

        composable(ArcadeRoutes.BUBBLE) {
            val savedSnap = recoverySnapshots[GameKey.BUBBLE]
            val recovery = if (launchRecoverGame == GameKey.BUBBLE) savedSnap else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.BUBBLE }
            BubbleScreen(
                settings = settings,
                soundEnabled = soundPref,
                hapticsEnabled = hapticsPref,
                dailySeed = daily,
                recoverySnapshot = recovery,
                savedRecoverySnapshot = savedSnap,
                launchNonce = launchNonce,
                onUpdateSettings = arcadeViewModel::updateSettings,
                onToggleAudio = toggleAudio,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.BUBBLE)
                },
                onBack = {
                    clearLaunchFlags()
                    navController.popBackStack()
                },
                onRecordMatch = { modeLabel, score, outcome, level, durationSec ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = GameKey.BUBBLE,
                        modeLabel = modeWithContext(GameKey.BUBBLE, modeLabel, wasDaily = daily != null),
                        score = score,
                        outcome = outcome,
                        levelReached = level,
                        durationSeconds = durationSec
                    )
                }
            )
        }

        composable(ArcadeRoutes.BALL_SORT) {
            val savedSnap = recoverySnapshots[GameKey.BALL_SORT]
            val recovery = if (launchRecoverGame == GameKey.BALL_SORT) savedSnap else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.BALL_SORT }
            BallSortScreen(
                settings = settings,
                soundEnabled = soundPref,
                hapticsEnabled = hapticsPref,
                dailySeed = daily,
                recoverySnapshot = recovery,
                savedRecoverySnapshot = savedSnap,
                launchNonce = launchNonce,
                onUpdateSettings = arcadeViewModel::updateSettings,
                onToggleAudio = toggleAudio,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.BALL_SORT)
                },
                onBack = {
                    clearLaunchFlags()
                    navController.popBackStack()
                },
                onRecordMatch = { modeLabel, score, outcome, level, durationSec ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = GameKey.BALL_SORT,
                        modeLabel = modeWithContext(GameKey.BALL_SORT, modeLabel, wasDaily = daily != null),
                        score = score,
                        outcome = outcome,
                        levelReached = level,
                        durationSeconds = durationSec
                    )
                }
            )
        }

        composable(ArcadeRoutes.CASUAL_2048) {
            val savedSnap = recoverySnapshots[GameKey.CASUAL_2048]
            val recovery = if (launchRecoverGame == GameKey.CASUAL_2048) savedSnap else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.CASUAL_2048 }
            Casual2048Screen(
                settings = settings,
                soundEnabled = soundPref,
                hapticsEnabled = hapticsPref,
                dailySeed = daily,
                recoverySnapshot = recovery,
                savedRecoverySnapshot = savedSnap,
                launchNonce = launchNonce,
                onUpdateSettings = arcadeViewModel::updateSettings,
                onToggleAudio = toggleAudio,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.CASUAL_2048)
                },
                onBack = {
                    clearLaunchFlags()
                    navController.popBackStack()
                },
                onRecordMatch = { modeLabel, score, outcome, durationSec ->
                    arcadeViewModel.recordMatchResult(
                        gameKey = GameKey.CASUAL_2048,
                        modeLabel = modeWithContext(GameKey.CASUAL_2048, modeLabel, wasDaily = daily != null),
                        score = score,
                        outcome = outcome,
                        durationSeconds = durationSec
                    )
                    launchCupGame = null
                }
            )
        }
    }
}
