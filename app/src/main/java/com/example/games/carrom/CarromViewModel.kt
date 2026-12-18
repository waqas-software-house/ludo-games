package com.example.games.carrom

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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class CarromUiState(
    val matchConfig: CarromMatchConfig = CarromMatchConfig.fromMode(CarromMode.FREESTYLE_AI),
    val pieces: List<CarromPiece> = CarromPhysics.createInitialPieces(),
    val currentSeatIndex: Int = 0,
    val strikerPos: Float = 500f,
    val shotPowerPct: Float = 0.72f,
    val isShooting: Boolean = false,
    val team1Score: Int = 0, // Player 1 or Team White
    val team2Score: Int = 0, // Player 2 or Team Black
    val queenOwnerTeam: Int? = null,
    val queenPendingTeam: Int? = null,
    val statusText: String = "Slide striker & pull back or tap Shoot!",
    val winnerTeam: Int? = null,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false,
    val sparkEvents: List<Pair<Float, Float>> = emptyList(),
    val turnCount: Int = 0
) {
    val activeSeat: CarromSeatConfig
        get() = matchConfig.seats[currentSeatIndex % matchConfig.seats.size]

    val mode: CarromMode get() = matchConfig.mode
    val p1Name: String get() = if (matchConfig.mode.isTeamDoubles) "Team Ivory (${matchConfig.seats[0].name})" else matchConfig.seats.getOrNull(0)?.name ?: "Player 1"
    val p2Name: String get() = if (matchConfig.mode.isTeamDoubles) "Team Onyx (${matchConfig.seats[1].name})" else matchConfig.seats.getOrNull(1)?.name ?: "Player 2"
    val isHumanTurn: Boolean get() = activeSeat.isHuman
    val strikerCoords: Pair<Float, Float> get() = CarromPhysics.strikerCoordsFor(activeSeat.side, strikerPos)
}

class CarromViewModel : ViewModel() {
    private val _state = MutableStateFlow(CarromUiState())
    val state: StateFlow<CarromUiState> = _state.asStateFlow()

    private var simJob: Job? = null

    fun startNewGame(
        mode: CarromMode = _state.value.mode,
        difficulty: AiDifficulty = _state.value.matchConfig.difficulty
    ) {
        startCustomGame(CarromMatchConfig.fromMode(mode, difficulty))
    }

    fun startCustomGame(config: CarromMatchConfig) {
        simJob?.cancel()
        val pieces = CarromPhysics.createInitialPieces()
        val firstSeat = config.seats.first()
        val (sx, sy) = CarromPhysics.strikerCoordsFor(firstSeat.side, 500f)
        val positioned = pieces.map {
            if (it.type == CoinType.STRIKER) it.copy(x = sx, y = sy, pocketed = false) else it
        }
        _state.value = CarromUiState(
            matchConfig = config,
            pieces = positioned,
            currentSeatIndex = 0,
            strikerPos = 500f,
            statusText = "${firstSeat.name}'s turn — Slide striker & pull back to shoot!",
            matchStartMs = System.currentTimeMillis()
        )
    }

    fun setStrikerPos(newPos: Float) {
        val s = _state.value
        if (s.isShooting || s.winnerTeam != null || !s.isHumanTurn) return
        val clamped = newPos.coerceIn(CarromPhysics.BASELINE_MIN, CarromPhysics.BASELINE_MAX)
        val (sx, sy) = CarromPhysics.strikerCoordsFor(s.activeSeat.side, clamped)
        _state.update { state ->
            state.copy(
                strikerPos = clamped,
                pieces = state.pieces.map { p ->
                    if (p.type == CoinType.STRIKER) {
                        p.copy(x = sx, y = sy, pocketed = false, vx = 0f, vy = 0f)
                    } else p
                }
            )
        }
    }

    fun setShotPower(powerPct: Float) {
        _state.update { it.copy(shotPowerPct = powerPct.coerceIn(0.20f, 1.0f)) }
    }

    fun fireStraightWithPower(
        aimX: Float,
        aimY: Float,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        val (sx, sy) = s.strikerCoords
        val dx = aimX - sx
        val dy = aimY - sy
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val speed = 10f + s.shotPowerPct * 24f
        shootStriker((dx / dist) * speed, (dy / dist) * speed, soundFx, onMatchFinished)
    }

