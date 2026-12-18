package com.example.games.carrom

import com.example.data.AiDifficulty
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class CoinType { WHITE, BLACK, QUEEN, STRIKER }

enum class CarromMode(val label: String, val seatCount: Int, val isTeamDoubles: Boolean) {
    FREESTYLE_AI("Singles AI", 2, false),
    PASS_AND_PLAY("Singles 2P", 2, false),
    DOUBLES_AI("Doubles AI", 4, true),
    DOUBLES_4P("Doubles 4P", 4, true)
}

enum class CarromControlType {
    HUMAN,
    AI,
    DISABLED
}

enum class CarromSeatColor(
    val id: String,
    val label: String,
    val composeColor: androidx.compose.ui.graphics.Color,
    val rgb: Triple<Float, Float, Float>
) {
    CYAN("cyan", "Cyan", androidx.compose.ui.graphics.Color(0xFF06B6D4), Triple(0.14f, 0.78f, 0.96f)),
    GOLD("gold", "Gold", androidx.compose.ui.graphics.Color(0xFFF59E0B), Triple(0.96f, 0.72f, 0.14f)),
    EMERALD("emerald", "Emerald", androidx.compose.ui.graphics.Color(0xFF10B981), Triple(0.10f, 0.80f, 0.54f)),
    ROSE("rose", "Ruby", androidx.compose.ui.graphics.Color(0xFFF43F5E), Triple(0.95f, 0.24f, 0.42f)),
    VIOLET("violet", "Violet", androidx.compose.ui.graphics.Color(0xFFA855F7), Triple(0.68f, 0.35f, 0.98f)),
    ICE("ice", "Silver", androidx.compose.ui.graphics.Color(0xFFE2E8F0), Triple(0.88f, 0.92f, 0.98f));

    companion object {
        fun fromId(raw: String): CarromSeatColor =
            entries.firstOrNull { it.id == raw } ?: CYAN
    }
}

enum class CarromBaselineSide(val label: String) {
    BOTTOM("South"), // Seat 1 (y = 824, moves along X)
    RIGHT("East"),   // Seat 2 (x = 824, moves along Y)
    TOP("North"),    // Seat 3 (or Seat 2 in 2P) (y = 176, moves along X)
    LEFT("West")     // Seat 4 (x = 176, moves along Y)
}

data class CarromSeatConfig(
    val seatNumber: Int, // 1..4
    val name: String,
    val isHuman: Boolean,
    val team: Int, // 1 (Ivory) or 2 (Onyx)
    val side: CarromBaselineSide,
    val control: CarromControlType = if (isHuman) CarromControlType.HUMAN else CarromControlType.AI,
    val avatar: com.example.data.AvatarIcon = com.example.data.AvatarIcon.BOLT,
    val seatColor: CarromSeatColor = if (team == 1) CarromSeatColor.CYAN else CarromSeatColor.GOLD
) {
    val effectiveIsHuman: Boolean get() = control == CarromControlType.HUMAN
    val isActive: Boolean get() = control != CarromControlType.DISABLED
}

