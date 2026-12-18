package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiDifficulty
import com.example.data.ArcadeRepository
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.data.BoardTheme
import com.example.data.DailyChallenge
import com.example.data.FriendInvite
import com.example.data.GameKey
import com.example.data.GameStat
import com.example.data.LeaderboardEntry
import com.example.data.LocalArcadeStore
import com.example.data.MatchOutcome
import com.example.data.MatchRecord
import com.example.data.MatchRecoverySnapshot
import com.example.data.MatchRoom
import com.example.data.PlayEnvironmentMode
import com.example.data.PlayerProfile
import com.example.data.TournamentState
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ArcadeViewModel(
    private val repository: ArcadeRepository?,
    private val localStore: LocalArcadeStore,
    private val currentUserId: String?,
    initialDisplayName: String
) : ViewModel() {

    val environmentMode: PlayEnvironmentMode =
        if (currentUserId.isNullOrBlank()) PlayEnvironmentMode.OFFLINE else PlayEnvironmentMode.ONLINE

    val settingsState: StateFlow<ArcadeSettings> = localStore.settings
    val recoverySnapshots: StateFlow<Map<GameKey, MatchRecoverySnapshot>> = localStore.recoverySnapshots
    val tournamentState: StateFlow<TournamentState?> = localStore.tournamentState
    val dailyCompletedToday: StateFlow<Boolean> = localStore.dailyCompletedToday
    val dailyChallenge: DailyChallenge = localStore.getTodayDailyChallenge()

    val profileState: StateFlow<UiState<PlayerProfile?>> =
        if (currentUserId != null && repository != null) {
            repository.observeProfile(currentUserId)
                .map<PlayerProfile?, UiState<PlayerProfile?>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing player profile", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load player profile"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            localStore.profile
                .map<PlayerProfile?, UiState<PlayerProfile?>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        }

    val gameStatsState: StateFlow<UiState<Map<GameKey, GameStat>>> =
        if (currentUserId != null && repository != null) {
            repository.observeGameStats(currentUserId)
                .map<List<GameStat>, UiState<Map<GameKey, GameStat>>> { list ->
                    UiState.Success(list.associateBy { GameKey.fromId(it.gameKey) })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing game stats", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load game stats"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            localStore.stats
                .map<Map<GameKey, GameStat>, UiState<Map<GameKey, GameStat>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        }

    val matchHistoryState: StateFlow<UiState<List<MatchRecord>>> =
        if (currentUserId != null && repository != null) {
            repository.observeMatchHistory(currentUserId)
                .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing match history", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load match history"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            localStore.history
                .map<List<MatchRecord>, UiState<List<MatchRecord>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        }

    val waitingRoomsState: StateFlow<UiState<List<MatchRoom>>> =
        if (currentUserId != null && repository != null) {
            repository.observeWaitingRooms()
                .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing waiting rooms", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load rooms"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            MutableStateFlow<UiState<List<MatchRoom>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val myRoomsState: StateFlow<UiState<List<MatchRoom>>> =
        if (currentUserId != null && repository != null) {
            repository.observeMyRooms(currentUserId)
                .map<List<MatchRoom>, UiState<List<MatchRoom>>> { list ->
                    UiState.Success(list.filter { it.status != "finished" })
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(UiState.Success(emptyList()))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))
        } else {
            MutableStateFlow<UiState<List<MatchRoom>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val incomingInvitesState: StateFlow<UiState<List<FriendInvite>>> =
        if (currentUserId != null && repository != null) {
            repository.observeIncomingInvites(currentUserId)
                .map<List<FriendInvite>, UiState<List<FriendInvite>>> { UiState.Success(it) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(UiState.Success(emptyList()))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))
        } else {
            MutableStateFlow<UiState<List<FriendInvite>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        if (currentUserId != null && repository != null) {
            repository.observeGlobalLeaderboard()
                .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(UiState.Error((firestoreError ?: error).message ?: "Leaderboard unavailable"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            kotlinx.coroutines.flow.combine(localStore.profile, localStore.stats) { prof, statsMap ->
                val p = prof ?: return@combine UiState.Success(emptyList())
                val best = statsMap.values.maxOfOrNull { it.highScore } ?: 0L
                UiState.Success(
                    listOf(
                        LeaderboardEntry(
                            userId = p.userId,
                            displayName = p.displayName,
                            avatarColor = p.avatarColor,
                            avatarIcon = p.avatarIcon,
                            arcadeXp = p.arcadeXp,
                            totalWins = p.totalWins,
                            totalMatchesPlayed = p.totalMatchesPlayed,
                            bestScore = best
                        )
                    )
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        if (currentUserId != null && repository != null) {
            viewModelScope.launch {
                val result = repository.ensureProfileExists(initialDisplayName)
                result.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Unable to initialize cloud profile"
                }
            }
        }
    }

    fun updateSettings(settings: ArcadeSettings) {
        localStore.updateSettings(settings)
    }

    fun saveRecoverySnapshot(snapshot: MatchRecoverySnapshot?) {
        if (snapshot != null) {
            localStore.saveRecoverySnapshot(snapshot)
        }
    }

    fun clearRecoverySnapshot(gameKey: GameKey) {
        localStore.clearRecoverySnapshot(gameKey)
    }

    fun startTournament(gameKey: GameKey, difficulty: AiDifficulty, playerName: String) {
        localStore.createTournament(gameKey, difficulty, playerName)
    }

    fun recordTournamentOutcome(playerWon: Boolean, score: Int) {
        localStore.recordTournamentPlayerMatchResult(playerWon, score)
    }

    fun clearTournament() {
        localStore.clearTournament()
    }

    fun recordMatchResult(
        gameKey: GameKey,
        modeLabel: String,
        score: Long,
        outcome: MatchOutcome,
        levelReached: Long = 1L,
        durationSeconds: Long = 0L
    ) {
        // Track local achievements, daily challenges, and recovery cleanup in both modes
        val unlocked = localStore.recordMatchResult(
            gameKey = gameKey,
            modeLabel = modeLabel,
            score = score,
            outcome = outcome,
            levelReached = levelReached,
            durationSeconds = durationSeconds
        )
        if (unlocked.isNotEmpty()) {
            _statusMessage.value = "Achievement Unlocked: ${unlocked.first().title} (+${unlocked.first().xpReward} XP)"
        }

        // Advance active tournament if this match was played for the tournament title
        val activeTourn = localStore.tournamentState.value
        if (activeTourn != null && activeTourn.championName == null && activeTourn.gameKey == gameKey &&
            modeLabel.contains("Cup", ignoreCase = true)
        ) {
            val won = outcome == MatchOutcome.WIN || outcome == MatchOutcome.COMPLETED
            localStore.recordTournamentPlayerMatchResult(won, score.toInt())
        }

        if (environmentMode == PlayEnvironmentMode.ONLINE && repository != null && currentUserId != null) {
            viewModelScope.launch {
                val result = repository.recordMatchResult(
                    gameKey = gameKey,
                    modeLabel = modeLabel,
                    score = score,
                    outcome = outcome,
                    levelReached = levelReached,
                    durationSeconds = durationSeconds,
                    unlockedAchievements = unlocked.map { it.id }
                )
                result.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Cloud score sync failed"
                }
            }
        }
    }

    fun updatePreferences(
        displayName: String,
        avatarColor: String,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
        avatarIcon: AvatarIcon = settingsState.value.avatarIcon,
        boardTheme: BoardTheme = settingsState.value.boardTheme
    ) {
        localStore.updatePreferences(displayName, avatarColor, soundEnabled, hapticsEnabled, avatarIcon, boardTheme)
        if (environmentMode == PlayEnvironmentMode.ONLINE && repository != null && currentUserId != null) {
            viewModelScope.launch {
                val result = repository.updateProfilePreferences(
                    displayName = displayName,
                    avatarColor = avatarColor,
                    soundEnabled = soundEnabled,
                    hapticsEnabled = hapticsEnabled,
                    avatarIcon = avatarIcon,
                    boardTheme = boardTheme
                )
                result.onSuccess {
                    _statusMessage.value = "Cloud profile saved"
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not save preferences"
                }
            }
        } else {
            _statusMessage.value = "Offline profile saved"
        }
    }

    fun createOnlineRoom(
        gameKey: GameKey,
        hostDisplayName: String,
        initialPayload: String,
        isPrivate: Boolean = false,
        invitedUids: List<String> = emptyList(),
        onRoomCreated: (String) -> Unit
    ) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.createMatchRoom(gameKey, hostDisplayName, initialPayload, isPrivate, invitedUids)
                .onSuccess { code -> onRoomCreated(code) }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not create room"
                }
        }
    }

    fun joinOnlineRoom(
        roomCode: String,
        guestDisplayName: String,
        onJoined: (MatchRoom) -> Unit
    ) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.joinMatchRoom(roomCode, guestDisplayName)
                .onSuccess { room -> onJoined(room) }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not join room"
                }
        }
    }

    fun sendFriendInvite(toUid: String, senderName: String, roomCode: String, gameKey: GameKey) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.sendFriendInvite(toUid, senderName, roomCode, gameKey)
                .onSuccess { _statusMessage.value = "Invite sent to friend for room #$roomCode" }
                .onFailure { err -> _statusMessage.value = err.localizedMessage ?: "Could not send invite" }
        }
    }

    fun respondInvite(invite: FriendInvite, accept: Boolean, guestName: String, onRoomJoined: (MatchRoom) -> Unit) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.respondFriendInvite(invite.id, accept)
            if (accept) {
                repo.joinMatchRoom(invite.roomCode, guestName)
                    .onSuccess { room -> onRoomJoined(room) }
                    .onFailure { err -> _statusMessage.value = err.localizedMessage ?: "Room unavailable" }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private companion object {
        const val TAG = "ArcadeViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
