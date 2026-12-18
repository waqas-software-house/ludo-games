package com.example.games.ludo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundFxManager
import com.example.data.AiDifficulty
import com.example.data.GameKey
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

data class LudoBurstEvent(
    val id: Long,
    val row: Float,
    val col: Float,
    val color: LudoColor
)

data class LudoUiState(
    val mode: LudoMode = LudoMode.FOUR_AI,
    val matchConfig: LudoMatchConfig = LudoMatchConfig.fromMode(LudoMode.FOUR_AI),
    val tokens: List<LudoToken> = emptyList(),
    val currentTurnIndex: Int = 0,
    val diceValue: Int = 6,
    val hasRolled: Boolean = false,
    val isRolling: Boolean = false,
    val isAnimatingMove: Boolean = false,
    val movingTokenKey: Pair<LudoColor, Int>? = null,
    val consecutiveSixes: Int = 0,
    val legalTokenIndices: Set<Int> = emptySet(),
    val statusText: String = "Ruby's turn — Roll the 3D dice!",
    val winner: LudoColor? = null,
    val capturesByPlayer: Map<LudoColor, Int> = emptyMap(),
    val turnCount: Int = 0,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false,
    val burstEvents: List<LudoBurstEvent> = emptyList(),
    val matchNonce: Long = 0L,
    val turnNonce: Long = 0L
) {
    val activeColors: List<LudoColor>
        get() = matchConfig.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }

    val currentTurnColor: LudoColor
        get() = activeColors[currentTurnIndex % activeColors.size]

    val currentSeat: LudoSeatConfig?
        get() = matchConfig.seatFor(currentTurnColor)

    val isCurrentHuman: Boolean
        get() = currentTurnColor in matchConfig.humanColors

    fun nameFor(color: LudoColor): String = matchConfig.nameFor(color)
}

class LudoViewModel : ViewModel() {
    private var matchCounter: Long = 1L
    private var scheduledBotKey: Long = -1L

    private val _state = MutableStateFlow(createInitialState(LudoMode.FOUR_AI, LudoMatchConfig.fromMode(LudoMode.FOUR_AI)))
    val state: StateFlow<LudoUiState> = _state.asStateFlow()

    private var botJob: Job? = null
    private var burstSeq: Long = 0L

