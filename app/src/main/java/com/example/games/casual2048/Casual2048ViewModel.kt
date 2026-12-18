package com.example.games.casual2048

import androidx.lifecycle.ViewModel
import com.example.audio.SoundFxManager
import com.example.data.GameKey
import com.example.data.MatchOutcome
import com.example.data.MatchRecoverySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class CasualSnapshot(
    val grid: List<List<Int>>,
    val score: Long
)

data class Casual2048UiState(
    val mode: CasualMode = CasualMode.CLASSIC_4X4,
    val grid: List<List<Int>> = Casual2048Engine.createInitialGrid(4),
    val lastDirection: MoveDirection? = null,
    val lastSpawnedCoord: Pair<Int, Int>? = null,
    val moveSeq: Long = 0L,
    val score: Long = 0L,
    val bestTile: Int = 4,
    val moves: Int = 0,
    val undoStack: List<CasualSnapshot> = emptyList(),
    val isDailyChallenge: Boolean = false,
    val dailySeed: Int? = null,
    val reached2048: Boolean = false,
    val keepPlayingPast2048: Boolean = false,
    val gameOver: Boolean = false,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false
)

class Casual2048ViewModel : ViewModel() {
    private val _state = MutableStateFlow(Casual2048UiState())
    val state: StateFlow<Casual2048UiState> = _state.asStateFlow()

    fun startNewGame(mode: CasualMode = _state.value.mode, dailySeed: Int? = null) {
        val grid = Casual2048Engine.createInitialGrid(mode.gridSize, dailySeed)
        _state.value = Casual2048UiState(
            mode = mode,
            grid = grid,
            bestTile = grid.flatten().maxOrNull() ?: 4,
            isDailyChallenge = dailySeed != null,
            dailySeed = dailySeed,
            matchStartMs = System.currentTimeMillis()
        )
    }

    fun swipe(
        direction: MoveDirection,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.gameOver || (s.reached2048 && !s.keepPlayingPast2048)) return

        val outcome = Casual2048Engine.move(s.grid, direction)
        if (!outcome.changed) return

        val newScore = s.score + outcome.pointsEarned
        val best = outcome.grid.flatten().maxOrNull() ?: s.bestTile
        val hit2048Now = !s.reached2048 && best >= 2048
        val stuck = !Casual2048Engine.hasAnyMoves(outcome.grid)

        if (outcome.maxMergedValue > 0) {
            val power = (kotlin.math.ln(outcome.maxMergedValue.toDouble()) / kotlin.math.ln(2.0)).roundToInt()
            soundFx.playMerge(power)
        } else {
            soundFx.playMoveTick()
        }

        if (hit2048Now) {
            soundFx.playWin()
        }

        val durationSec = ((System.currentTimeMillis() - s.matchStartMs) / 1000L).coerceAtLeast(1L)

        _state.update {
            it.copy(
                grid = outcome.grid,
                lastDirection = direction,
                lastSpawnedCoord = outcome.spawnedCoord,
                moveSeq = it.moveSeq + 1,
                score = newScore,
                bestTile = best,
                moves = it.moves + 1,
                undoStack = (it.undoStack + CasualSnapshot(s.grid, s.score)).takeLast(15),
                reached2048 = it.reached2048 || hit2048Now,
                gameOver = stuck,
                matchRecorded = it.matchRecorded || hit2048Now || stuck
            )
        }

        if (!s.matchRecorded && (hit2048Now || stuck)) {
            onMatchFinished(
                newScore,
                if (hit2048Now || best >= 2048) MatchOutcome.WIN else MatchOutcome.COMPLETED,
                durationSec
            )
        }
    }

    fun continuePast2048() {
        _state.update { it.copy(keepPlayingPast2048 = true) }
    }

    fun undo() {
        val s = _state.value
        if (s.undoStack.isEmpty() || s.gameOver) return
        val prev = s.undoStack.last()
        _state.update {
            it.copy(
                grid = prev.grid,
                score = prev.score,
                bestTile = prev.grid.flatten().maxOrNull() ?: 2,
                undoStack = it.undoStack.dropLast(1),
                lastSpawnedCoord = null,
                moves = (it.moves - 1).coerceAtLeast(0)
            )
        }
    }

    fun buildRecoverySnapshot(): MatchRecoverySnapshot? {
        val s = _state.value
        if (s.gameOver || s.moves == 0) return null
        val rowsArr = JSONArray()
        s.grid.forEach { row ->
            val rArr = JSONArray()
            row.forEach { rArr.put(it) }
            rowsArr.put(rArr)
        }
        val payload = JSONObject().apply {
            put("mode", s.mode.name)
            put("score", s.score)
            put("moves", s.moves)
            put("reached2048", s.reached2048)
            put("keepPlaying", s.keepPlayingPast2048)
            put("dailySeed", s.dailySeed ?: -1)
            put("grid", rowsArr)
        }
        return MatchRecoverySnapshot(
            gameKey = GameKey.CASUAL_2048,
            modeLabel = s.mode.label,
            summary = "${s.mode.label} • Best ${s.bestTile} • ${s.score} pts",
            payloadJson = payload.toString(),
            savedAtMs = System.currentTimeMillis()
        )
    }

    fun restoreFromRecovery(snapshot: MatchRecoverySnapshot): Boolean {
        return runCatching {
            val obj = JSONObject(snapshot.payloadJson)
            val mode = CasualMode.valueOf(obj.optString("mode", CasualMode.CLASSIC_4X4.name))
            val arr = obj.getJSONArray("grid")
            val restored = mutableListOf<List<Int>>()
            for (r in 0 until arr.length()) {
                val rArr = arr.getJSONArray(r)
                val row = mutableListOf<Int>()
                for (c in 0 until rArr.length()) {
                    row.add(rArr.getInt(c))
                }
                restored.add(row)
            }
            if (restored.isEmpty()) return false
            val seedRaw = obj.optInt("dailySeed", -1)
            _state.value = Casual2048UiState(
                mode = mode,
                grid = restored,
                score = obj.optLong("score", 0L),
                bestTile = restored.flatten().maxOrNull() ?: 2,
                moves = obj.optInt("moves", 0),
                reached2048 = obj.optBoolean("reached2048", false),
                keepPlayingPast2048 = obj.optBoolean("keepPlaying", false),
                isDailyChallenge = seedRaw >= 0,
                dailySeed = if (seedRaw >= 0) seedRaw else null
            )
            true
        }.getOrDefault(false)
    }
}
