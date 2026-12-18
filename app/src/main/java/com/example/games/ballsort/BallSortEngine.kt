package com.example.games.ballsort

import androidx.compose.ui.graphics.Color
import kotlin.random.Random

enum class BallColor(
    val primary: Color,
    val highlight: Color,
    val label: String,
    val rgb: Triple<Float, Float, Float>
) {
    RUBY(Color(0xFFEF4444), Color(0xFFFCA5A5), "Ruby", Triple(0.94f, 0.27f, 0.27f)),
    SAPPHIRE(Color(0xFF3B82F6), Color(0xFF93C5FD), "Sapphire", Triple(0.23f, 0.51f, 0.96f)),
    EMERALD(Color(0xFF10B981), Color(0xFF6EE7B7), "Emerald", Triple(0.06f, 0.73f, 0.51f)),
    AMBER(Color(0xFFF59E0B), Color(0xFFFCD34D), "Amber", Triple(0.96f, 0.62f, 0.05f)),
    VIOLET(Color(0xFFA855F7), Color(0xFFD8B4FE), "Violet", Triple(0.66f, 0.33f, 0.97f)),
    CYAN(Color(0xFF06B6D4), Color(0xFF67E8F9), "Cyan", Triple(0.04f, 0.71f, 0.83f)),
    ROSE(Color(0xFFEC4899), Color(0xFFF9A8D4), "Rose", Triple(0.93f, 0.28f, 0.60f)),
    LIME(Color(0xFF84CC16), Color(0xFFBEF264), "Lime", Triple(0.52f, 0.80f, 0.09f))
}

enum class BallSortDifficulty(val label: String, val colorOffset: Int) {
    EASY("Easy", 0),
    NORMAL("Normal", 1),
    MASTER("Master", 2)
}

object BallSortGenerator {
    const val VIAL_CAPACITY = 4

    fun generateLevel(
        level: Int,
        difficulty: BallSortDifficulty = BallSortDifficulty.NORMAL,
        seed: Int? = null
    ): List<List<BallColor>> {
        val baseCount = when {
            level <= 1 -> 3
            level == 2 -> 4
            level <= 4 -> 5
            level <= 7 -> 6
            else -> 7
        }
        val colorCount = (baseCount + difficulty.colorOffset).coerceIn(3, BallColor.entries.size)
        val emptyVials = 2
        val colors = BallColor.entries.take(colorCount)
        val rng = if (seed != null) Random(seed + level * 131 + difficulty.ordinal * 17) else Random.Default

        var vials: List<List<BallColor>>
        var attempts = 0
        do {
            val pool = colors.flatMap { c -> List(VIAL_CAPACITY) { c } }.toMutableList()
            pool.shuffle(rng)
            val filled = (0 until colorCount).map { idx ->
                pool.subList(idx * VIAL_CAPACITY, (idx + 1) * VIAL_CAPACITY).toList()
            }
            vials = filled + List(emptyVials) { emptyList() }
            attempts++
        } while (isPuzzleSolved(vials) && attempts < 12)

        return vials
    }

    fun canMove(source: List<BallColor>, dest: List<BallColor>): Boolean {
        if (source.isEmpty()) return false
        if (dest.size >= VIAL_CAPACITY) return false
        if (dest.isEmpty()) return true
        return dest.last() == source.last()
    }

    fun countMovableTopBalls(source: List<BallColor>, dest: List<BallColor>): Int {
        if (!canMove(source, dest)) return 0
        val topColor = source.last()
        var moveCount = 0
        for (i in source.indices.reversed()) {
            if (source[i] == topColor && dest.size + moveCount < VIAL_CAPACITY) {
                moveCount++
            } else {
                break
            }
        }
        return moveCount
    }

