package com.example.games.ludo

import androidx.compose.ui.graphics.Color
import com.example.data.AiDifficulty
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoYellow
import kotlin.random.Random

enum class LudoColor(
    val displayName: String,
    val primaryColor: Color,
    val lightTint: Color,
    val rgb: Triple<Float, Float, Float>,
    val startTrackIndex: Int,
    val homeColumnCoords: List<Pair<Int, Int>>,
    val finishTriangleCoord: Pair<Float, Float>,
    val yardTokenCoords: List<Pair<Float, Float>>
) {
    RED(
        displayName = "Ruby",
        primaryColor = LudoRed,
        lightTint = Color(0xFFFEE2E2),
        rgb = Triple(0.94f, 0.25f, 0.25f),
        startTrackIndex = 0,
        homeColumnCoords = listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7),
        finishTriangleCoord = 8.1f to 7.0f,
        yardTokenCoords = listOf(10.5f to 1.5f, 10.5f to 3.5f, 12.5f to 1.5f, 12.5f to 3.5f)
    ),
    GREEN(
        displayName = "Emerald",
        primaryColor = LudoGreen,
        lightTint = Color(0xFFD1FAE5),
        rgb = Triple(0.08f, 0.72f, 0.50f),
        startTrackIndex = 13,
        homeColumnCoords = listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5),
        finishTriangleCoord = 7.0f to 5.9f,
        yardTokenCoords = listOf(1.5f to 1.5f, 1.5f to 3.5f, 3.5f to 1.5f, 3.5f to 3.5f)
    ),
    YELLOW(
        displayName = "Gold",
        primaryColor = LudoYellow,
        lightTint = Color(0xFFFEF3C7),
        rgb = Triple(0.96f, 0.65f, 0.12f),
        startTrackIndex = 26,
        homeColumnCoords = listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7),
        finishTriangleCoord = 5.9f to 7.0f,
        yardTokenCoords = listOf(1.5f to 10.5f, 1.5f to 12.5f, 3.5f to 10.5f, 3.5f to 12.5f)
    ),
    BLUE(
        displayName = "Cobalt",
        primaryColor = LudoBlue,
        lightTint = Color(0xFFDBEAFE),
        rgb = Triple(0.22f, 0.51f, 0.96f),
        startTrackIndex = 39,
        homeColumnCoords = listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9),
        finishTriangleCoord = 7.0f to 8.1f,
        yardTokenCoords = listOf(10.5f to 10.5f, 10.5f to 12.5f, 12.5f to 10.5f, 12.5f to 12.5f)
    )
}

enum class LudoMode(val label: String, val activeColors: List<LudoColor>, val humanColors: Set<LudoColor>) {
    DUEL_AI("2P vs AI", listOf(LudoColor.RED, LudoColor.YELLOW), setOf(LudoColor.RED)),
    FOUR_AI("4P Royal AI", listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE), setOf(LudoColor.RED)),
    PASS_AND_PLAY("4P Pass & Play", listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE), setOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE))
}

enum class LudoControlType {
    HUMAN,
    AI,
    OFF
}

data class LudoSeatConfig(
    val color: LudoColor,
    val name: String,
    val control: LudoControlType,
    val avatar: com.example.data.AvatarIcon = com.example.data.AvatarIcon.CROWN,
    val team: Int = color.ordinal + 1
)

