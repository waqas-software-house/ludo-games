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
    val team1Score: Int = 0, // Player 1 or Team Ivory
    val team2Score: Int = 0, // Player 2 or Team Onyx
    val seatScores: Map<Int, Int> = emptyMap(),
    val queenOwnerTeam: Int? = null,
    val queenPendingTeam: Int? = null,
    val statusText: String = "Slide striker & pull back or tap Shoot!",
    val winnerTeam: Int? = null,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false,
    val sparkEvents: List<Pair<Float, Float>> = emptyList(),
    val turnCount: Int = 0,
    val matchNonce: Long = 0L,
    val turnNonce: Long = 0L
) {
    val activeSeats: List<CarromSeatConfig>
        get() = matchConfig.activeSeats

    val activeSeat: CarromSeatConfig
        get() = activeSeats[currentSeatIndex % activeSeats.size]

    val mode: CarromMode get() = matchConfig.mode

    val p1Name: String
        get() {
            val t1 = activeSeats.filter { it.team == 1 }
            return when {
                t1.isEmpty() -> "Team Ivory"
                t1.size > 1 -> "Team Ivory (${t1.first().name})"
                else -> t1.first().name
            }
        }

    val p2Name: String
        get() {
            val t2 = activeSeats.filter { it.team == 2 }
            return when {
                t2.isEmpty() -> "Team Onyx"
                t2.size > 1 -> "Team Onyx (${t2.first().name})"
                else -> t2.first().name
            }
        }

    val isHumanTurn: Boolean get() = activeSeat.effectiveIsHuman
    val strikerCoords: Pair<Float, Float> get() = CarromPhysics.strikerCoordsFor(activeSeat.side, strikerPos)
}

class CarromViewModel : ViewModel() {
    private var matchCounter: Long = 1L
    private var scheduledAiKey: Long = -1L

    private val _state = MutableStateFlow(CarromUiState(matchNonce = 1L))
    val state: StateFlow<CarromUiState> = _state.asStateFlow()

    private var simJob: Job? = null
    private var aiJob: Job? = null

    fun startNewGame(
        mode: CarromMode = _state.value.mode,
        difficulty: AiDifficulty = _state.value.matchConfig.difficulty
    ) {
        startCustomGame(CarromMatchConfig.fromMode(mode, difficulty))
    }

    fun startManualPlayers(count: Int, difficulty: AiDifficulty = _state.value.matchConfig.difficulty) {
        val clamped = count.coerceIn(2, 4)
        val cfg = when (clamped) {
            2 -> CarromMatchConfig.fromMode(CarromMode.PASS_AND_PLAY, difficulty)
            3 -> CarromMatchConfig.customPlayers(
                seats = listOf(
                    CarromSeatConfig(1, "Player 1", true, 1, CarromBaselineSide.BOTTOM, CarromControlType.HUMAN, com.example.data.AvatarIcon.CROWN, CarromSeatColor.CYAN),
                    CarromSeatConfig(2, "Player 2", true, 2, CarromBaselineSide.RIGHT, CarromControlType.HUMAN, com.example.data.AvatarIcon.DIAMOND, CarromSeatColor.ROSE),
                    CarromSeatConfig(3, "Player 3", true, 1, CarromBaselineSide.TOP, CarromControlType.HUMAN, com.example.data.AvatarIcon.STAR, CarromSeatColor.EMERALD),
                    CarromSeatConfig(4, "Player 4", false, 2, CarromBaselineSide.LEFT, CarromControlType.DISABLED, com.example.data.AvatarIcon.TROPHY, CarromSeatColor.GOLD)
                ),
                difficulty = difficulty
            )
            else -> CarromMatchConfig.fromMode(CarromMode.DOUBLES_4P, difficulty)
        }
        startCustomGame(cfg)
    }

    fun startCustomGame(config: CarromMatchConfig) {
        simJob?.cancel()
        aiJob?.cancel()
        scheduledAiKey = -1L
        val active = config.activeSeats
        val sanitized = if (active.size >= 2) config else CarromMatchConfig.fromMode(CarromMode.PASS_AND_PLAY, config.difficulty)
        val pieces = CarromPhysics.createInitialPieces()
        val firstSeat = sanitized.activeSeats.first()
        val (sx, sy) = CarromPhysics.strikerCoordsFor(firstSeat.side, 500f)
        val positioned = pieces.map {
            if (it.type == CoinType.STRIKER) it.copy(x = sx, y = sy, pocketed = false) else it
        }
        _state.value = CarromUiState(
            matchConfig = sanitized,
            pieces = positioned,
            currentSeatIndex = 0,
            strikerPos = 500f,
            seatScores = sanitized.activeSeats.associate { it.seatNumber to 0 },
            statusText = "${firstSeat.name}'s turn — Slide striker & pull back to shoot!",
            matchStartMs = System.currentTimeMillis(),
            matchNonce = ++matchCounter,
            turnNonce = 0L
        )
    }