    fun applyMove(
        vials: List<List<BallColor>>,
        fromIdx: Int,
        toIdx: Int
    ): List<List<BallColor>>? {
        if (fromIdx == toIdx || fromIdx !in vials.indices || toIdx !in vials.indices) return null
        val source = vials[fromIdx]
        val dest = vials[toIdx]
        val count = countMovableTopBalls(source, dest)
        if (count <= 0) return null
        val topColor = source.last()
        val newSource = source.dropLast(count)
        val newDest = dest + List(count) { topColor }
        return vials.mapIndexed { i, list ->
            when (i) {
                fromIdx -> newSource
                toIdx -> newDest
                else -> list
            }
        }
    }

    fun isVialComplete(vial: List<BallColor>): Boolean {
        return vial.size == VIAL_CAPACITY && vial.distinct().size == 1
    }

    fun isPuzzleSolved(vials: List<List<BallColor>>): Boolean {
        return vials.all { it.isEmpty() || isVialComplete(it) }
    }

    /**
     * Bounded canonical-BFS solver returning the next optimal `(fromVial, toVial)` move
     * or best heuristic consolidation move if the state space exceeds the node budget.
     */
    fun findHintMove(
        vials: List<List<BallColor>>,
        lastFrom: Int? = null,
        lastTo: Int? = null
    ): Pair<Int, Int>? {
        if (isPuzzleSolved(vials)) return null

        fun canonicalKey(state: List<List<BallColor>>): String {
            return state.map { v -> v.joinToString(",") { it.ordinal.toString() } }
                .sorted()
                .joinToString("|")
        }

        fun heuristicScore(state: List<List<BallColor>>): Int {
            var score = 0
            for (v in state) {
                if (v.isEmpty()) {
                    score += 8
                    continue
                }
                if (isVialComplete(v)) {
                    score += 80
                    continue
                }
                // Count uniform bottom run
                val base = v.first()
                var run = 0
                for (c in v) {
                    if (c == base) run++ else break
                }
                score += run * run * 4
                // Reward matching adjacent pairs
                for (i in 0 until v.size - 1) {
                    if (v[i] == v[i + 1]) score += 6 else score -= 3
                }
            }
            return score
        }

        data class Node(
            val state: List<List<BallColor>>,
            val firstMove: Pair<Int, Int>?,
            val depth: Int
        )

        val visited = HashSet<String>(2400)
        visited.add(canonicalKey(vials))
        val queue = ArrayDeque<Node>()
        queue.add(Node(vials, null, 0))

        var bestFallbackMove: Pair<Int, Int>? = null
        var bestFallbackScore = Int.MIN_VALUE
        var explored = 0
        val maxStates = 1800

        while (queue.isNotEmpty() && explored < maxStates) {
            val curr = queue.removeFirst()
            explored++

            val state = curr.state
            for (i in state.indices) {
                val src = state[i]
                if (src.isEmpty() || isVialComplete(src)) continue
                val srcMonochrome = src.distinct().size == 1

                for (j in state.indices) {
                    if (i == j) continue
                    val dst = state[j]
                    // Never split a monochromatic partial stack into an empty vial
                    if (srcMonochrome && dst.isEmpty()) continue
                    if (curr.depth == 0 && lastFrom == j && lastTo == i) continue

                    val nextState = applyMove(state, i, j) ?: continue
                    val firstMove = curr.firstMove ?: (i to j)
                    if (isPuzzleSolved(nextState)) {
                        return firstMove
                    }
                    val key = canonicalKey(nextState)
                    if (visited.add(key)) {
                        val h = heuristicScore(nextState) - curr.depth * 3
                        if (h > bestFallbackScore) {
                            bestFallbackScore = h
                            bestFallbackMove = firstMove
                        }
                        if (curr.depth < 14) {
                            queue.add(Node(nextState, firstMove, curr.depth + 1))
                        }
                    }
                }
            }
        }

        if (bestFallbackMove != null) return bestFallbackMove

        // Emergency fallback if only undo/monochrome moves exist
        for (i in vials.indices) {
            for (j in vials.indices) {
                if (i != j && canMove(vials[i], vials[j])) return i to j
            }
        }
        return null
    }
}
