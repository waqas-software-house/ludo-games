package com.example.games.online

import com.example.games.carrom.CarromPhysics
import com.example.games.carrom.CarromPiece
import com.example.games.carrom.CoinType
import com.example.games.ludo.LudoColor
import com.example.games.ludo.LudoToken
import org.json.JSONArray
import org.json.JSONObject

data class OnlineLudoSnapshot(
    val tokens: List<LudoToken>,
    val diceValue: Int,
    val hasRolled: Boolean,
    val consecutiveSixes: Int
)

data class OnlineCarromSnapshot(
    val pieces: List<CarromPiece>,
    val p1Score: Int,
    val p2Score: Int,
    val queenOwner: Int?,
    val queenPendingPlayer: Int?
)

object OnlineMatchSerializer {

    fun initialLudoPayload(): String {
        val tokens = listOf(LudoColor.RED, LudoColor.YELLOW).flatMap { color ->
            (0..3).map { idx -> LudoToken(color = color, index = idx, progress = -1) }
        }
        return encodeLudo(
            OnlineLudoSnapshot(
                tokens = tokens,
                diceValue = 6,
                hasRolled = false,
                consecutiveSixes = 0
            )
        )
    }

    fun encodeLudo(snapshot: OnlineLudoSnapshot): String {
        val arr = JSONArray()
        snapshot.tokens.forEach { t ->
            arr.put(JSONObject().apply {
                put("c", t.color.name)
                put("i", t.index)
                put("p", t.progress)
            })
        }
        return JSONObject().apply {
            put("tokens", arr)
            put("dice", snapshot.diceValue)
            put("rolled", snapshot.hasRolled)
            put("sixes", snapshot.consecutiveSixes)
        }.toString()
    }

    fun decodeLudo(raw: String): OnlineLudoSnapshot {
        val defaultTokens = listOf(LudoColor.RED, LudoColor.YELLOW).flatMap { color ->
            (0..3).map { idx -> LudoToken(color = color, index = idx, progress = -1) }
        }
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.getJSONArray("tokens")
            val parsed = mutableListOf<LudoToken>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val color = runCatching { LudoColor.valueOf(item.getString("c")) }.getOrDefault(LudoColor.RED)
                parsed.add(
                    LudoToken(
                        color = color,
                        index = item.getInt("i"),
                        progress = item.getInt("p")
                    )
                )
            }
            OnlineLudoSnapshot(
                tokens = if (parsed.size == 8) parsed else defaultTokens,
                diceValue = obj.optInt("dice", 6).coerceIn(1, 6),
                hasRolled = obj.optBoolean("rolled", false),
                consecutiveSixes = obj.optInt("sixes", 0)
            )
        }.getOrDefault(
            OnlineLudoSnapshot(defaultTokens, 6, hasRolled = false, consecutiveSixes = 0)
        )
    }

    fun initialCarromPayload(): String {
        return encodeCarrom(
            OnlineCarromSnapshot(
                pieces = CarromPhysics.createInitialPieces(),
                p1Score = 0,
                p2Score = 0,
                queenOwner = null,
                queenPendingPlayer = null
            )
        )
    }

    fun encodeCarrom(snapshot: OnlineCarromSnapshot): String {
        val arr = JSONArray()
        snapshot.pieces.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("t", p.type.name)
                put("x", (p.x * 10f).toInt() / 10f)
                put("y", (p.y * 10f).toInt() / 10f)
                put("k", p.pocketed)
            })
        }
        return JSONObject().apply {
            put("pieces", arr)
            put("p1", snapshot.p1Score)
            put("p2", snapshot.p2Score)
            put("qo", snapshot.queenOwner ?: 0)
            put("qp", snapshot.queenPendingPlayer ?: 0)
        }.toString()
    }

    fun decodeCarrom(raw: String): OnlineCarromSnapshot {
        val fallback = OnlineCarromSnapshot(
            pieces = CarromPhysics.createInitialPieces(),
            p1Score = 0,
            p2Score = 0,
            queenOwner = null,
            queenPendingPlayer = null
        )
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.getJSONArray("pieces")
            val parsed = mutableListOf<CarromPiece>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val type = runCatching { CoinType.valueOf(item.getString("t")) }.getOrDefault(CoinType.WHITE)
                parsed.add(
                    CarromPiece(
                        id = item.getInt("id"),
                        type = type,
                        x = item.getDouble("x").toFloat(),
                        y = item.getDouble("y").toFloat(),
                        pocketed = item.optBoolean("k", false)
                    )
                )
            }
            val qo = obj.optInt("qo", 0)
            val qp = obj.optInt("qp", 0)
            OnlineCarromSnapshot(
                pieces = if (parsed.isNotEmpty()) parsed else fallback.pieces,
                p1Score = obj.optInt("p1", 0),
                p2Score = obj.optInt("p2", 0),
                queenOwner = if (qo in 1..2) qo else null,
                queenPendingPlayer = if (qp in 1..2) qp else null
            )
        }.getOrDefault(fallback)
    }
}
