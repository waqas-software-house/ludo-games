package com.example.games.bubble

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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class FlyingBubble(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: BubbleColor,
    val powerUp: BubblePowerUp = BubblePowerUp.NONE
)

data class BubbleBurstEvent(
    val id: Long,
    val x: Float,
    val y: Float,
    val color: BubbleColor
)

data class FallingBubbleDrop(
    val id: Long,
    var x: Float,
    var y: Float,
    var vy: Float,
    val color: BubbleColor
)

data class BubbleUiState(
    val level: Int = 1,
    val grid: Map<Pair<Int, Int>, BubbleColor> = emptyMap(),
    val currentBubble: BubbleColor = BubbleColor.CYAN,
    val nextBubble: BubbleColor = BubbleColor.ROSE,
    val aimAngleRad: Float = 0f,
    val flyingBubble: FlyingBubble? = null,
    val score: Long = 0L,
    val shotsUntilDescent: Int = 6,
    val activePowerUp: BubblePowerUp = BubblePowerUp.NONE,
    val bombCharges: Int = 1,
    val rainbowCharges: Int = 1,
    val laserCharges: Int = 1,
    val powerChargePct: Int = 0,
    val isDailyChallenge: Boolean = false,
    val dailySeed: Int? = null,
    val burstEvents: List<BubbleBurstEvent> = emptyList(),
    val levelCleared: Boolean = false,
    val gameOver: Boolean = false,
    val lastComboText: String? = null,
    val matchStartMs: Long = System.currentTimeMillis(),
    val matchRecorded: Boolean = false
)

class BubbleViewModel : ViewModel() {
    private val _state = MutableStateFlow(createLevelState(1, 0L, null))
    val state: StateFlow<BubbleUiState> = _state.asStateFlow()

    private var flightJob: Job? = null
    private var burstSeq = 0L

    private fun createLevelState(
        level: Int,
        carryScore: Long,
        dailySeed: Int?,
        bombCharges: Int = 1,
        rainbowCharges: Int = 1,
        laserCharges: Int = 1
    ): BubbleUiState {
        val grid = BubbleGeometry.generateLevelGrid(level, dailySeed)
        val rng = if (dailySeed != null) Random(dailySeed + level * 31) else Random.Default
        val activeColors = grid.values.distinct().ifEmpty { BubbleColor.entries.take(4) }
        return BubbleUiState(
            level = level,
            grid = grid,
            currentBubble = activeColors[rng.nextInt(activeColors.size)],
            nextBubble = activeColors[rng.nextInt(activeColors.size)],
            aimAngleRad = 0f,
            score = carryScore,
            shotsUntilDescent = 6,
            bombCharges = bombCharges,
            rainbowCharges = rainbowCharges,
            laserCharges = laserCharges,
            isDailyChallenge = dailySeed != null,
            dailySeed = dailySeed,
            matchStartMs = System.currentTimeMillis()
        )
    }

    fun startNewGame(dailySeed: Int? = null) {
        flightJob?.cancel()
        _state.value = createLevelState(1, 0L, dailySeed)
    }

    fun nextLevel() {
        flightJob?.cancel()
        val s = _state.value
        _state.value = createLevelState(
            level = s.level + 1,
            carryScore = s.score,
            dailySeed = s.dailySeed,
            bombCharges = s.bombCharges.coerceAtLeast(1),
            rainbowCharges = s.rainbowCharges.coerceAtLeast(1),
            laserCharges = s.laserCharges.coerceAtLeast(1)
        )
    }

    fun selectPowerUp(powerUp: BubblePowerUp) {
        val s = _state.value
        if (s.flyingBubble != null || s.gameOver || s.levelCleared) return
        val hasCharge = when (powerUp) {
            BubblePowerUp.NONE -> true
            BubblePowerUp.BOMB -> s.bombCharges > 0
            BubblePowerUp.RAINBOW -> s.rainbowCharges > 0
            BubblePowerUp.LASER -> s.laserCharges > 0
        }
        if (!hasCharge) return
        _state.update {
            it.copy(
                activePowerUp = if (it.activePowerUp == powerUp) BubblePowerUp.NONE else powerUp
            )
        }
    }

    fun updateAimFromArenaPoint(arenaX: Float, arenaY: Float) {
        val s = _state.value
        if (s.flyingBubble != null || s.gameOver || s.levelCleared) return
        val dx = arenaX - BubbleGeometry.LAUNCHER_X
        val dy = (BubbleGeometry.LAUNCHER_Y - arenaY).coerceAtLeast(60f)
        val angle = atan2(dx, dy).coerceIn(-1.26f, 1.26f)
        _state.update { it.copy(aimAngleRad = angle) }
    }