    fun shootStriker(
        vx: Float,
        vy: Float,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.isShooting || s.winnerTeam != null || !s.isHumanTurn) return
        val (sx, sy) = s.strikerCoords
        if (!CarromPhysics.isStrikerSpotClear(s.pieces, sx, sy)) {
            _state.update { it.copy(statusText = "Striker overlaps a coin — slide to a clear spot!") }
            return
        }
        val speed = hypot(vx, vy)
        if (speed < 2.5f) return
        val scale = if (speed > 34f) 34f / speed else 1f
        launchShot(vx * scale, vy * scale, soundFx, onMatchFinished)
    }

    private fun launchShot(
        vx: Float,
        vy: Float,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        soundFx.playStrike()
        val s = _state.value
        val seat = s.activeSeat
        val (sx, sy) = s.strikerCoords
        _state.update { st ->
            st.copy(
                isShooting = true,
                turnCount = st.turnCount + 1,
                statusText = "${seat.name} takes the shot!",
                pieces = st.pieces.map { p ->
                    if (p.type == CoinType.STRIKER) {
                        p.copy(x = sx, y = sy, vx = vx, vy = vy, pocketed = false)
                    } else p
                }
            )
        }

        simJob?.cancel()
        simJob = viewModelScope.launch {
            val shotPocketed = mutableListOf<CoinType>()
            var lastSoundTime = 0L

            while (true) {
                val step = CarromPhysics.stepSimulation(_state.value.pieces)
                if (step.newlyPocketed.isNotEmpty()) {
                    shotPocketed.addAll(step.newlyPocketed)
                    soundFx.playPocket()
                } else if (step.hadCollision) {
                    val now = System.currentTimeMillis()
                    if (now - lastSoundTime > 90L) {
                        soundFx.playMoveTick()
                        lastSoundTime = now
                    }
                }
                _state.update {
                    it.copy(
                        pieces = step.pieces,
                        sparkEvents = step.collisionPoints
                    )
                }
                if (!step.anyMoving) break
                delay(16L)
            }

            resolveShotOutcome(seat, shotPocketed, soundFx, onMatchFinished)
        }
    }

    private suspend fun resolveShotOutcome(
        seat: CarromSeatConfig,
        pocketed: List<CoinType>,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        val team = seat.team
        val strikerPocketed = pocketed.any { it == CoinType.STRIKER }
        val nonStrikerCoins = pocketed.filter { it != CoinType.STRIKER }

        var t1Score = s.team1Score
        var t2Score = s.team2Score
        var queenOwner = s.queenOwnerTeam
        var queenPending = s.queenPendingTeam
        var updatedPieces = s.pieces
        var keepTurn = false
        var statusNote: String

        if (strikerPocketed) {
            // Foul: deduct 10 points AND return 1 previously pocketed coin to center!
            if (team == 1) t1Score = (t1Score - 10).coerceAtLeast(0) else t2Score = (t2Score - 10).coerceAtLeast(0)
            if (queenPending == team) {
                updatedPieces = returnCoinToCenter(updatedPieces, CoinType.QUEEN)
                queenPending = null
            }
            val penaltyCoin = if (s.mode == CarromMode.FREESTYLE_AI) {
                updatedPieces.firstOrNull { it.pocketed && (it.type == CoinType.WHITE || it.type == CoinType.BLACK) }?.type
            } else {
                val ownType = if (team == 1) CoinType.WHITE else CoinType.BLACK
                updatedPieces.firstOrNull { it.pocketed && it.type == ownType }?.type
            }
            if (penaltyCoin != null) {
                updatedPieces = returnCoinToCenter(updatedPieces, penaltyCoin)
                statusNote = "Striker pocketed! Foul (-10 pts & coin returned)."
            } else {
                statusNote = "Striker pocketed! Foul (-10 pts), turn passes."
            }
        } else {
            val isClassicRules = s.mode != CarromMode.FREESTYLE_AI
            val earnedPoints = nonStrikerCoins.sumOf { coin ->
                when (coin) {
                    CoinType.WHITE -> 10
                    CoinType.BLACK -> if (!isClassicRules) 20 else 10
                    CoinType.QUEEN -> 0
                    CoinType.STRIKER -> 0
                }
            }

            if (isClassicRules) {
                val ownColor = if (team == 1) CoinType.WHITE else CoinType.BLACK
                val oppColor = if (team == 1) CoinType.BLACK else CoinType.WHITE
                val ownCount = nonStrikerCoins.count { it == ownColor }
                val oppCount = nonStrikerCoins.count { it == oppColor }
                t1Score += if (team == 1) ownCount * 10 else oppCount * 10
                t2Score += if (team == 2) ownCount * 10 else oppCount * 10
                keepTurn = ownCount > 0 || nonStrikerCoins.contains(CoinType.QUEEN)
            } else {
                if (team == 1) t1Score += earnedPoints else t2Score += earnedPoints
                keepTurn = nonStrikerCoins.isNotEmpty()
            }

            val pocketedQueenNow = nonStrikerCoins.contains(CoinType.QUEEN)
            val pocketedCoverCoin = nonStrikerCoins.any { it == CoinType.WHITE || it == CoinType.BLACK }

            if (queenPending == team) {
                if (pocketedCoverCoin) {
                    queenOwner = team
                    queenPending = null
                    if (team == 1) t1Score += 50 else t2Score += 50
                    statusNote = "Queen covered! +50 bonus!"
                    keepTurn = true
                } else {
                    updatedPieces = returnCoinToCenter(updatedPieces, CoinType.QUEEN)
                    queenPending = null
                    statusNote = "Queen uncovered — returned to center."
                    keepTurn = false
                }
            } else if (pocketedQueenNow) {
                if (pocketedCoverCoin) {
                    queenOwner = team
                    queenPending = null
                    if (team == 1) t1Score += 50 else t2Score += 50
                    statusNote = "Queen pocketed & covered! +50 pts!"
                    keepTurn = true
                } else {
                    queenPending = team
                    statusNote = "Queen pocketed! Pocket any coin next to cover."
                    keepTurn = true
                }
            } else if (nonStrikerCoins.isNotEmpty()) {
                statusNote = "Clean pocket! +$earnedPoints pts — shoot again."
            } else {
                statusNote = "No coin pocketed."
            }
        }

        val remainingCoins = updatedPieces.count { !it.pocketed && it.type != CoinType.STRIKER }
        val whiteLeft = updatedPieces.count { !it.pocketed && it.type == CoinType.WHITE }
        val blackLeft = updatedPieces.count { !it.pocketed && it.type == CoinType.BLACK }
        val boardFinished = when (s.mode) {
            CarromMode.FREESTYLE_AI -> remainingCoins == 0
            else -> (whiteLeft == 0 || blackLeft == 0) && queenPending == null
        }

        if (boardFinished) {
            soundFx.playWin()
            val winnerTeam = when {
                s.mode != CarromMode.FREESTYLE_AI && whiteLeft == 0 -> 1
                s.mode != CarromMode.FREESTYLE_AI && blackLeft == 0 -> 2
                t1Score >= t2Score -> 1
                else -> 2
            }
            val durationSec = ((System.currentTimeMillis() - s.matchStartMs) / 1000L).coerceAtLeast(1L)
            val winnerLabel = if (winnerTeam == 1) s.p1Name else s.p2Name
            _state.update {
                it.copy(
                    pieces = updatedPieces,
                    isShooting = false,
                    team1Score = t1Score,
                    team2Score = t2Score,
                    queenOwnerTeam = queenOwner,
                    queenPendingTeam = null,
                    winnerTeam = winnerTeam,
                    statusText = "$winnerLabel Wins the Board!",
                    matchRecorded = true,
                    sparkEvents = emptyList()
                )
            }
            if (!s.matchRecorded) {
                val outcome = if (winnerTeam == 1) MatchOutcome.WIN else MatchOutcome.LOSS
                onMatchFinished(t1Score.toLong(), outcome, durationSec)
            }
            return
        }

        val nextIdx = if (keepTurn) s.currentSeatIndex else (s.currentSeatIndex + 1) % s.matchConfig.seats.size
        val nextSeat = s.matchConfig.seats[nextIdx]
        val safePos = CarromPhysics.findNearestClearBaselinePos(updatedPieces, nextSeat.side, 500f)
        val (nx, ny) = CarromPhysics.strikerCoordsFor(nextSeat.side, safePos)
        val resetPieces = updatedPieces.map { p ->
            if (p.type == CoinType.STRIKER) p.copy(x = nx, y = ny, vx = 0f, vy = 0f, pocketed = false)
            else p
        }

        _state.update {
            it.copy(
                pieces = resetPieces,
                currentSeatIndex = nextIdx,
                strikerPos = safePos,
                isShooting = false,
                team1Score = t1Score,
                team2Score = t2Score,
                queenOwnerTeam = queenOwner,
                queenPendingTeam = queenPending,
                sparkEvents = emptyList(),
                statusText = "$statusNote (${nextSeat.name}'s turn)"
            )
        }

        if (!_state.value.isHumanTurn) {
            delay(540L)
            val preferred = if (s.mode != CarromMode.FREESTYLE_AI) {
                if (nextSeat.team == 1) CoinType.WHITE else CoinType.BLACK
            } else null
            val (aiPos, aiVx, aiVy) = CarromPhysics.chooseAiShot(
                pieces = _state.value.pieces,
                side = nextSeat.side,
                difficulty = s.matchConfig.difficulty,
                preferredCoinType = preferred
            )
            val (ax, ay) = CarromPhysics.strikerCoordsFor(nextSeat.side, aiPos)
            _state.update { st ->
                st.copy(
                    strikerPos = aiPos,
                    pieces = st.pieces.map { p ->
                        if (p.type == CoinType.STRIKER) p.copy(x = ax, y = ay, pocketed = false) else p
                    }
                )
            }
            delay(260L)
            launchShot(aiVx, aiVy, soundFx, onMatchFinished)
        }
    }

    private fun returnCoinToCenter(pieces: List<CarromPiece>, type: CoinType): List<CarromPiece> {
        val target = pieces.firstOrNull { it.pocketed && it.type == type } ?: return pieces
        val (rx, ry) = CarromPhysics.findCenterReturnSpot(pieces)
        return pieces.map { p ->
            if (p.id == target.id) p.copy(x = rx, y = ry, vx = 0f, vy = 0f, pocketed = false)
            else p
        }
    }

    fun buildRecoverySnapshot(): MatchRecoverySnapshot? {
        val s = _state.value
        if (s.winnerTeam != null || s.turnCount == 0 || s.isShooting) return null
        val root = JSONObject().apply {
            put("mode", s.mode.name)
            put("diff", s.matchConfig.difficulty.id)
            put("seatIdx", s.currentSeatIndex)
            put("t1", s.team1Score)
            put("t2", s.team2Score)
            put("qo", s.queenOwnerTeam ?: 0)
            put("qp", s.queenPendingTeam ?: 0)
            put("turns", s.turnCount)
            put("seats", JSONArray().apply {
                s.matchConfig.seats.forEach { seat ->
                    put(JSONObject().apply {
                        put("s", seat.seatNumber)
                        put("n", seat.name)
                        put("h", seat.isHuman)
                    })
                }
            })
            put("pieces", JSONArray().apply {
                s.pieces.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("t", p.type.name)
                        put("x", p.x.toDouble())
                        put("y", p.y.toDouble())
                        put("k", p.pocketed)
                    })
                }
            })
        }
        return MatchRecoverySnapshot(
            gameKey = GameKey.CARROM,
            modeLabel = s.mode.label,
            summary = "Score ${s.team1Score} - ${s.team2Score} • ${s.activeSeat.name}",
            payloadJson = root.toString(),
            savedAtMs = System.currentTimeMillis()
        )
    }

    fun restoreFromRecovery(snapshot: MatchRecoverySnapshot): Boolean {
        return runCatching {
            val obj = JSONObject(snapshot.payloadJson)
            val mode = CarromMode.valueOf(obj.getString("mode"))
            val diff = AiDifficulty.fromId(obj.optString("diff", "normal"))
            val names = mutableMapOf<Int, String>()
            val humans = mutableMapOf<Int, Boolean>()
            val seatArr = obj.getJSONArray("seats")
            for (i in 0 until seatArr.length()) {
                val item = seatArr.getJSONObject(i)
                val sn = item.getInt("s")
                names[sn] = item.getString("n")
                humans[sn] = item.getBoolean("h")
            }
            val config = CarromMatchConfig.fromMode(mode, diff, names, humans)
            val pArr = obj.getJSONArray("pieces")
            val pieces = (0 until pArr.length()).map { i ->
                val item = pArr.getJSONObject(i)
                CarromPiece(
                    id = item.getInt("id"),
                    type = CoinType.valueOf(item.getString("t")),
                    x = item.getDouble("x").toFloat(),
                    y = item.getDouble("y").toFloat(),
                    pocketed = item.optBoolean("k", false)
                )
            }
            val seatIdx = obj.optInt("seatIdx", 0)
            val qo = obj.optInt("qo", 0)
            val qp = obj.optInt("qp", 0)
            _state.value = CarromUiState(
                matchConfig = config,
                pieces = pieces,
                currentSeatIndex = seatIdx,
                team1Score = obj.optInt("t1", 0),
                team2Score = obj.optInt("t2", 0),
                queenOwnerTeam = if (qo in 1..2) qo else null,
                queenPendingTeam = if (qp in 1..2) qp else null,
                turnCount = obj.optInt("turns", 1),
                statusText = "Match recovered — ${config.seats[seatIdx % config.seats.size].name}'s turn"
            )
            true
        }.getOrDefault(false)
    }

    override fun onCleared() {
        super.onCleared()
        simJob?.cancel()
    }
}
