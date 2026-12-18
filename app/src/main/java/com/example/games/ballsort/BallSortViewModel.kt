package com.example.games.ballsort

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundFxManager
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

data class BallTransferAnim(
    val fromIndex: Int,
    val toIndex: Int,
    val color: BallColor,
    val destSlotIndex: Int,
    val progress: Float = 0f
)

data class BallSortUiState(
    val level: Int = 1,
    val difficulty: BallSortDifficulty = BallSortDifficulty.NORMAL,
    val vials: List<List<BallColor>> = BallSortGenerator.generateLevel(1, BallSortDifficulty.NORMAL),
    val selectedVialIndex: Int? = null,
    val hintMove: Pair<Int, Int>? = null,
    val activeTransfer: BallTransferAnim? = null,
    val undoStack: List<List<List<BallColor>>> = emptyList(),
    val moves: Int = 0,
    val extraVialUsed: Boolean = false,
    val hintsRemaining: Int = 3,
    val isDailyChallenge: Boolean = false,
    val dailySeed: Int? = null,
    val isSolved: Boolean = false,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false
)

class BallSortViewModel : ViewModel() {
    private val _state = MutableStateFlow(BallSortUiState())
    val state: StateFlow<BallSortUiState> = _state.asStateFlow()

    private var transferJob: Job? = null
    private var lastMove: Pair<Int, Int>? = null

    fun startLevel(
        level: Int,
        difficulty: BallSortDifficulty = _state.value.difficulty,
        dailySeed: Int? = _state.value.dailySeed
    ) {
        transferJob?.cancel()
        lastMove = null
        val safeLevel = level.coerceAtLeast(1)
        _state.value = BallSortUiState(
            level = safeLevel,
            difficulty = difficulty,
            vials = BallSortGenerator.generateLevel(safeLevel, difficulty, dailySeed),
            hintsRemaining = 3,
            isDailyChallenge = dailySeed != null,
            dailySeed = dailySeed,
            matchStartMs = System.currentTimeMillis()
        )
    }

    fun setDifficulty(difficulty: BallSortDifficulty) {
        if (_state.value.difficulty == difficulty) return
        startLevel(1, difficulty, null)
    }

    fun restartLevel() {
        val s = _state.value
        startLevel(s.level, s.difficulty, s.dailySeed)
    }

    fun nextLevel() {
        val s = _state.value
        startLevel(s.level + 1, s.difficulty, s.dailySeed)
    }

    fun requestHint() {
        val s = _state.value
        if (s.isSolved || s.activeTransfer != null || s.hintsRemaining <= 0) return
        val hint = BallSortGenerator.findHintMove(s.vials, lastMove?.first, lastMove?.second) ?: return
        _state.update {
            it.copy(
                hintMove = hint,
                selectedVialIndex = hint.first,
                hintsRemaining = (it.hintsRemaining - 1).coerceAtLeast(0)
            )
        }
    }