data class CarromMatchConfig(
    val mode: CarromMode,
    val difficulty: AiDifficulty = AiDifficulty.NORMAL,
    val seats: List<CarromSeatConfig>,
    val title: String = mode.label
) {
    val activeSeats: List<CarromSeatConfig>
        get() = seats.filter { it.isActive }.ifEmpty { seats.take(2) }

    companion object {
        fun fromMode(
            mode: CarromMode,
            difficulty: AiDifficulty = AiDifficulty.NORMAL,
            customNames: Map<Int, String> = emptyMap(),
            customHuman: Map<Int, Boolean> = emptyMap()
        ): CarromMatchConfig {
            val seats = when (mode) {
                CarromMode.FREESTYLE_AI -> listOf(
                    CarromSeatConfig(1, customNames[1] ?: "Player 1", customHuman[1] ?: true, 1, CarromBaselineSide.BOTTOM, if (customHuman[1] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.CROWN, CarromSeatColor.CYAN),
                    CarromSeatConfig(2, customNames[2] ?: "AI Striker", customHuman[2] ?: false, 2, CarromBaselineSide.TOP, if (customHuman[2] == true) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.BOLT, CarromSeatColor.ROSE)
                )
                CarromMode.PASS_AND_PLAY -> listOf(
                    CarromSeatConfig(1, customNames[1] ?: "Player 1", customHuman[1] ?: true, 1, CarromBaselineSide.BOTTOM, if (customHuman[1] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.CROWN, CarromSeatColor.CYAN),
                    CarromSeatConfig(2, customNames[2] ?: "Player 2", customHuman[2] ?: true, 2, CarromBaselineSide.TOP, if (customHuman[2] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.DIAMOND, CarromSeatColor.GOLD)
                )
                CarromMode.DOUBLES_AI -> listOf(
                    CarromSeatConfig(1, customNames[1] ?: "You (S)", customHuman[1] ?: true, 1, CarromBaselineSide.BOTTOM, if (customHuman[1] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.CROWN, CarromSeatColor.CYAN),
                    CarromSeatConfig(2, customNames[2] ?: "Bot East", customHuman[2] ?: false, 2, CarromBaselineSide.RIGHT, if (customHuman[2] == true) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.BOLT, CarromSeatColor.ROSE),
                    CarromSeatConfig(3, customNames[3] ?: "Ally North", customHuman[3] ?: false, 1, CarromBaselineSide.TOP, if (customHuman[3] == true) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.STAR, CarromSeatColor.EMERALD),
                    CarromSeatConfig(4, customNames[4] ?: "Bot West", customHuman[4] ?: false, 2, CarromBaselineSide.LEFT, if (customHuman[4] == true) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.TROPHY, CarromSeatColor.GOLD)
                )
                CarromMode.DOUBLES_4P -> listOf(
                    CarromSeatConfig(1, customNames[1] ?: "Player 1", customHuman[1] ?: true, 1, CarromBaselineSide.BOTTOM, if (customHuman[1] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.CROWN, CarromSeatColor.CYAN),
                    CarromSeatConfig(2, customNames[2] ?: "Player 2", customHuman[2] ?: true, 2, CarromBaselineSide.RIGHT, if (customHuman[2] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.DIAMOND, CarromSeatColor.ROSE),
                    CarromSeatConfig(3, customNames[3] ?: "Player 3", customHuman[3] ?: true, 1, CarromBaselineSide.TOP, if (customHuman[3] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.STAR, CarromSeatColor.EMERALD),
                    CarromSeatConfig(4, customNames[4] ?: "Player 4", customHuman[4] ?: true, 2, CarromBaselineSide.LEFT, if (customHuman[4] != false) CarromControlType.HUMAN else CarromControlType.AI, com.example.data.AvatarIcon.TROPHY, CarromSeatColor.GOLD)
                )
            }
            return CarromMatchConfig(mode = mode, difficulty = difficulty, seats = seats, title = mode.label)
        }

        fun customPlayers(
            seats: List<CarromSeatConfig>,
            difficulty: AiDifficulty = AiDifficulty.NORMAL,
            baseMode: CarromMode = CarromMode.DOUBLES_4P
        ): CarromMatchConfig {
            val activeCount = seats.count { it.isActive }.coerceIn(2, 4)
            val humanCount = seats.count { it.isActive && it.effectiveIsHuman }
            val aiCount = seats.count { it.isActive && !it.effectiveIsHuman }
            val resolvedMode = when {
                activeCount == 2 && aiCount == 1 -> CarromMode.FREESTYLE_AI
                activeCount == 2 && aiCount == 0 -> CarromMode.PASS_AND_PLAY
                aiCount > 0 -> CarromMode.DOUBLES_AI
                else -> baseMode
            }
            val title = when {
                aiCount == 0 -> "${activeCount}P Manual"
                humanCount == 1 -> "${activeCount}P vs AI"
                else -> "${activeCount}P Custom"
            }
            return CarromMatchConfig(
                mode = resolvedMode,
                difficulty = difficulty,
                seats = seats,
                title = title
            )
        }
    }
}

data class CarromPiece(
    val id: Int,
    val type: CoinType,
    val x: Float,
    val y: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val radius: Float = if (type == CoinType.STRIKER) CarromPhysics.STRIKER_RADIUS else CarromPhysics.COIN_RADIUS,
    val mass: Float = if (type == CoinType.STRIKER) 2.6f else 1.0f,
    val pocketed: Boolean = false
)

object CarromPhysics {
    const val BOARD_SIZE = 1000f
    const val WALL_MIN = 64f
    const val WALL_MAX = 936f
    const val COIN_RADIUS = 17.5f
    const val STRIKER_RADIUS = 23.5f
    const val POCKET_RADIUS = 37f
    const val BASELINE_BOTTOM_Y = 824f
    const val BASELINE_TOP_Y = 176f
    const val BASELINE_LEFT_X = 176f
    const val BASELINE_RIGHT_X = 824f
    const val BASELINE_MIN = 210f
    const val BASELINE_MAX = 790f

    // Legacy compatibility aliases
    const val BASELINE_X_MIN = BASELINE_MIN
    const val BASELINE_X_MAX = BASELINE_MAX

    val POCKETS = listOf(
        94f to 94f,
        906f to 94f,
        94f to 906f,
        906f to 906f
    )

    fun createInitialPieces(): List<CarromPiece> {
        val list = mutableListOf<CarromPiece>()
        var nextId = 1
        list.add(CarromPiece(id = nextId++, type = CoinType.QUEEN, x = 500f, y = 500f))

        val r1 = COIN_RADIUS * 2.08f
        for (i in 0 until 6) {
            val angle = Math.toRadians((i * 60).toDouble())
            val type = if (i % 2 == 0) CoinType.WHITE else CoinType.BLACK
            list.add(
                CarromPiece(
                    id = nextId++,
                    type = type,
                    x = 500f + (r1 * cos(angle)).toFloat(),
                    y = 500f + (r1 * sin(angle)).toFloat()
                )
            )
        }

        val r2 = COIN_RADIUS * 4.10f
        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30 + 15).toDouble())
            val type = if (i % 2 == 0) CoinType.WHITE else CoinType.BLACK
            list.add(
                CarromPiece(
                    id = nextId++,
                    type = type,
                    x = 500f + (r2 * cos(angle)).toFloat(),
                    y = 500f + (r2 * sin(angle)).toFloat()
                )
            )
        }

        list.add(CarromPiece(id = 0, type = CoinType.STRIKER, x = 500f, y = BASELINE_BOTTOM_Y))
        return list
    }

    fun strikerCoordsFor(side: CarromBaselineSide, sliderPos: Float): Pair<Float, Float> {
        val pos = sliderPos.coerceIn(BASELINE_MIN, BASELINE_MAX)
        return when (side) {
            CarromBaselineSide.BOTTOM -> pos to BASELINE_BOTTOM_Y
            CarromBaselineSide.TOP -> pos to BASELINE_TOP_Y
            CarromBaselineSide.RIGHT -> BASELINE_RIGHT_X to pos
            CarromBaselineSide.LEFT -> BASELINE_LEFT_X to pos
        }
    }

    fun isStrikerSpotClear(pieces: List<CarromPiece>, x: Float, y: Float): Boolean {
        return pieces.none { p ->
            p.type != CoinType.STRIKER && !p.pocketed &&
                hypot(p.x - x, p.y - y) < (p.radius + STRIKER_RADIUS + 2f)
        }
    }

    fun findNearestClearBaselineX(pieces: List<CarromPiece>, targetX: Float, y: Float): Float {
        val clamped = targetX.coerceIn(BASELINE_MIN, BASELINE_MAX)
        if (isStrikerSpotClear(pieces, clamped, y)) return clamped
        for (offset in 10..400 step 10) {
            val right = (clamped + offset).coerceIn(BASELINE_MIN, BASELINE_MAX)
            if (isStrikerSpotClear(pieces, right, y)) return right
            val left = (clamped - offset).coerceIn(BASELINE_MIN, BASELINE_MAX)
            if (isStrikerSpotClear(pieces, left, y)) return left
        }
        return clamped
    }

    fun findNearestClearBaselinePos(pieces: List<CarromPiece>, side: CarromBaselineSide, targetPos: Float): Float {
        val clamped = targetPos.coerceIn(BASELINE_MIN, BASELINE_MAX)
        val (cx, cy) = strikerCoordsFor(side, clamped)
        if (isStrikerSpotClear(pieces, cx, cy)) return clamped
        for (offset in 10..400 step 10) {
            val hi = (clamped + offset).coerceIn(BASELINE_MIN, BASELINE_MAX)
            val (hx, hy) = strikerCoordsFor(side, hi)
            if (isStrikerSpotClear(pieces, hx, hy)) return hi
            val lo = (clamped - offset).coerceIn(BASELINE_MIN, BASELINE_MAX)
            val (lx, ly) = strikerCoordsFor(side, lo)
            if (isStrikerSpotClear(pieces, lx, ly)) return lo
        }
        return clamped
    }

    fun findCenterReturnSpot(pieces: List<CarromPiece>): Pair<Float, Float> {
        fun spotClear(x: Float, y: Float) = pieces.none { p ->
            p.type != CoinType.STRIKER && !p.pocketed && hypot(p.x - x, p.y - y) < COIN_RADIUS * 2.05f
        }
        if (spotClear(500f, 500f)) return 500f to 500f
        for (ring in 1..6) {
            val rad = ring * COIN_RADIUS * 2.1f
            for (deg in 0 until 360 step 30) {
                val r = Math.toRadians(deg.toDouble())
                val cx = 500f + (rad * cos(r)).toFloat()
                val cy = 500f + (rad * sin(r)).toFloat()
                if (spotClear(cx, cy)) return cx to cy
            }
        }
        return 500f to 500f
    }

    data class StepResult(
        val pieces: List<CarromPiece>,
        val newlyPocketed: List<CoinType>,
        val anyMoving: Boolean,
        val hadCollision: Boolean,
        val collisionPoints: List<Pair<Float, Float>>
    )

    fun stepSimulation(currentPieces: List<CarromPiece>): StepResult {
        val arr = currentPieces.toMutableList()
        val pocketedThisStep = mutableListOf<CoinType>()
        val collisions = mutableListOf<Pair<Float, Float>>()
        var hadCollision = false
        val subSteps = 4
        val dt = 1f / subSteps
        val frictionPerSubStep = 0.9945f

        repeat(subSteps) {
            for (i in arr.indices) {
                val p = arr[i]
                if (p.pocketed) continue
                var nx = p.x + p.vx * dt
                var ny = p.y + p.vy * dt
                var nvx = p.vx * frictionPerSubStep
                var nvy = p.vy * frictionPerSubStep

                val minCoord = WALL_MIN + p.radius
                val maxCoord = WALL_MAX - p.radius
                if (nx < minCoord) {
                    nx = minCoord
                    nvx = -nvx * 0.82f
                    hadCollision = true
                } else if (nx > maxCoord) {
                    nx = maxCoord
                    nvx = -nvx * 0.82f
                    hadCollision = true
                }
                if (ny < minCoord) {
                    ny = minCoord
                    nvy = -nvy * 0.82f
                    hadCollision = true
                } else if (ny > maxCoord) {
                    ny = maxCoord
                    nvy = -nvy * 0.82f
                    hadCollision = true
                }

                val inPocket = POCKETS.any { (px, py) ->
                    hypot(nx - px, ny - py) <= (POCKET_RADIUS - p.radius * 0.25f)
                }
                if (inPocket) {
                    pocketedThisStep.add(p.type)
                    arr[i] = p.copy(x = nx, y = ny, vx = 0f, vy = 0f, pocketed = true)
                } else {
                    arr[i] = p.copy(x = nx, y = ny, vx = nvx, vy = nvy)
                }
            }

            for (i in 0 until arr.size) {
                val a = arr[i]
                if (a.pocketed) continue
                for (j in i + 1 until arr.size) {
                    val b = arr[j]
                    if (b.pocketed) continue

                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val minDist = a.radius + b.radius
                    val distSq = dx * dx + dy * dy
                    if (distSq < minDist * minDist && distSq > 0.0001f) {
                        val dist = sqrt(distSq)
                        val nx = dx / dist
                        val ny = dy / dist
                        val overlap = minDist - dist
                        val totalMass = a.mass + b.mass
                        val aMove = overlap * (b.mass / totalMass)
                        val bMove = overlap * (a.mass / totalMass)

                        val ax = a.x - nx * aMove
                        val ay = a.y - ny * aMove
                        val bx = b.x + nx * bMove
                        val by = b.y + ny * bMove

                        val rvx = b.vx - a.vx
                        val rvy = b.vy - a.vy
                        val velAlongNormal = rvx * nx + rvy * ny
                        var avx = a.vx
                        var avy = a.vy
                        var bvx = b.vx
                        var bvy = b.vy

                        if (velAlongNormal < 0f) {
                            hadCollision = true
                            collisions.add(((ax + bx) * 0.5f) to ((ay + by) * 0.5f))
                            val restitution = 0.88f
                            val jImpulse = -(1f + restitution) * velAlongNormal / (1f / a.mass + 1f / b.mass)
                            val ix = jImpulse * nx
                            val iy = jImpulse * ny
                            avx -= ix / a.mass
                            avy -= iy / a.mass
                            bvx += ix / b.mass
                            bvy += iy / b.mass
                        }

                        arr[i] = a.copy(x = ax, y = ay, vx = avx, vy = avy)
                        arr[j] = b.copy(x = bx, y = by, vx = bvx, vy = bvy)
                    }
                }
            }
        }

        var moving = false
        for (i in arr.indices) {
            val p = arr[i]
            if (!p.pocketed) {
                val speed = hypot(p.vx, p.vy)
                if (speed < 0.22f) {
                    arr[i] = p.copy(vx = 0f, vy = 0f)
                } else {
                    moving = true
                }
            }
        }

        return StepResult(
            pieces = arr,
            newlyPocketed = pocketedThisStep,
            anyMoving = moving,
            hadCollision = hadCollision,
            collisionPoints = collisions
        )
    }

    fun chooseAiShot(
        pieces: List<CarromPiece>,
        side: CarromBaselineSide = CarromBaselineSide.TOP,
        difficulty: AiDifficulty = AiDifficulty.NORMAL,
        preferredCoinType: CoinType? = null
    ): Triple<Float, Float, Float> {
        val rawCandidates = pieces.filter { !it.pocketed && it.type != CoinType.STRIKER }
        if (rawCandidates.isEmpty()) return Triple(500f, 0f, 18f)

        val candidates = if (preferredCoinType != null) {
            val preferred = rawCandidates.filter { it.type == preferredCoinType || it.type == CoinType.QUEEN }
            preferred.ifEmpty { rawCandidates }
        } else rawCandidates

        var bestPos = 500f
        var bestVx = 0f
        var bestVy = 18f
        var bestScore = Float.NEGATIVE_INFINITY

        val posOptions = listOf(240f, 340f, 440f, 500f, 560f, 660f, 760f)
            .filter {
                val (sx, sy) = strikerCoordsFor(side, it)
                isStrikerSpotClear(pieces, sx, sy)
            }
            .ifEmpty { listOf(findNearestClearBaselinePos(pieces, side, 500f)) }

        for (sPos in posOptions) {
            val (sx, sy) = strikerCoordsFor(side, sPos)
            for (coin in candidates) {
                for ((px, py) in POCKETS) {
                    val toPocketX = px - coin.x
                    val toPocketY = py - coin.y
                    val pocketDist = hypot(toPocketX, toPocketY)
                    if (pocketDist < 1f) continue
                    val pnx = toPocketX / pocketDist
                    val pny = toPocketY / pocketDist

                    val ghostX = coin.x - pnx * (COIN_RADIUS + STRIKER_RADIUS)
                    val ghostY = coin.y - pny * (COIN_RADIUS + STRIKER_RADIUS)
                    val dx = ghostX - sx
                    val dy = ghostY - sy
                    val shotDist = hypot(dx, dy)
                    if (shotDist < 1f) continue
                    val snx = dx / shotDist
                    val sny = dy / shotDist

                    val alignment = snx * pnx + sny * pny
                    if (alignment > 0.30f) {
                        val valueBonus = if (coin.type == CoinType.QUEEN) 1.35f else 1.0f
                        val score = alignment * valueBonus * 100f - (pocketDist + shotDist) * 0.04f
                        if (score > bestScore) {
                            bestScore = score
                            val speed = (20f + shotDist * 0.015f).coerceIn(18f, 32f)
                            bestPos = sPos
                            bestVx = snx * speed
                            bestVy = sny * speed
                        }
                    }
                }
            }
        }

        if (bestScore == Float.NEGATIVE_INFINITY) {
            val sPos = posOptions.first()
            val (sx, sy) = strikerCoordsFor(side, sPos)
            val target = candidates.minByOrNull { hypot(it.x - sx, it.y - sy) } ?: candidates.first()
            val dx = target.x - sx
            val dy = target.y - sy
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            return Triple(sPos, (dx / dist) * 24f, (dy / dist) * 24f)
        }

        if (difficulty == AiDifficulty.EASY) {
            val jitterRad = Math.toRadians((Random.nextFloat() * 11f - 5.5f).toDouble())
            val cosJ = cos(jitterRad).toFloat()
            val sinJ = sin(jitterRad).toFloat()
            val vx = bestVx * cosJ - bestVy * sinJ
            val vy = bestVx * sinJ + bestVy * cosJ
            return Triple(bestPos, vx, vy)
        }

        return Triple(bestPos, bestVx, bestVy)
    }
}
