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
    val matchRecorded: Boolean = false
) {
    val activeColors: List<LudoColor>
        get() = matchConfig.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }

    val currentTurnColor: LudoColor
        get() = activeColors[currentTurnIndex % activeColors.size]

    val isCurrentHuman: Boolean
        get() = currentTurnColor in matchConfig.humanColors

    fun nameFor(color: LudoColor): String = matchConfig.nameFor(color)
}

class LudoViewModel : ViewModel() {
    private val _state = MutableStateFlow(createInitialState(LudoMode.FOUR_AI, LudoMatchConfig.fromMode(LudoMode.FOUR_AI)))
    val state: StateFlow<LudoUiState> = _state.asStateFlow()

    private var botJob: Job? = null

    private fun createInitialState(mode: LudoMode, config: LudoMatchConfig): LudoUiState {
        val activeColors = config.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }
        val tokens = activeColors.flatMap { color ->
            (0..3).map { idx -> LudoToken(color = color, index = idx, progress = -1) }
        }
        val firstName = config.nameFor(activeColors.first())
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
            statusText = "$firstName's turn — Roll the 3D dice!",
            winner = null,
            capturesByPlayer = activeColors.associateWith { 0 },
            turnCount = 0,
            matchStartMs = System.currentTimeMillis(),
            matchRecorded = false
        )
    }

    fun startNewGame(mode: LudoMode = _state.value.mode, difficulty: AiDifficulty = _state.value.matchConfig.difficulty) {
        botJob?.cancel()
        val config = LudoMatchConfig.fromMode(mode, difficulty)
        _state.value = createInitialState(mode, config)
    }

    fun startCustomGame(config: LudoMatchConfig) {
        botJob?.cancel()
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
            val seatArr = obj.getJSONArray("seats")
            val seats = (0 until seatArr.length()).map { i ->
                val item = seatArr.getJSONObject(i)
                LudoSeatConfig(
                    color = LudoColor.valueOf(item.getString("c")),
                    name = item.getString("n"),
                    control = LudoControlType.valueOf(item.getString("k"))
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
                difficulty = difficulty
            )
            val dice = obj.optInt("dice", 6).coerceIn(1, 6)
            val hasRolled = obj.optBoolean("hasRolled", false)
            val turnIndex = obj.optInt("turnIndex", 0)
            val activeColors = config.activeColors.ifEmpty { listOf(LudoColor.RED, LudoColor.YELLOW) }
            val activeColor = activeColors[turnIndex % activeColors.size]
            val legal = if (hasRolled) {
                tokens.filter { it.color == activeColor && LudoBoardGeometry.isMoveLegal(it, dice) }.map { it.index }.toSet()
            } else emptySet()

            botJob?.cancel()
            _state.value = LudoUiState(
                mode = mode,
                matchConfig = config,
                tokens = tokens,
                currentTurnIndex = turnIndex,
                diceValue = dice,
                hasRolled = hasRolled,
                consecutiveSixes = obj.optInt("sixes", 0),
                legalTokenIndices = legal,
                turnCount = obj.optInt("turnCount", 1),
                statusText = "Match recovered — ${config.nameFor(activeColor)}'s turn"
            )
            true
        }.getOrDefault(false)
    }

    fun triggerAiTurnIfNeeded(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.winner == null && !s.isCurrentHuman && !s.hasRolled && !s.isRolling && !s.isAnimatingMove) {
            botJob?.cancel()
            botJob = viewModelScope.launch {
                delay(420)
                performDiceRollAndStep(soundFx, onMatchFinished)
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
            performDiceRollAndStep(soundFx, onMatchFinished)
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
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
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
                statusText = if (current.isCurrentHuman && legalIndices.size > 1) {
                    "$activeName rolled $rolled — tap a glowing 3D pawn"
                } else {
                    "$activeName rolled $rolled!"
                }
            )
        }

        if (!current.isCurrentHuman) {
            delay(360)
            val chosen = LudoBoardGeometry.pickBestAiToken(
                aiColor = activeColor,
                dice = rolled,
                allTokens = _state.value.tokens,
                difficulty = _state.value.matchConfig.difficulty
            )
            if (chosen != null) {
                executeTokenMove(activeColor, chosen.index, soundFx, onMatchFinished)
            } else {
                advanceTurn(soundFx, onMatchFinished)
            }
        } else if (legalIndices.size == 1) {
            delay(260)
            executeTokenMove(activeColor, legalIndices.first(), soundFx, onMatchFinished)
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

        val landedTrack = LudoBoardGeometry.trackIndexFor(color, movedToken.progress)
        if (landedTrack != null && landedTrack !in LudoBoardGeometry.SAFE_TRACK_INDICES) {
            val victims = _state.value.tokens.filter {
                it.color != color &&
                    !it.isInYard &&
                    !it.isFinished &&
                    LudoBoardGeometry.trackIndexFor(it.color, it.progress) == landedTrack
            }
            if (victims.isNotEmpty()) {
                capturedAny = true
                soundFx.playCapture()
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
                        statusText = "${s.nameFor(color)} captured ${s.nameFor(victims.first().color)}!"
                    )
                }
                delay(280)
            }
        }

        val reachedHome = movedToken.isFinished
        if (reachedHome) {
            soundFx.playPocket()
        }

        val playerFinishedAll = _state.value.tokens.count { it.color == color && it.isFinished } == 4
        if (playerFinishedAll) {
            soundFx.playWin()
            val endState = _state.value
            val humanWon = color in endState.matchConfig.humanColors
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
                    statusText = "$reason — ${it.nameFor(color)} rolls again!"
                )
            }
            if (!_state.value.isCurrentHuman) {
                botJob = viewModelScope.launch {
                    delay(450)
                    performDiceRollAndStep(soundFx, onMatchFinished)
                }
            }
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
                statusText = "${s.nameFor(nextColor)}'s turn"
            )
        }

        if (!_state.value.isCurrentHuman && _state.value.winner == null) {
            botJob = viewModelScope.launch {
                delay(480)
                performDiceRollAndStep(soundFx, onMatchFinished)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        botJob?.cancel()
    }
}