data class LudoMatchConfig(
    val title: String,
    val seats: List<LudoSeatConfig>,
    val difficulty: AiDifficulty = AiDifficulty.NORMAL,
    val teamMode: Boolean = false
) {
    val activeSeats: List<LudoSeatConfig>
        get() = seats.filter { it.control != LudoControlType.OFF }

    val activeColors: List<LudoColor>
        get() = activeSeats.map { it.color }

    val humanColors: Set<LudoColor>
        get() = activeSeats.filter { it.control == LudoControlType.HUMAN }.map { it.color }.toSet()

    fun seatFor(color: LudoColor): LudoSeatConfig? =
        seats.firstOrNull { it.color == color }

    fun teamFor(color: LudoColor): Int =
        seatFor(color)?.team ?: (color.ordinal + 1)

    fun isAlly(a: LudoColor, b: LudoColor): Boolean =
        teamMode && a != b && teamFor(a) == teamFor(b)

    fun allyColorsFor(color: LudoColor): Set<LudoColor> =
        if (!teamMode) emptySet()
        else activeSeats.filter { it.color != color && it.team == teamFor(color) }.map { it.color }.toSet()

    fun nameFor(color: LudoColor): String =
        seats.firstOrNull { it.color == color }?.name?.trim()?.ifEmpty { color.displayName }
            ?: color.displayName

    companion object {
        fun fromMode(mode: LudoMode, difficulty: AiDifficulty = AiDifficulty.NORMAL): LudoMatchConfig {
            val defaultAvatars = listOf(
                com.example.data.AvatarIcon.CROWN,
                com.example.data.AvatarIcon.BOLT,
                com.example.data.AvatarIcon.DIAMOND,
                com.example.data.AvatarIcon.STAR
            )
            val seats = LudoColor.entries.mapIndexed { idx, color ->
                val active = color in mode.activeColors
                val control = when {
                    !active -> LudoControlType.OFF
                    color in mode.humanColors -> LudoControlType.HUMAN
                    else -> LudoControlType.AI
                }
                val defaultName = when (control) {
                    LudoControlType.AI -> "${color.displayName} AI"
                    else -> color.displayName
                }
                LudoSeatConfig(
                    color = color,
                    name = defaultName,
                    control = control,
                    avatar = defaultAvatars[idx % defaultAvatars.size],
                    team = if (idx % 2 == 0) 1 else 2
                )
            }
            return LudoMatchConfig(title = mode.label, seats = seats, difficulty = difficulty)
        }

        fun manualPlayers(
            count: Int,
            customNames: Map<LudoColor, String> = emptyMap(),
            customControls: Map<LudoColor, LudoControlType> = emptyMap(),
            difficulty: AiDifficulty = AiDifficulty.NORMAL,
            teamMode: Boolean = false
        ): LudoMatchConfig {
            val activeOrder = when (count.coerceIn(2, 4)) {
                2 -> setOf(LudoColor.RED, LudoColor.YELLOW)
                3 -> setOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
                else -> LudoColor.entries.toSet()
            }
            var humanIdx = 1
            val seats = LudoColor.entries.mapIndexed { idx, color ->
                val active = color in activeOrder
                val control = customControls[color] ?: if (active) LudoControlType.HUMAN else LudoControlType.OFF
                val label = customNames[color]?.trim()?.ifEmpty { null }
                    ?: when (control) {
                        LudoControlType.AI -> "${color.displayName} AI"
                        LudoControlType.HUMAN -> "Player ${humanIdx++}"
                        LudoControlType.OFF -> color.displayName
                    }
                LudoSeatConfig(
                    color = color,
                    name = label,
                    control = control,
                    avatar = com.example.data.AvatarIcon.entries[idx % com.example.data.AvatarIcon.entries.size],
                    team = if (idx % 2 == 0) 1 else 2
                )
            }
            return LudoMatchConfig(
                title = "${count.coerceIn(2, 4)}P Custom",
                seats = seats,
                difficulty = difficulty,
                teamMode = teamMode
            )
        }
    }
}

data class LudoToken(
    val color: LudoColor,
    val index: Int,
    // -1 = in yard, 0..50 = main track steps from start, 51..55 = home stretch, 56 = finished
    val progress: Int = -1
) {
    val isInYard: Boolean get() = progress == -1
    val isFinished: Boolean get() = progress == 56
}