    fun swapBubbles() {
        val s = _state.value
        if (s.flyingBubble != null || s.gameOver || s.levelCleared) return
        _state.update { it.copy(currentBubble = it.nextBubble, nextBubble = it.currentBubble) }
    }

    fun shoot(
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        if (s.flyingBubble != null || s.gameOver || s.levelCleared) return

        val power = s.activePowerUp
        if (power == BubblePowerUp.LASER) {
            fireLaserBeam(s, soundFx, onMatchFinished)
            return
        }

        val speed = 35f
        val vx = sin(s.aimAngleRad) * speed
        val vy = -cos(s.aimAngleRad) * speed
        val shotColor = s.currentBubble

        soundFx.playMoveTick()
        _state.update {
            it.copy(
                flyingBubble = FlyingBubble(
                    x = BubbleGeometry.LAUNCHER_X,
                    y = BubbleGeometry.LAUNCHER_Y,
                    vx = vx,
                    vy = vy,
                    color = shotColor,
                    powerUp = power
                ),
                activePowerUp = BubblePowerUp.NONE,
                bombCharges = if (power == BubblePowerUp.BOMB) (it.bombCharges - 1).coerceAtLeast(0) else it.bombCharges,
                rainbowCharges = if (power == BubblePowerUp.RAINBOW) (it.rainbowCharges - 1).coerceAtLeast(0) else it.rainbowCharges,
                lastComboText = null
            )
        }

        flightJob?.cancel()
        flightJob = viewModelScope.launch {
            while (true) {
                val curr = _state.value.flyingBubble ?: break
                var nx = curr.x + curr.vx
                var ny = curr.y + curr.vy
                var nvx = curr.vx
                val nvy = curr.vy

                if (nx <= BubbleGeometry.BUBBLE_RADIUS) {
                    nx = BubbleGeometry.BUBBLE_RADIUS
                    nvx = abs(nvx)
                } else if (nx >= BubbleGeometry.ARENA_W - BubbleGeometry.BUBBLE_RADIUS) {
                    nx = BubbleGeometry.ARENA_W - BubbleGeometry.BUBBLE_RADIUS
                    nvx = -abs(nvx)
                }

                val currentGrid = _state.value.grid
                val hitCeiling = ny <= BubbleGeometry.BUBBLE_RADIUS
                val hitBubble = currentGrid.keys.any { (r, c) ->
                    val (cx, cy) = BubbleGeometry.cellCenter(r, c)
                    hypot(nx - cx, ny - cy) <= BubbleGeometry.BUBBLE_RADIUS * 1.85f
                }

                if (hitCeiling || hitBubble) {
                    handleImpact(nx, ny, shotColor, curr.powerUp, soundFx, onMatchFinished)
                    break
                }

                _state.update {
                    it.copy(flyingBubble = curr.copy(x = nx, y = ny, vx = nvx, vy = nvy))
                }
                delay(16L)
            }
        }
    }

    private fun fireLaserBeam(
        s: BubbleUiState,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
    ) {
        val mutableGrid = s.grid.toMutableMap()
        val hitCells = BubbleGeometry.findLaserLineCells(s.aimAngleRad, mutableGrid)
        val bursts = mutableListOf<BubbleBurstEvent>()
        hitCells.forEach { pos ->
            val removedColor = mutableGrid.remove(pos) ?: BubbleColor.CYAN
            val (cx, cy) = BubbleGeometry.cellCenter(pos.first, pos.second)
            bursts.add(BubbleBurstEvent(++burstSeq, cx, cy, removedColor))
        }
        val orphans = BubbleGeometry.findFloatingOrphans(mutableGrid)
        orphans.forEach { pos ->
            val col = mutableGrid.remove(pos) ?: BubbleColor.CYAN
            val (cx, cy) = BubbleGeometry.cellCenter(pos.first, pos.second)
            bursts.add(BubbleBurstEvent(++burstSeq, cx, cy, col))
        }
        soundFx.playPowerUp()
        finalizeGridResolution(
            s = s.copy(
                activePowerUp = BubblePowerUp.NONE,
                laserCharges = (s.laserCharges - 1).coerceAtLeast(0)
            ),
            mutableGrid = mutableGrid,
            poppedCount = hitCells.size,
            droppedCount = orphans.size,
            bursts = bursts,
            powerLabel = if (hitCells.isNotEmpty()) "Cyber Beam x${hitCells.size}!" else "Laser Sweep",
            advanceDescent = false,
            soundFx = soundFx,
            onMatchFinished = onMatchFinished
        )
    }

