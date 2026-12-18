package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import kotlin.math.abs

class LocalArcadeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profile = MutableStateFlow(loadProfile())
    val profile: Flow<PlayerProfile?> = _profile.asStateFlow()

    private val _stats = MutableStateFlow(loadStats())
    val stats: Flow<Map<GameKey, GameStat>> = _stats.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: Flow<List<MatchRecord>> = _history.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ArcadeSettings> = _settings.asStateFlow()

    private val _recoverySnapshots = MutableStateFlow(loadRecoverySnapshots())
    val recoverySnapshots: StateFlow<Map<GameKey, MatchRecoverySnapshot>> = _recoverySnapshots.asStateFlow()

    private val _tournaments = MutableStateFlow(loadTournament())
    val tournamentState: StateFlow<TournamentState?> = _tournaments.asStateFlow()

    private val _dailyCompletedToday = MutableStateFlow(isDailyDoneForToday())
    val dailyCompletedToday: StateFlow<Boolean> = _dailyCompletedToday.asStateFlow()

    private fun todayKey(): String {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(y, m, d)
    }

    fun getTodayDailyChallenge(): DailyChallenge {
        val key = todayKey()
        val seed = abs(key.hashCode())
        val challenges = listOf(
            DailyChallenge(
                dateKey = key,
                gameKey = GameKey.BUBBLE,
                title = "Prismatic Surge",
                description = "Score 800+ points in Daily Seeded Bubble Shooter",
                targetScore = 800L,
                seed = seed
            ),
            DailyChallenge(
                dateKey = key,
                gameKey = GameKey.BALL_SORT,
                title = "Crystal Alchemist",
                description = "Clear the Daily Seeded Ball Sort puzzle",
                targetScore = 400L,
                seed = seed
            ),
            DailyChallenge(
                dateKey = key,
                gameKey = GameKey.CASUAL_2048,
                title = "Royal Keycap Blitz",
                description = "Reach 1,024+ points in Casual 2048",
                targetScore = 1024L,
                seed = seed
            ),
            DailyChallenge(
                dateKey = key,
                gameKey = GameKey.CARROM,
                title = "Master Striker Cup",
                description = "Win a Carrom Board match vs AI",
                targetScore = 100L,
                seed = seed
            ),
            DailyChallenge(
                dateKey = key,
                gameKey = GameKey.LUDO,
                title = "Royal Crown Sprint",
                description = "Win a 2P or 4P Ludo Royal match",
                targetScore = 300L,
                seed = seed
            )
        )
        return challenges[seed % challenges.size]
    }

    private fun isDailyDoneForToday(): Boolean {
        return _profile.value.lastDailyDate == todayKey()
    }

    private fun loadProfile(): PlayerProfile {
        val raw = prefs.getString(KEY_PROFILE, null) ?: return PlayerProfile(
            userId = "offline_local",
            displayName = "Offline Player",
            avatarColor = "amber"
        )
        return runCatching {
            val obj = JSONObject(raw)
            val achArr = obj.optJSONArray("achievements")
            val achList = mutableListOf<String>()
            if (achArr != null) {
                for (i in 0 until achArr.length()) {
                    achArr.optString(i)?.takeIf { it.isNotBlank() }?.let { achList.add(it) }
                }
            }
            PlayerProfile(
                userId = "offline_local",
                displayName = obj.optString("displayName", "Offline Player"),
                avatarColor = obj.optString("avatarColor", "amber"),
                avatarIcon = obj.optString("avatarIcon", AvatarIcon.CROWN.id),
                boardTheme = obj.optString("boardTheme", BoardTheme.MAHOGANY.id),
                totalMatchesPlayed = obj.optLong("totalMatchesPlayed", 0L),
                totalWins = obj.optLong("totalWins", 0L),
                arcadeXp = obj.optLong("arcadeXp", 0L),
                soundEnabled = obj.optBoolean("soundEnabled", true),
                hapticsEnabled = obj.optBoolean("hapticsEnabled", true),
                achievements = achList.distinct(),
                dailyStreak = obj.optLong("dailyStreak", 0L),
                lastDailyDate = obj.optString("lastDailyDate", "")
            )
        }.getOrDefault(PlayerProfile(userId = "offline_local", displayName = "Offline Player"))
    }

    private fun saveProfile(profile: PlayerProfile) {
        val obj = JSONObject().apply {
            put("displayName", profile.displayName)
            put("avatarColor", profile.avatarColor)
            put("avatarIcon", profile.avatarIcon)
            put("boardTheme", profile.boardTheme)
            put("totalMatchesPlayed", profile.totalMatchesPlayed)
            put("totalWins", profile.totalWins)
            put("arcadeXp", profile.arcadeXp)
            put("soundEnabled", profile.soundEnabled)
            put("hapticsEnabled", profile.hapticsEnabled)
            put("achievements", JSONArray(profile.achievements))
            put("dailyStreak", profile.dailyStreak)
            put("lastDailyDate", profile.lastDailyDate)
        }
        prefs.edit().putString(KEY_PROFILE, obj.toString()).apply()
        _profile.value = profile
        _dailyCompletedToday.value = profile.lastDailyDate == todayKey()
    }

    private fun loadSettings(): ArcadeSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return ArcadeSettings()
        return runCatching {
            val obj = JSONObject(raw)
            ArcadeSettings(
                darkTheme = obj.optBoolean("darkTheme", true),
                boardTheme = BoardTheme.fromId(obj.optString("boardTheme", BoardTheme.MAHOGANY.id)),
                graphicsQuality = GraphicsQuality.fromId(obj.optString("graphicsQuality", GraphicsQuality.HIGH.id)),
                targetFps = TargetFps.fromValue(obj.optInt("targetFps", 60)),
                batterySaver = obj.optBoolean("batterySaver", false),
                avatarIcon = AvatarIcon.fromId(obj.optString("avatarIcon", AvatarIcon.CROWN.id))
            )
        }.getOrDefault(ArcadeSettings())
    }

    fun updateSettings(settings: ArcadeSettings) {
        val obj = JSONObject().apply {
            put("darkTheme", settings.darkTheme)
            put("boardTheme", settings.boardTheme.id)
            put("graphicsQuality", settings.graphicsQuality.id)
            put("targetFps", settings.targetFps.fps)
            put("batterySaver", settings.batterySaver)
            put("avatarIcon", settings.avatarIcon.id)
        }
        prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
        _settings.value = settings

        val curr = _profile.value
        if (curr.boardTheme != settings.boardTheme.id || curr.avatarIcon != settings.avatarIcon.id) {
            saveProfile(curr.copy(boardTheme = settings.boardTheme.id, avatarIcon = settings.avatarIcon.id))
        }
    }

    private fun loadStats(): Map<GameKey, GameStat> {
        val raw = prefs.getString(KEY_STATS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<GameKey, GameStat>()
            GameKey.entries.forEach { key ->
                val item = obj.optJSONObject(key.id) ?: return@forEach
                map[key] = GameStat(
                    userId = "offline_local",
                    gameKey = key.id,
                    highScore = item.optLong("highScore", 0L),
                    bestLevel = item.optLong("bestLevel", 1L),
                    matchesPlayed = item.optLong("matchesPlayed", 0L),
                    wins = item.optLong("wins", 0L),
                    currentStreak = item.optLong("currentStreak", 0L),
                    bestStreak = item.optLong("bestStreak", 0L)
                )
            }
            map.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun saveStats(map: Map<GameKey, GameStat>) {
        val root = JSONObject()
        map.forEach { (key, stat) ->
            root.put(key.id, JSONObject().apply {
                put("highScore", stat.highScore)
                put("bestLevel", stat.bestLevel)
                put("matchesPlayed", stat.matchesPlayed)
                put("wins", stat.wins)
                put("currentStreak", stat.currentStreak)
                put("bestStreak", stat.bestStreak)
            })
        }
        prefs.edit().putString(KEY_STATS, root.toString()).apply()
        _stats.value = map
    }

    private fun loadHistory(): List<MatchRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<MatchRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    MatchRecord(
                        id = obj.optString("id", "local_$i"),
                        userId = "offline_local",
                        gameKey = obj.optString("gameKey", GameKey.LUDO.id),
                        modeLabel = obj.optString("modeLabel", ""),
                        score = obj.optLong("score", 0L),
                        outcome = obj.optString("outcome", MatchOutcome.COMPLETED.id),
                        durationSeconds = obj.optLong("durationSeconds", 0L)
                    )
                )
            }
            list.toList()
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(list: List<MatchRecord>) {
        val arr = JSONArray()
        list.take(30).forEach { rec ->
            arr.put(JSONObject().apply {
                put("id", rec.id)
                put("gameKey", rec.gameKey)
                put("modeLabel", rec.modeLabel)
                put("score", rec.score)
                put("outcome", rec.outcome)
                put("durationSeconds", rec.durationSeconds)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
        _history.value = list.take(30)
    }

    fun updatePreferences(
        displayName: String,
        avatarColor: String,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
        avatarIcon: AvatarIcon = _settings.value.avatarIcon,
        boardTheme: BoardTheme = _settings.value.boardTheme
    ) {
        val curr = _profile.value
        saveProfile(
            curr.copy(
                displayName = displayName.trim().ifEmpty { "Offline Player" }.take(60),
                avatarColor = avatarColor,
                avatarIcon = avatarIcon.id,
                boardTheme = boardTheme.id,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled
            )
        )
        updateSettings(_settings.value.copy(avatarIcon = avatarIcon, boardTheme = boardTheme))
    }

    fun recordMatchResult(
        gameKey: GameKey,
        modeLabel: String,
        score: Long,
        outcome: MatchOutcome,
        levelReached: Long,
        durationSeconds: Long
    ): List<AchievementId> {
        val safeScore = score.coerceAtLeast(0L)
        val safeLevel = levelReached.coerceAtLeast(1L)
        val isWin = outcome == MatchOutcome.WIN
        val wonOrCleared = isWin || outcome == MatchOutcome.COMPLETED
        val xpGain = when (outcome) {
            MatchOutcome.WIN -> 100L + (safeScore / 20L).coerceAtMost(150L)
            MatchOutcome.COMPLETED -> 60L + (safeScore / 25L).coerceAtMost(120L)
            MatchOutcome.LOSS -> 30L
        }

        val currStats = _stats.value.toMutableMap()
        val prev = currStats[gameKey] ?: GameStat(userId = "offline_local", gameKey = gameKey.id)
        val newStreak = if (wonOrCleared) prev.currentStreak + 1L else 0L
        val updatedStat = prev.copy(
            highScore = maxOf(prev.highScore, safeScore),
            bestLevel = maxOf(prev.bestLevel, safeLevel),
            matchesPlayed = prev.matchesPlayed + 1L,
            wins = prev.wins + if (wonOrCleared) 1L else 0L,
            currentStreak = newStreak,
            bestStreak = maxOf(prev.bestStreak, newStreak)
        )
        currStats[gameKey] = updatedStat
        saveStats(currStats)

        val currProfile = _profile.value
        val existingAch = currProfile.achievements.toMutableSet()
        val newlyUnlocked = mutableListOf<AchievementId>()
        fun unlock(id: AchievementId) {
            if (existingAch.add(id.id)) newlyUnlocked.add(id)
        }

        if (isWin || wonOrCleared) unlock(AchievementId.FIRST_VICTORY)
        if (gameKey == GameKey.LUDO && isWin) unlock(AchievementId.LUDO_MONARCH)
        if (gameKey == GameKey.CARROM && safeScore >= 100L) unlock(AchievementId.CARROM_SHARPSHOOTER)
        if (gameKey == GameKey.BUBBLE && safeScore >= 1200L) unlock(AchievementId.BUBBLE_POP_HERO)
        if (gameKey == GameKey.BALL_SORT && safeLevel >= 3L) unlock(AchievementId.VIAL_GENIUS)
        if (gameKey == GameKey.CASUAL_2048 && safeScore >= 1500L) unlock(AchievementId.TILE_2048)
        if (newStreak >= 3L) unlock(AchievementId.STREAK_THREE)

        val daily = getTodayDailyChallenge()
        var dailyBonus = 0L
        var newDailyDate = currProfile.lastDailyDate
        var newDailyStreak = currProfile.dailyStreak
        if (currProfile.lastDailyDate != daily.dateKey &&
            gameKey == daily.gameKey &&
            wonOrCleared &&
            safeScore >= daily.targetScore
        ) {
            newDailyDate = daily.dateKey
            newDailyStreak += 1L
            dailyBonus = daily.xpBonus
            unlock(AchievementId.DAILY_CHAMPION)
        }

        val achBonus = newlyUnlocked.sumOf { it.xpReward }

        saveProfile(
            currProfile.copy(
                totalMatchesPlayed = currProfile.totalMatchesPlayed + 1L,
                totalWins = currProfile.totalWins + if (isWin) 1L else 0L,
                arcadeXp = currProfile.arcadeXp + xpGain + dailyBonus + achBonus,
                achievements = existingAch.toList(),
                dailyStreak = newDailyStreak,
                lastDailyDate = newDailyDate
            )
        )

        val entry = MatchRecord(
            id = UUID.randomUUID().toString(),
            userId = "offline_local",
            gameKey = gameKey.id,
            modeLabel = modeLabel.trim().ifEmpty { gameKey.subtitle }.take(50),
            score = safeScore,
            outcome = outcome.id,
            durationSeconds = durationSeconds.coerceAtLeast(0L)
        )
        saveHistory(listOf(entry) + _history.value)
        clearRecoverySnapshot(gameKey)
        return newlyUnlocked
    }

    // Match Recovery Snapshots
    private fun loadRecoverySnapshots(): Map<GameKey, MatchRecoverySnapshot> {
        val raw = prefs.getString(KEY_RECOVERY, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<GameKey, MatchRecoverySnapshot>()
            GameKey.entries.forEach { key ->
                val item = obj.optJSONObject(key.id) ?: return@forEach
                val payload = item.optString("payload", "")
                if (payload.isNotBlank()) {
                    map[key] = MatchRecoverySnapshot(
                        gameKey = key,
                        modeLabel = item.optString("modeLabel", key.subtitle),
                        summary = item.optString("summary", "Saved match"),
                        payloadJson = payload,
                        savedAtMs = item.optLong("savedAtMs", 0L)
                    )
                }
            }
            map.toMap()
        }.getOrDefault(emptyMap())
    }

    fun saveRecoverySnapshot(snapshot: MatchRecoverySnapshot) {
        val updated = _recoverySnapshots.value.toMutableMap()
        updated[snapshot.gameKey] = snapshot
        persistRecoveryMap(updated)
    }

    fun clearRecoverySnapshot(gameKey: GameKey) {
        if (!_recoverySnapshots.value.containsKey(gameKey)) return
        val updated = _recoverySnapshots.value.toMutableMap()
        updated.remove(gameKey)
        persistRecoveryMap(updated)
    }

    private fun persistRecoveryMap(map: Map<GameKey, MatchRecoverySnapshot>) {
        val root = JSONObject()
        map.forEach { (key, snap) ->
            root.put(key.id, JSONObject().apply {
                put("modeLabel", snap.modeLabel)
                put("summary", snap.summary)
                put("payload", snap.payloadJson)
                put("savedAtMs", snap.savedAtMs)
            })
        }
        prefs.edit().putString(KEY_RECOVERY, root.toString()).apply()
        _recoverySnapshots.value = map.toMap()
    }

    // Local Championship Tournament
    fun createTournament(gameKey: GameKey, difficulty: AiDifficulty, playerName: String): TournamentState {
        val cleanName = playerName.trim().ifEmpty { "Royal Player" }
        val bots = listOf("Grandmaster Aria", "Sir Cedric", "Lady Nova").shuffled()
        val matches = listOf(
            TournamentMatch(round = 1, matchIndex = 0, p1Name = cleanName, p2Name = bots[0]),
            TournamentMatch(round = 1, matchIndex = 1, p1Name = bots[1], p2Name = bots[2]),
            TournamentMatch(round = 2, matchIndex = 0, p1Name = "TBD", p2Name = "TBD")
        )
        val state = TournamentState(
            id = UUID.randomUUID().toString(),
            gameKey = gameKey,
            title = "${gameKey.title} Royal Cup",
            difficulty = difficulty,
            playerName = cleanName,
            matches = matches
        )
        saveTournament(state)
        return state
    }

    fun recordTournamentPlayerMatchResult(playerWon: Boolean, playerScore: Int) {
        val curr = _tournaments.value ?: return
        val semi0 = curr.matches.getOrNull(0) ?: return
        val semi1 = curr.matches.getOrNull(1) ?: return
        val finalMatch = curr.matches.getOrNull(2) ?: return

        val updated = if (semi0.winnerName == null) {
            val s0Winner = if (playerWon) semi0.p1Name else semi0.p2Name
            val s1Winner = if (kotlin.random.Random.nextBoolean()) semi1.p1Name else semi1.p2Name
            val newSemi0 = semi0.copy(
                p1Score = playerScore,
                p2Score = if (playerWon) (playerScore * 0.7f).toInt() else playerScore + 40,
                winnerName = s0Winner
            )
            val newSemi1 = semi1.copy(
                p1Score = if (s1Winner == semi1.p1Name) 180 else 120,
                p2Score = if (s1Winner == semi1.p2Name) 180 else 120,
                winnerName = s1Winner
            )
            val newFinal = finalMatch.copy(p1Name = s0Winner, p2Name = s1Winner)
            curr.copy(matches = listOf(newSemi0, newSemi1, newFinal))
        } else if (finalMatch.winnerName == null && (finalMatch.p1Name == curr.playerName || finalMatch.p2Name == curr.playerName)) {
            val champ = if (playerWon) curr.playerName else if (finalMatch.p1Name == curr.playerName) finalMatch.p2Name else finalMatch.p1Name
            val newFinal = finalMatch.copy(
                p1Score = if (finalMatch.p1Name == curr.playerName) playerScore else 190,
                p2Score = if (finalMatch.p2Name == curr.playerName) playerScore else 190,
                winnerName = champ
            )
            curr.copy(matches = listOf(semi0, semi1, newFinal), championName = champ)
        } else {
            curr
        }
        saveTournament(updated)
    }

    fun clearTournament() {
        prefs.edit().remove(KEY_TOURNAMENT).apply()
        _tournaments.value = null
    }

    private fun loadTournament(): TournamentState? {
        val raw = prefs.getString(KEY_TOURNAMENT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.getJSONArray("matches")
            val matches = (0 until arr.length()).map { i ->
                val m = arr.getJSONObject(i)
                TournamentMatch(
                    round = m.getInt("round"),
                    matchIndex = m.getInt("matchIndex"),
                    p1Name = m.getString("p1Name"),
                    p2Name = m.getString("p2Name"),
                    p1Score = m.optInt("p1Score", 0),
                    p2Score = m.optInt("p2Score", 0),
                    winnerName = m.optString("winnerName", "").ifBlank { null }
                )
            }
            TournamentState(
                id = obj.getString("id"),
                gameKey = GameKey.fromId(obj.getString("gameKey")),
                title = obj.getString("title"),
                difficulty = AiDifficulty.fromId(obj.optString("difficulty", "normal")),
                playerName = obj.getString("playerName"),
                matches = matches,
                championName = obj.optString("championName", "").ifBlank { null }
            )
        }.getOrNull()
    }

    private fun saveTournament(state: TournamentState) {
        val arr = JSONArray()
        state.matches.forEach { m ->
            arr.put(JSONObject().apply {
                put("round", m.round)
                put("matchIndex", m.matchIndex)
                put("p1Name", m.p1Name)
                put("p2Name", m.p2Name)
                put("p1Score", m.p1Score)
                put("p2Score", m.p2Score)
                put("winnerName", m.winnerName ?: "")
            })
        }
        val obj = JSONObject().apply {
            put("id", state.id)
            put("gameKey", state.gameKey.id)
            put("title", state.title)
            put("difficulty", state.difficulty.id)
            put("playerName", state.playerName)
            put("matches", arr)
            put("championName", state.championName ?: "")
        }
        prefs.edit().putString(KEY_TOURNAMENT, obj.toString()).apply()
        _tournaments.value = state
    }

    companion object {
        private const val PREFS_NAME = "royal_arcade_offline_store"
        private const val KEY_PROFILE = "profile_json"
        private const val KEY_STATS = "stats_json"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_RECOVERY = "recovery_json"
        private const val KEY_TOURNAMENT = "tournament_json"
    }
}