object LudoBoardGeometry {
    // 52 clockwise main track cells (row, col) on 15x15 grid
    val MAIN_TRACK: List<Pair<Int, Int>> = listOf(
        13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6,
        8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0,
        7 to 0,
        6 to 0, 6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5,
        5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6,
        0 to 7,
        0 to 8, 1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8,
        6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14,
        7 to 14,
        8 to 14, 8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9,
        9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8,
        14 to 7, 14 to 6
    )

    val SAFE_TRACK_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    fun trackIndexFor(color: LudoColor, progress: Int): Int? {
        if (progress !in 0..50) return null
        return (color.startTrackIndex + progress) % 52
    }

    fun boardCoordFor(token: LudoToken): Pair<Float, Float> {
        return when {
            token.progress < 0 -> token.color.yardTokenCoords[token.index]
            token.progress <= 50 -> {
                val cell = MAIN_TRACK[(token.color.startTrackIndex + token.progress) % 52]
                cell.first.toFloat() to cell.second.toFloat()
            }
            token.progress <= 55 -> {
                val cell = token.color.homeColumnCoords[token.progress - 51]
                cell.first.toFloat() to cell.second.toFloat()
            }
            else -> token.color.finishTriangleCoord
        }
    }

    fun isMoveLegal(token: LudoToken, dice: Int): Boolean {
        if (token.isFinished) return false
        return if (token.isInYard) {
            dice == 6
        } else {
            token.progress + dice <= 56
        }
    }

    fun pickBestAiToken(
        aiColor: LudoColor,
        dice: Int,
        allTokens: List<LudoToken>,
        difficulty: AiDifficulty = AiDifficulty.NORMAL,
        allyColors: Set<LudoColor> = emptySet()
    ): LudoToken? {
        val legal = allTokens.filter { it.color == aiColor && isMoveLegal(it, dice) }
        if (legal.isEmpty()) return null

        if (difficulty == AiDifficulty.EASY && Random.nextFloat() < 0.52f) {
            return legal.random()
        }

        val nonHostile = allyColors + aiColor

        return legal.maxByOrNull { token ->
            var score = 0
            val nextProgress = if (token.isInYard) 0 else token.progress + dice
            if (nextProgress == 56) score += 240
            if (token.isInYard && dice == 6) score += 145
            if (nextProgress in 51..55) score += 95

            val targetTrack = trackIndexFor(aiColor, nextProgress)
            if (targetTrack != null) {
                val hasEnemy = allTokens.any {
                    it.color !in nonHostile &&
                        !it.isInYard &&
                        !it.isFinished &&
                        trackIndexFor(it.color, it.progress) == targetTrack
                }
                if (hasEnemy && targetTrack !in SAFE_TRACK_INDICES) {
                    score += 195
                }
                if (targetTrack in SAFE_TRACK_INDICES) {
                    score += if (difficulty == AiDifficulty.MASTER) 80 else 45
                }
                if (difficulty == AiDifficulty.MASTER && targetTrack !in SAFE_TRACK_INDICES) {
                    val targetDanger = allTokens.any { enemy ->
                        val et = trackIndexFor(enemy.color, enemy.progress)
                        enemy.color !in nonHostile && et != null && ((targetTrack - et + 52) % 52) in 1..6
                    }
                    if (targetDanger) score -= 55
                    val allySameCell = allTokens.any {
                        it.color in nonHostile && !(it.color == aiColor && it.index == token.index) &&
                            trackIndexFor(it.color, it.progress) == targetTrack
                    }
                    if (allySameCell) score += 45
                }
            }

            val currentTrack = trackIndexFor(aiColor, token.progress)
            if (currentTrack != null && currentTrack !in SAFE_TRACK_INDICES) {
                val threatened = allTokens.any { enemy ->
                    val enemyTrack = trackIndexFor(enemy.color, enemy.progress)
                    enemy.color !in nonHostile && enemyTrack != null &&
                        ((currentTrack - enemyTrack + 52) % 52) in 1..6
                }
                if (threatened) score += 72
            }

            score + nextProgress
        }
    }
}