    private fun handleImpact(
        x: Float,
        y: Float,
        color: BubbleColor,
        powerUp: BubblePowerUp,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
    ) {
        val s = _state.value
        val mutableGrid = s.grid.toMutableMap()
        val snapCell = BubbleGeometry.findSnapCell(x, y, mutableGrid)
        mutableGrid[snapCell] = color

        val toPop: Set<Pair<Int, Int>> = when (powerUp) {
            BubblePowerUp.BOMB -> BubbleGeometry.findBombBlastCells(snapCell, mutableGrid)
            BubblePowerUp.RAINBOW -> BubbleGeometry.findPrismMatches(snapCell, mutableGrid)
            else -> {
                val c = BubbleGeometry.findConnectedCluster(snapCell, color, mutableGrid)
                if (c.size >= 3) c else emptySet()
            }
        }

        val bursts = mutableListOf<BubbleBurstEvent>()
        var droppedCount = 0
        if (toPop.isNotEmpty()) {
            toPop.forEach { pos ->
                val popCol = mutableGrid.remove(pos) ?: color
                val (cx, cy) = BubbleGeometry.cellCenter(pos.first, pos.second)
                bursts.add(BubbleBurstEvent(++burstSeq, cx, cy, popCol))
            }
            val orphans = BubbleGeometry.findFloatingOrphans(mutableGrid)
            orphans.forEach { pos ->
                val dropCol = mutableGrid.remove(pos) ?: color
                val (cx, cy) = BubbleGeometry.cellCenter(pos.first, pos.second)
                bursts.add(BubbleBurstEvent(++burstSeq, cx, cy, dropCol))
            }
            droppedCount = orphans.size
            if (powerUp != BubblePowerUp.NONE) soundFx.playPowerUp() else soundFx.playPop(toPop.size + droppedCount)
        }

        finalizeGridResolution(
            s = s,
            mutableGrid = mutableGrid,
            poppedCount = toPop.size,
            droppedCount = droppedCount,
            bursts = bursts,
            powerLabel = when (powerUp) {
                BubblePowerUp.BOMB -> "Bomb Blast!"
                BubblePowerUp.RAINBOW -> "Prism Burst!"
                else -> null
            },
            advanceDescent = toPop.isEmpty(),
            soundFx = soundFx,
            onMatchFinished = onMatchFinished
        )
    }

    private fun finalizeGridResolution(
        s: BubbleUiState,
        mutableGrid: MutableMap<Pair<Int, Int>, BubbleColor>,
        poppedCount: Int,
        droppedCount: Int,
        bursts: List<BubbleBurstEvent>,
        powerLabel: String?,
        advanceDescent: Boolean,
        soundFx: SoundFxManager,
        onMatchFinished: (score: Long, outcome: MatchOutcome, levelReached: Long, durationSec: Long) -> Unit
    ) {
        var shotsLeft = s.shotsUntilDescent
        if (advanceDescent) {
            shotsLeft -= 1
            if (shotsLeft <= 0) {
                shotsLeft = 6
                val shifted = mutableMapOf<Pair<Int, Int>, BubbleColor>()
                mutableGrid.forEach { (pos, col) ->
                    val nr = pos.first + 1
                    val nc = pos.second.coerceAtMost(BubbleGeometry.colsForRow(nr) - 1)
                    if (nr <= BubbleGeometry.MAX_ROWS) shifted[nr to nc] = col
                }
                val palette = mutableGrid.values.distinct().ifEmpty { BubbleColor.entries.take(4) }
                for (c in 0 until BubbleGeometry.colsForRow(0)) {
                    shifted[0 to c] = palette.random()
                }
                mutableGrid.clear()
                mutableGrid.putAll(shifted)
            }
        }

        val pointsEarned = (poppedCount * 25L) + (droppedCount * 45L)
        val newScore = s.score + pointsEarned
        var newCharge = s.powerChargePct + (poppedCount + droppedCount) * 8
        var addBomb = 0
        var addRainbow = 0
        var addLaser = 0
        if (newCharge >= 100) {
            newCharge -= 100
            when ((poppedCount + s.level) % 3) {
                0 -> addBomb = 1
                1 -> addRainbow = 1
                else -> addLaser = 1
            }
        }

        val cleared = mutableGrid.isEmpty()
        val overflowed = mutableGrid.keys.any { it.first >= BubbleGeometry.DANGER_ROW }
        val remainingPalette = mutableGrid.values.distinct().ifEmpty { BubbleColor.entries.take(4) }
        val refreshedCurrent = if (s.nextBubble in remainingPalette) s.nextBubble else remainingPalette.random()
        val refreshedNext = remainingPalette.random()
        val durationSec = ((System.currentTimeMillis() - s.matchStartMs) / 1000L).coerceAtLeast(1L)

        val comboLabel = when {
            powerLabel != null && pointsEarned > 0 -> "+$pointsEarned $powerLabel"
            droppedCount > 0 -> "+$pointsEarned ($poppedCount Pop + $droppedCount Drop!)"
            poppedCount >= 4 -> "+$pointsEarned Great Combo!"
            poppedCount >= 3 -> "+$pointsEarned"
            else -> null
        }

        if (cleared) {
            soundFx.playWin()
            val bonus = 250L * s.level
            val totalScore = newScore + bonus
            _state.update {
                it.copy(
                    grid = emptyMap(),
                    flyingBubble = null,
                    score = totalScore,
                    burstEvents = bursts,
                    levelCleared = true,
                    lastComboText = "+$bonus Level Clear Bonus!",
                    matchRecorded = true
                )
            }
            onMatchFinished(totalScore, MatchOutcome.COMPLETED, s.level.toLong(), durationSec)
        } else if (overflowed) {
            _state.update {
                it.copy(
                    grid = mutableGrid,
                    flyingBubble = null,
                    score = newScore,
                    burstEvents = bursts,
                    gameOver = true,
                    matchRecorded = true
                )
            }
            onMatchFinished(newScore, MatchOutcome.LOSS, s.level.toLong(), durationSec)
        } else {
            _state.update {
                it.copy(
                    grid = mutableGrid,
                    flyingBubble = null,
                    currentBubble = refreshedCurrent,
                    nextBubble = refreshedNext,
                    score = newScore,
                    shotsUntilDescent = shotsLeft,
                    powerChargePct = newCharge,
                    bombCharges = (s.bombCharges + addBomb).coerceAtMost(5),
                    rainbowCharges = (s.rainbowCharges + addRainbow).coerceAtMost(5),
                    laserCharges = (s.laserCharges + addLaser).coerceAtMost(5),
                    burstEvents = bursts,
                    lastComboText = comboLabel
                )
            }
        }
    }

