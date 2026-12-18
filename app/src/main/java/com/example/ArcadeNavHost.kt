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

    val navController = rememberNavController()
    val displayName = (profileState as? UiState.Success)?.data?.displayName ?: initialDisplayName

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
                onLaunchGame = { game, recover, dailySeed, isCupMatch ->
                    launchRecoverGame = if (recover) game else null
                    launchDailySeed = dailySeed
                    launchCupGame = if (isCupMatch) game else null
                    val route = when (game) {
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
            val recovery = if (launchRecoverGame == GameKey.LUDO) recoverySnapshots[GameKey.LUDO] else null
            LudoScreen(
                settings = settings,
                recoverySnapshot = recovery,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.LUDO)
                },
                onBack = {
                    launchCupGame = null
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
            val recovery = if (launchRecoverGame == GameKey.CARROM) recoverySnapshots[GameKey.CARROM] else null
            CarromScreen(
                settings = settings,
                recoverySnapshot = recovery,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.CARROM)
                },
                onBack = {
                    launchCupGame = null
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
            val recovery = if (launchRecoverGame == GameKey.BUBBLE) recoverySnapshots[GameKey.BUBBLE] else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.BUBBLE }
            BubbleScreen(
                settings = settings,
                dailySeed = daily,
                recoverySnapshot = recovery,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.BUBBLE)
                },
                onBack = { navController.popBackStack() },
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
            val recovery = if (launchRecoverGame == GameKey.BALL_SORT) recoverySnapshots[GameKey.BALL_SORT] else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.BALL_SORT }
            BallSortScreen(
                settings = settings,
                dailySeed = daily,
                recoverySnapshot = recovery,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.BALL_SORT)
                },
                onBack = { navController.popBackStack() },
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
            val recovery = if (launchRecoverGame == GameKey.CASUAL_2048) recoverySnapshots[GameKey.CASUAL_2048] else null
            val daily = launchDailySeed?.takeIf { arcadeViewModel.dailyChallenge.gameKey == GameKey.CASUAL_2048 }
            Casual2048Screen(
                settings = settings,
                dailySeed = daily,
                recoverySnapshot = recovery,
                onSaveRecovery = { snap ->
                    if (snap != null) arcadeViewModel.saveRecoverySnapshot(snap)
                    else arcadeViewModel.clearRecoverySnapshot(GameKey.CASUAL_2048)
                },
                onBack = {
                    launchCupGame = null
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