    private fun createInitialState(mode: LudoMode, config: LudoMatchConfig): LudoUiState {
        val activeColors = config.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }
        val tokens = activeColors.flatMap { color ->
            (0..3).map { idx -> LudoToken(color = color, index = idx, progress = -1) }
        }
        val firstName = config.nameFor(activeColors.first())
        val firstIsHuman = activeColors.first() in config.humanColors
        return LudoUiState(
            mode = mode,
            matchConfig = config,
            tokens = tokens,
            currentTurnIndex = 0,
            diceValue = 6,
            hasRolled = false,
            isRolling = false,
            isAnimatingMove = false,
            consecutiveSixes = 0,
            legalTokenIndices = emptySet(),
            statusText = if (firstIsHuman) "$firstName's turn — Roll the 3D dice!" else "$firstName's turn — Preparing AI roll...",
            winner = null,
            capturesByPlayer = activeColors.associateWith { 0 },
            turnCount = 0,
            matchStartMs = System.currentTimeMillis(),
            matchRecorded = false,
            burstEvents = emptyList(),
            matchNonce = ++matchCounter,
            turnNonce = 0L
        )
    }

    fun startNewGame(mode: LudoMode = _state.value.mode, difficulty: AiDifficulty = _state.value.matchConfig.difficulty) {
        botJob?.cancel()
        scheduledBotKey = -1L
        val config = LudoMatchConfig.fromMode(mode, difficulty)
        _state.value = createInitialState(mode, config)
    }

    fun startCustomGame(config: LudoMatchConfig) {
        botJob?.cancel()
        scheduledBotKey = -1L
        val active = config.activeSeats
        val sanitizedConfig = if (active.size >= 2) config else LudoMatchConfig.manualPlayers(2, difficulty = config.difficulty)
        val inferredMode = when {
            sanitizedConfig.activeColors.size == 2 && sanitizedConfig.humanColors.size == 1 -> LudoMode.DUEL_AI
            sanitizedConfig.humanColors.size == sanitizedConfig.activeColors.size -> LudoMode.PASS_AND_PLAY
            else -> LudoMode.FOUR_AI
        }
        _state.value = createInitialState(inferredMode, sanitizedConfig)
    }

    fun startManualPlayers(count: Int) {
        startCustomGame(LudoMatchConfig.manualPlayers(count))
    }

    fun buildRecoverySnapshot(): MatchRecoverySnapshot? {
        val s = _state.value
        if (s.winner != null || s.turnCount == 0) return null
        val root = JSONObject().apply {
            put("mode", s.mode.name)
            put("title", s.matchConfig.title)
            put("difficulty", s.matchConfig.difficulty.id)
            put("teamMode", s.matchConfig.teamMode)
            put("turnIndex", s.currentTurnIndex)
            put("dice", s.diceValue)
            put("hasRolled", s.hasRolled)
            put("sixes", s.consecutiveSixes)
            put("turnCount", s.turnCount)
            put("seats", JSONArray().apply {
                s.matchConfig.seats.forEach { seat ->
                    put(JSONObject().apply {
                        put("c", seat.color.name)
                        put("n", seat.name)
                        put("k", seat.control.name)
                        put("a", seat.avatar.id)
                        put("t", seat.team)
                    })
                }
            })
            put("tokens", JSONArray().apply {
                s.tokens.forEach { t ->
                    put(JSONObject().apply {
                        put("c", t.color.name)
                        put("i", t.index)
                        put("p", t.progress)
                    })
                }
            })
        }
        val finishedCount = s.tokens.count { it.isFinished }
        return MatchRecoverySnapshot(
            gameKey = GameKey.LUDO,
            modeLabel = s.matchConfig.title,
            summary = "Turn ${s.turnCount} • ${s.nameFor(s.currentTurnColor)} • $finishedCount Home",
            payloadJson = root.toString(),
            savedAtMs = System.currentTimeMillis()
        )
    }

    fun restoreFromRecovery(snapshot: MatchRecoverySnapshot): Boolean {
        return runCatching {
            val obj = JSONObject(snapshot.payloadJson)
            val mode = LudoMode.valueOf(obj.getString("mode"))
            val difficulty = AiDifficulty.fromId(obj.optString("difficulty", "normal"))
            val teamMode = obj.optBoolean("teamMode", false)
            val seatArr = obj.getJSONArray("seats")
            val seats = (0 until seatArr.length()).map { i ->
                val item = seatArr.getJSONObject(i)
                val c = LudoColor.valueOf(item.getString("c"))
                LudoSeatConfig(
                    color = c,
                    name = item.getString("n"),
                    control = LudoControlType.valueOf(item.getString("k")),
                    avatar = com.example.data.AvatarIcon.fromId(item.optString("a", "crown")),
                    team = item.optInt("t", c.ordinal + 1)
                )
            }
            val tokArr = obj.getJSONArray("tokens")
            val tokens = (0 until tokArr.length()).map { i ->
                val item = tokArr.getJSONObject(i)
                LudoToken(
                    color = LudoColor.valueOf(item.getString("c")),
                    index = item.getInt("i"),
                    progress = item.getInt("p")
                )
            }
            val config = LudoMatchConfig(
                title = obj.optString("title", mode.label),
                seats = seats,
                difficulty = difficulty,
                teamMode = teamMode
            )
            val dice = obj.optInt("dice", 6).coerceIn(1, 6)
            val hasRolled = obj.optBoolean("hasRolled", false)
            val turnIndex = obj.optInt("turnIndex", 0)
            val activeColors = config.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }
            val activeColor = activeColors[turnIndex % activeColors.size]
            val activeIsHuman = activeColor in config.humanColors
            val effectiveHasRolled = if (activeIsHuman) hasRolled else false
            val legal = if (effectiveHasRolled) {
                tokens.filter { it.color == activeColor && LudoBoardGeometry.isMoveLegal(it, dice) }.map { it.index }.toSet()
            } else emptySet()

            botJob?.cancel()
            scheduledBotKey = -1L
            _state.value = LudoUiState(
                mode = mode,
                matchConfig = config,
                tokens = tokens,
                currentTurnIndex = turnIndex,
                diceValue = dice,
                hasRolled = effectiveHasRolled,
                consecutiveSixes = obj.optInt("sixes", 0),
                legalTokenIndices = legal,
                turnCount = obj.optInt("turnCount", 1),
                statusText = "Match recovered — ${config.nameFor(activeColor)}'s turn",
                matchNonce = ++matchCounter,
                turnNonce = 1L
            )
            true
        }.getOrDefault(false)
    }

    fun triggerAiTurnIfNeeded(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.winner != null || s.isCurrentHuman || s.hasRolled || s.isRolling || s.isAnimatingMove) return
        val key = s.matchNonce * 100_000L + s.turnNonce
        if (scheduledBotKey == key) return
        scheduledBotKey = key
        botJob = viewModelScope.launch {
            delay(380L)
            val latest = _state.value
            val latestKey = latest.matchNonce * 100_000L + latest.turnNonce
            if (latest.winner == null && !latest.isCurrentHuman && !latest.hasRolled && !latest.isRolling && !latest.isAnimatingMove && latestKey == key) {
                performDiceRollAndStep(soundFx, onMatchFinished, invokedByHuman = false)
            }
        }
    }

    fun rollDice(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.winner != null || s.hasRolled || s.isRolling || s.isAnimatingMove || !s.isCurrentHuman) return

        viewModelScope.launch {
            performDiceRollAndStep(soundFx, onMatchFinished, invokedByHuman = true)
        }
    }

    fun selectToken(
        tokenIndex: Int,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.winner != null || !s.hasRolled || s.isAnimatingMove || !s.isCurrentHuman) return
        if (tokenIndex !in s.legalTokenIndices) return

        viewModelScope.launch {
            executeTokenMove(s.currentTurnColor, tokenIndex, soundFx, onMatchFinished)
        }
    }

    private suspend fun performDiceRollAndStep(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit,
        invokedByHuman: Boolean
    ) {
        val startState = _state.value
        // Strictly prevent AI from ever executing on a human seat
        if (!invokedByHuman && startState.isCurrentHuman) return
        if (invokedByHuman && !startState.isCurrentHuman) return

        soundFx.playDiceRoll()
        _state.update { it.copy(isRolling = true, statusText = "${it.nameFor(it.currentTurnColor)} rolling...") }
        repeat(7) {
            _state.update { it.copy(diceValue = Random.nextInt(1, 7)) }
            delay(50)
        }

        val rolled = Random.nextInt(1, 7)
        val current = _state.value
        val activeColor = current.currentTurnColor
        val activeName = current.nameFor(activeColor)
        val isHumanSeat = current.isCurrentHuman
        val newSixCount = if (rolled == 6) current.consecutiveSixes + 1 else 0

        if (newSixCount >= 3) {
            _state.update {
                it.copy(
                    diceValue = rolled,
                    isRolling = false,
                    hasRolled = false,
                    consecutiveSixes = 0,
                    statusText = "$activeName rolled three 6s — turn forfeited!"
                )
            }
            delay(750)
            advanceTurn(soundFx, onMatchFinished)
            return
        }

        val legalIndices = current.tokens
            .filter { it.color == activeColor && LudoBoardGeometry.isMoveLegal(it, rolled) }
            .map { it.index }
            .toSet()

        if (legalIndices.isEmpty()) {
            _state.update {
                it.copy(
                    diceValue = rolled,
                    isRolling = false,
                    hasRolled = true,
                    consecutiveSixes = newSixCount,
                    legalTokenIndices = emptySet(),
                    statusText = "$activeName rolled $rolled — no legal move"
                )
            }
            delay(650)
            advanceTurn(soundFx, onMatchFinished)
            return
        }

        _state.update {
            it.copy(
                diceValue = rolled,
                isRolling = false,
                hasRolled = true,
                consecutiveSixes = newSixCount,
                legalTokenIndices = legalIndices,
                statusText = if (isHumanSeat) {
                    if (legalIndices.size == 1) "$activeName rolled $rolled — tap glowing pawn or Move"
                    else "$activeName rolled $rolled — choose your 3D pawn"
                } else {
                    "$activeName rolled $rolled!"
                }
            )
        }

        // Strict guarantee: NEVER allow AI logic to move a human seat.
        if (!isHumanSeat && !invokedByHuman) {
            delay(360)
            val afterDelay = _state.value
            if (afterDelay.isCurrentHuman || afterDelay.winner != null) return
            val chosen = LudoBoardGeometry.pickBestAiToken(
                aiColor = activeColor,
                dice = rolled,
                allTokens = afterDelay.tokens,
                difficulty = afterDelay.matchConfig.difficulty,
                allyColors = afterDelay.matchConfig.allyColorsFor(activeColor)
            )
            if (chosen != null) {
                executeTokenMove(activeColor, chosen.index, soundFx, onMatchFinished)
            } else {
                advanceTurn(soundFx, onMatchFinished)
            }
        }
    }

    private suspend fun executeTokenMove(
        color: LudoColor,
        tokenIndex: Int,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val snapshot = _state.value
        val dice = snapshot.diceValue
        val movingToken = snapshot.tokens.firstOrNull { it.color == color && it.index == tokenIndex } ?: return

        _state.update { it.copy(isAnimatingMove = true, movingTokenKey = color to tokenIndex, legalTokenIndices = emptySet()) }

        if (movingToken.isInYard) {
            updateTokenProgress(color, tokenIndex, 0)
            soundFx.playMoveTick()
            delay(180)
        } else {
            val targetProgress = movingToken.progress + dice
            for (step in (movingToken.progress + 1)..targetProgress) {
                updateTokenProgress(color, tokenIndex, step)
                soundFx.playMoveTick()
                delay(115)
            }
        }

        val movedToken = _state.value.tokens.first { it.color == color && it.index == tokenIndex }
        var capturedAny = false
        val newBursts = mutableListOf<LudoBurstEvent>()

        val landedTrack = LudoBoardGeometry.trackIndexFor(color, movedToken.progress)
        if (landedTrack != null && landedTrack !in LudoBoardGeometry.SAFE_TRACK_INDICES) {
            val cfg = _state.value.matchConfig
            val victims = _state.value.tokens.filter {
                it.color != color &&
                    !cfg.isAlly(color, it.color) &&
                    !it.isInYard &&
                    !it.isFinished &&
                    LudoBoardGeometry.trackIndexFor(it.color, it.progress) == landedTrack
            }
            if (victims.isNotEmpty()) {
                capturedAny = true
                soundFx.playCapture()
                val (br, bc) = LudoBoardGeometry.boardCoordFor(movedToken)
                newBursts.add(LudoBurstEvent(++burstSeq, br, bc, color))
                _state.update { s ->
                    val updatedTokens = s.tokens.map { tok ->
                        if (victims.any { v -> v.color == tok.color && v.index == tok.index }) {
                            tok.copy(progress = -1)
                        } else tok
                    }
                    val updatedCaptures = s.capturesByPlayer.toMutableMap().apply {
                        this[color] = (this[color] ?: 0) + victims.size
                    }
                    s.copy(
                        tokens = updatedTokens,
                        capturesByPlayer = updatedCaptures,
                        burstEvents = newBursts.toList(),
                        statusText = "${s.nameFor(color)} captured ${s.nameFor(victims.first().color)}!"
                    )
                }
                delay(280)
            }
        }

        val reachedHome = movedToken.isFinished
        if (reachedHome) {
            soundFx.playPocket()
            val (hr, hc) = LudoBoardGeometry.boardCoordFor(movedToken)
            newBursts.add(LudoBurstEvent(++burstSeq, hr, hc, color))
            _state.update { it.copy(burstEvents = newBursts.toList()) }
        }

        val playerFinishedAll = _state.value.tokens.count { it.color == color && it.isFinished } == 4
        if (playerFinishedAll) {
            soundFx.playWin()
            val endState = _state.value
            val cfg = endState.matchConfig
            val humanWon = if (cfg.teamMode) {
                val winTeam = cfg.teamFor(color)
                cfg.activeSeats.any { it.control == LudoControlType.HUMAN && it.team == winTeam }
            } else {
                color in cfg.humanColors
            }
            val captures = endState.capturesByPlayer[color] ?: 0
            val finishedTokens = endState.tokens.count { it.color == color && it.isFinished }
            val computedScore = (if (humanWon) 900L else 250L) + captures * 120L + finishedTokens * 80L
            val durationSec = ((System.currentTimeMillis() - endState.matchStartMs) / 1000L).coerceAtLeast(1L)

            _state.update {
                it.copy(
                    isAnimatingMove = false,
                    movingTokenKey = null,
                    hasRolled = false,
                    winner = color,
                    statusText = "${it.nameFor(color)} wins the Royal Crown!",
                    matchRecorded = true
                )
            }
            if (!endState.matchRecorded) {
                onMatchFinished(
                    computedScore,
                    if (humanWon) MatchOutcome.WIN else MatchOutcome.LOSS,
                    durationSec
                )
            }
            return
        }

        val bonusRoll = (dice == 6 || capturedAny || reachedHome)
        if (bonusRoll) {
            val reason = when {
                capturedAny -> "Capture bonus"
                reachedHome -> "Home bonus"
                else -> "Rolled a 6"
            }
            _state.update {
                it.copy(
                    isAnimatingMove = false,
                    movingTokenKey = null,
                    hasRolled = false,
                    turnNonce = it.turnNonce + 1L,
                    statusText = "$reason — ${it.nameFor(color)} rolls again!"
                )
            }
            triggerAiTurnIfNeeded(soundFx, onMatchFinished)
        } else {
            advanceTurn(soundFx, onMatchFinished)
        }
    }

    private fun updateTokenProgress(color: LudoColor, tokenIndex: Int, newProgress: Int) {
        _state.update { s ->
            s.copy(
                tokens = s.tokens.map { tok ->
                    if (tok.color == color && tok.index == tokenIndex) tok.copy(progress = newProgress)
                    else tok
                }
            )
        }
    }

    private fun advanceTurn(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        _state.update { s ->
            val active = s.activeColors
            val nextIdx = (s.currentTurnIndex + 1) % active.size
            val nextColor = active[nextIdx]
            s.copy(
                currentTurnIndex = nextIdx,
                hasRolled = false,
                isRolling = false,
                isAnimatingMove = false,
                movingTokenKey = null,
                consecutiveSixes = 0,
                legalTokenIndices = emptySet(),
                turnCount = s.turnCount + 1,
                turnNonce = s.turnNonce + 1L,
                statusText = "${s.nameFor(nextColor)}'s turn"
            )
        }
        triggerAiTurnIfNeeded(soundFx, onMatchFinished)
    }

    override fun onCleared() {
        super.onCleared()
        botJob?.cancel()
    }
}