    fun buildRecoverySnapshot(): MatchRecoverySnapshot? {
        val s = _state.value
        if (s.gameOver || s.levelCleared || s.grid.isEmpty()) return null
        val cellsArr = JSONArray()
        s.grid.forEach { (pos, col) ->
            cellsArr.put(JSONObject().apply {
                put("r", pos.first)
                put("c", pos.second)
                put("col", col.name)
            })
        }
        val payload = JSONObject().apply {
            put("level", s.level)
            put("score", s.score)
            put("shots", s.shotsUntilDescent)
            put("cur", s.currentBubble.name)
            put("nxt", s.nextBubble.name)
            put("bomb", s.bombCharges)
            put("rainbow", s.rainbowCharges)
            put("laser", s.laserCharges)
            put("charge", s.powerChargePct)
            put("dailySeed", s.dailySeed ?: -1)
            put("cells", cellsArr)
        }
        return MatchRecoverySnapshot(
            gameKey = GameKey.BUBBLE,
            modeLabel = if (s.isDailyChallenge) "Daily Challenge" else "Level ${s.level}",
            summary = "Lv.${s.level} • Score ${s.score}",
            payloadJson = payload.toString(),
            savedAtMs = System.currentTimeMillis()
        )
    }

    fun restoreFromRecovery(snapshot: MatchRecoverySnapshot): Boolean {
        return runCatching {
            val obj = JSONObject(snapshot.payloadJson)
            val arr = obj.getJSONArray("cells")
            val restoredGrid = mutableMapOf<Pair<Int, Int>, BubbleColor>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                restoredGrid[item.getInt("r") to item.getInt("c")] =
                    BubbleColor.valueOf(item.getString("col"))
            }
            if (restoredGrid.isEmpty()) return false
            val seedRaw = obj.optInt("dailySeed", -1)
            flightJob?.cancel()
            _state.value = BubbleUiState(
                level = obj.optInt("level", 1),
                grid = restoredGrid,
                currentBubble = BubbleColor.valueOf(obj.optString("cur", BubbleColor.CYAN.name)),
                nextBubble = BubbleColor.valueOf(obj.optString("nxt", BubbleColor.ROSE.name)),
                score = obj.optLong("score", 0L),
                shotsUntilDescent = obj.optInt("shots", 6),
                bombCharges = obj.optInt("bomb", 1),
                rainbowCharges = obj.optInt("rainbow", 1),
                laserCharges = obj.optInt("laser", 1),
                powerChargePct = obj.optInt("charge", 0),
                isDailyChallenge = seedRaw >= 0,
                dailySeed = if (seedRaw >= 0) seedRaw else null
            )
            true
        }.getOrDefault(false)
    }

    override fun onCleared() {
        super.onCleared()
        flightJob?.cancel()
    }
}