    fun triggerAiTurnIfNeeded(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.winnerTeam != null || s.isHumanTurn || s.isShooting) return
        val key = s.matchNonce * 100_000L + s.turnNonce
        if (scheduledAiKey == key) return
        scheduledAiKey = key
        scheduleAiShot(key, soundFx, onMatchFinished)
    }

    private fun scheduleAiShot(
        key: Long,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, durationSec: Long) -> Unit
    ) {
        aiJob = viewModelScope.launch {
            delay(520L)
            val current = _state.value
            val currentKey = current.matchNonce * 100_000L + current.turnNonce
            // Strictly prevent AI from ever taking a human player's shot
            if (current.isHumanTurn || current.winnerTeam != null || current.isShooting || currentKey != key) return@launch
            val nextSeat = current.activeSeat
            val preferred = if (current.mode != CarromMode.FREESTYLE_AI) {
                if (nextSeat.team == 1) CoinType.WHITE else CoinType.BLACK
            } else null
            val (aiPos, aiVx, aiVy) = CarromPhysics.chooseAiShot(
                pieces = current.pieces,
                side = nextSeat.side,
                difficulty = current.matchConfig.difficulty,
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
            delay(240L)
            val latest = _state.value
            val latestKey = latest.matchNonce * 100_000L + latest.turnNonce
            if (!latest.isHumanTurn && latest.winnerTeam == null && !latest.isShooting && latestKey == key) {
                launchShot(aiVx, aiVy, soundFx, onMatchFinished)
            }
        }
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
        if (!s.isHumanTurn) return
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

    private fun resolveShotOutcome(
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
        val updatedSeatScores = s.seatScores.toMutableMap()
        var queenOwner = s.queenOwnerTeam
        var queenPending = s.queenPendingTeam
        var updatedPieces = s.pieces
        var keepTurn = false
        var statusNote: String

        if (strikerPocketed) {
            if (team == 1) t1Score = (t1Score - 10).coerceAtLeast(0) else t2Score = (t2Score - 10).coerceAtLeast(0)
            updatedSeatScores[seat.seatNumber] = ((updatedSeatScores[seat.seatNumber] ?: 0) - 10).coerceAtLeast(0)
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
                updatedSeatScores[seat.seatNumber] = (updatedSeatScores[seat.seatNumber] ?: 0) + ownCount * 10
                keepTurn = ownCount > 0 || nonStrikerCoins.contains(CoinType.QUEEN)
            } else {
                if (team == 1) t1Score += earnedPoints else t2Score += earnedPoints
                updatedSeatScores[seat.seatNumber] = (updatedSeatScores[seat.seatNumber] ?: 0) + earnedPoints
                keepTurn = nonStrikerCoins.isNotEmpty()
            }

            val pocketedQueenNow = nonStrikerCoins.contains(CoinType.QUEEN)
            val pocketedCoverCoin = nonStrikerCoins.any { it == CoinType.WHITE || it == CoinType.BLACK }

            if (queenPending == team) {
                if (pocketedCoverCoin) {
                    queenOwner = team
                    queenPending = null
                    if (team == 1) t1Score += 50 else t2Score += 50
                    updatedSeatScores[seat.seatNumber] = (updatedSeatScores[seat.seatNumber] ?: 0) + 50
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
                    updatedSeatScores[seat.seatNumber] = (updatedSeatScores[seat.seatNumber] ?: 0) + 50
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
            val humanWon = s.activeSeats.any { it.effectiveIsHuman && it.team == winnerTeam }
            val recordedScore = if (s.activeSeats.any { it.effectiveIsHuman && it.team == 1 }) t1Score else t2Score

            _state.update {
                it.copy(
                    pieces = updatedPieces,
                    isShooting = false,
                    team1Score = t1Score,
                    team2Score = t2Score,
                    seatScores = updatedSeatScores,
                    queenOwnerTeam = queenOwner,
                    queenPendingTeam = null,
                    winnerTeam = winnerTeam,
                    statusText = "$winnerLabel Wins the Board!",
                    matchRecorded = true,
                    sparkEvents = emptyList()
                )
            }
            if (!s.matchRecorded) {
                val outcome = if (humanWon) MatchOutcome.WIN else MatchOutcome.LOSS
                onMatchFinished(recordedScore.toLong(), outcome, durationSec)
            }
            return
        }

        val active = s.activeSeats
        val nextIdx = if (keepTurn) (s.currentSeatIndex % active.size) else (s.currentSeatIndex + 1) % active.size
        val nextSeat = active[nextIdx]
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
                seatScores = updatedSeatScores,
                queenOwnerTeam = queenOwner,
                queenPendingTeam = queenPending,
                sparkEvents = emptyList(),
                turnNonce = it.turnNonce + 1L,
                statusText = "$statusNote (${nextSeat.name}'s turn)"
            )
        }

        triggerAiTurnIfNeeded(soundFx, onMatchFinished)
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
            put("title", s.matchConfig.title)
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
                        put("h", seat.effectiveIsHuman)
                        put("ctrl", seat.control.name)
                        put("tm", seat.team)
                        put("sd", seat.side.name)
                        put("av", seat.avatar.id)
                        put("col", seat.seatColor.id)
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
            modeLabel = s.matchConfig.title,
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
            val seatArr = obj.getJSONArray("seats")
            val restoredSeats = mutableListOf<CarromSeatConfig>()
            for (i in 0 until seatArr.length()) {
                val item = seatArr.getJSONObject(i)
                val sn = item.getInt("s")
                val fallbackHuman = item.optBoolean("h", true)
                val ctrlName = item.optString("ctrl", if (fallbackHuman) "HUMAN" else "AI")
                val ctrl = runCatching { CarromControlType.valueOf(ctrlName) }.getOrDefault(CarromControlType.HUMAN)
                val sideFallback = when (sn) {
                    1 -> CarromBaselineSide.BOTTOM
                    2 -> if (seatArr.length() == 2) CarromBaselineSide.TOP else CarromBaselineSide.RIGHT
                    3 -> CarromBaselineSide.TOP
                    else -> CarromBaselineSide.LEFT
                }
                val side = runCatching { CarromBaselineSide.valueOf(item.optString("sd", sideFallback.name)) }.getOrDefault(sideFallback)
                val team = item.optInt("tm", if (sn % 2 == 1) 1 else 2)
                restoredSeats.add(
                    CarromSeatConfig(
                        seatNumber = sn,
                        name = item.getString("n"),
                        isHuman = ctrl == CarromControlType.HUMAN,
                        team = team,
                        side = side,
                        control = ctrl,
                        avatar = com.example.data.AvatarIcon.fromId(item.optString("av", "bolt")),
                        seatColor = CarromSeatColor.fromId(item.optString("col", "cyan"))
                    )
                )
            }
            val config = CarromMatchConfig(
                mode = mode,
                difficulty = diff,
                seats = restoredSeats,
                title = obj.optString("title", mode.label)
            )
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
            val active = config.activeSeats
            val seatIdx = obj.optInt("seatIdx", 0) % active.size
            val nextSeat = active[seatIdx]
            val safePos = CarromPhysics.findNearestClearBaselinePos(pieces, nextSeat.side, 500f)
            val (nx, ny) = CarromPhysics.strikerCoordsFor(nextSeat.side, safePos)
            val fixedPieces = pieces.map { p ->
                if (p.type == CoinType.STRIKER) p.copy(x = nx, y = ny, vx = 0f, vy = 0f, pocketed = false)
                else p
            }
            val qo = obj.optInt("qo", 0)
            val qp = obj.optInt("qp", 0)
            simJob?.cancel()
            aiJob?.cancel()
            scheduledAiKey = -1L
            _state.value = CarromUiState(
                matchConfig = config,
                pieces = fixedPieces,
                currentSeatIndex = seatIdx,
                strikerPos = safePos,
                team1Score = obj.optInt("t1", 0),
                team2Score = obj.optInt("t2", 0),
                seatScores = active.associate { it.seatNumber to 0 },
                queenOwnerTeam = if (qo in 1..2) qo else null,
                queenPendingTeam = if (qp in 1..2) qp else null,
                turnCount = obj.optInt("turns", 1),
                statusText = "Match recovered — ${nextSeat.name}'s turn",
                matchNonce = ++matchCounter,
                turnNonce = 1L
            )
            true
        }.getOrDefault(false)
    }

    override fun onCleared() {
        super.onCleared()
        simJob?.cancel()
        aiJob?.cancel()
    }
}