    fun onVialTapped(
        index: Int,
        soundFx: SoundFxManager,
        onLevelCleared: (score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.isSolved || s.activeTransfer != null || index !in s.vials.indices) return

        val selected = s.selectedVialIndex
        if (selected == null) {
            if (s.vials[index].isNotEmpty()) {
                soundFx.playMoveTick()
                _state.update { it.copy(selectedVialIndex = index) }
            }
            return
        }

        if (selected == index) {
            _state.update { it.copy(selectedVialIndex = null) }
            return
        }

        val source = s.vials[selected]
        val dest = s.vials[index]
        if (!BallSortGenerator.canMove(source, dest)) {
            if (dest.isNotEmpty()) {
                soundFx.playMoveTick()
                _state.update { it.copy(selectedVialIndex = index) }
            } else {
                _state.update { it.copy(selectedVialIndex = null) }
            }
            return
        }

        val moveCount = BallSortGenerator.countMovableTopBalls(source, dest)
        val topColor = source.last()
        val newSource = source.dropLast(moveCount)
        val newDest = dest + List(moveCount) { topColor }
        val intermediateVials = s.vials.mapIndexed { i, list ->
            if (i == selected) newSource else list
        }
        val finalVials = s.vials.mapIndexed { i, list ->
            when (i) {
                selected -> newSource
                index -> newDest
                else -> list
            }
        }
        lastMove = selected to index

        val previousSnapshot = s.vials
        soundFx.playMoveTick()
        _state.update {
            it.copy(
                vials = intermediateVials,
                selectedVialIndex = null,
                hintMove = null,
                activeTransfer = BallTransferAnim(
                    fromIndex = selected,
                    toIndex = index,
                    color = topColor,
                    destSlotIndex = dest.size,
                    progress = 0f
                )
            )
        }

        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val steps = 11
            for (step in 1..steps) {
                delay(18L)
                val p = step.toFloat() / steps
                _state.update { curr ->
                    curr.copy(activeTransfer = curr.activeTransfer?.copy(progress = p))
                }
            }

            soundFx.playBallDrop()
            val solved = BallSortGenerator.isPuzzleSolved(finalVials)
            val newMoves = s.moves + 1

            if (solved) {
                soundFx.playWin()
                val diffMult = when (s.difficulty) {
                    BallSortDifficulty.EASY -> 1.0
                    BallSortDifficulty.NORMAL -> 1.25
                    BallSortDifficulty.MASTER -> 1.6
                }
                val score = (((420L + s.level * 130L - newMoves * 3L) * diffMult).toLong()).coerceAtLeast(180L)
                val durationSec = ((System.currentTimeMillis() - s.matchStartMs) / 1000L).coerceAtLeast(1L)
                _state.update {
                    it.copy(
                        vials = finalVials,
                        activeTransfer = null,
                        undoStack = (it.undoStack + listOf(previousSnapshot)).takeLast(40),
                        moves = newMoves,
                        isSolved = true,
                        matchRecorded = true
                    )
                }
                if (!s.matchRecorded) {
                    onLevelCleared(score, MatchOutcome.COMPLETED, s.level.toLong(), durationSec)
                }
            } else {
                _state.update {
                    it.copy(
                        vials = finalVials,
                        activeTransfer = null,
                        undoStack = (it.undoStack + listOf(previousSnapshot)).takeLast(40),
                        moves = newMoves
                    )
                }
            }
        }
    }

    fun undoMove() {
        val s = _state.value
        if (s.undoStack.isEmpty() || s.isSolved || s.activeTransfer != null) return
        val prev = s.undoStack.last()
        _state.update {
            it.copy(
                vials = prev,
                selectedVialIndex = null,
                hintMove = null,
                undoStack = it.undoStack.dropLast(1),
                moves = (it.moves - 1).coerceAtLeast(0)
            )
        }
    }

    fun addExtraVial() {
        val s = _state.value
        if (s.extraVialUsed || s.isSolved || s.activeTransfer != null) return
        _state.update {
            it.copy(
                vials = it.vials + listOf(emptyList()),
                extraVialUsed = true,
                selectedVialIndex = null,
                hintMove = null
            )
        }
    }

    fun buildRecoverySnapshot(): MatchRecoverySnapshot? {
        val s = _state.value
        if (s.isSolved || s.moves == 0) return null
        val vialsArr = JSONArray()
        s.vials.forEach { vial ->
            val arr = JSONArray()
            vial.forEach { arr.put(it.name) }
            vialsArr.put(arr)
        }
        val payload = JSONObject().apply {
            put("level", s.level)
            put("diff", s.difficulty.name)
            put("moves", s.moves)
            put("extra", s.extraVialUsed)
            put("hints", s.hintsRemaining)
            put("dailySeed", s.dailySeed ?: -1)
            put("vials", vialsArr)
        }
        return MatchRecoverySnapshot(
            gameKey = GameKey.BALL_SORT,
            modeLabel = if (s.isDailyChallenge) "Daily Lv.${s.level}" else "Lv.${s.level} (${s.difficulty.label})",
            summary = "Lv.${s.level} • ${s.moves} moves",
            payloadJson = payload.toString(),
            savedAtMs = System.currentTimeMillis()
        )
    }

    fun restoreFromRecovery(snapshot: MatchRecoverySnapshot): Boolean {
        return runCatching {
            val obj = JSONObject(snapshot.payloadJson)
            val vialsArr = obj.getJSONArray("vials")
            val restored = mutableListOf<List<BallColor>>()
            for (i in 0 until vialsArr.length()) {
                val arr = vialsArr.getJSONArray(i)
                val list = mutableListOf<BallColor>()
                for (j in 0 until arr.length()) {
                    list.add(BallColor.valueOf(arr.getString(j)))
                }
                restored.add(list)
            }
            if (restored.isEmpty()) return false
            val seedRaw = obj.optInt("dailySeed", -1)
            transferJob?.cancel()
            _state.value = BallSortUiState(
                level = obj.optInt("level", 1),
                difficulty = BallSortDifficulty.valueOf(obj.optString("diff", BallSortDifficulty.NORMAL.name)),
                vials = restored,
                moves = obj.optInt("moves", 0),
                extraVialUsed = obj.optBoolean("extra", false),
                hintsRemaining = obj.optInt("hints", 3),
                isDailyChallenge = seedRaw >= 0,
                dailySeed = if (seedRaw >= 0) seedRaw else null
            )
            true
        }.getOrDefault(false)
    }

    override fun onCleared() {
        super.onCleared()
        transferJob?.cancel()
    }
}
