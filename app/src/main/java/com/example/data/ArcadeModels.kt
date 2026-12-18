package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlayEnvironmentMode {
    OFFLINE,
    ONLINE
}

enum class GameKey(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: GameCategory
) {
    LUDO(
        id = "ludo",
        title = "Ludo Royal",
        subtitle = "3D Strategy & Dice",
        category = GameCategory.BOARD
    ),
    CARROM(
        id = "carrom",
        title = "Carrom Board",
        subtitle = "3D Striker & Queen",
        category = GameCategory.BOARD
    ),
    BUBBLE(
        id = "bubble",
        title = "Bubble Shooter",
        subtitle = "3D Ricochet & Power-Ups",
        category = GameCategory.CASUAL
    ),
    BALL_SORT(
        id = "ball_sort",
        title = "Ball Sort",
        subtitle = "3D Glass Vials & Solver",
        category = GameCategory.CASUAL
    ),
    CASUAL_2048(
        id = "casual_2048",
        title = "Casual 2048",
        subtitle = "3D Keycap Merge",
        category = GameCategory.CASUAL
    );

    companion object {
        fun fromId(raw: String): GameKey =
            entries.firstOrNull { it.id == raw } ?: LUDO
    }
}

enum class GameCategory(val label: String) {
    BOARD("Board Classics"),
    CASUAL("Casual Puzzles")
}

enum class MatchOutcome(val id: String) {
    WIN("win"),
    LOSS("loss"),
    COMPLETED("completed");

    companion object {
        fun fromId(raw: String): MatchOutcome =
            entries.firstOrNull { it.id == raw } ?: COMPLETED
    }
}

enum class BoardTheme(
    val id: String,
    val displayName: String,
    val frameColorRgb: Triple<Float, Float, Float>,
    val surfaceColorRgb: Triple<Float, Float, Float>,
    val accentColorRgb: Triple<Float, Float, Float>
) {
    MAHOGANY(
        id = "mahogany",
        displayName = "Royal Mahogany",
        frameColorRgb = Triple(0.32f, 0.14f, 0.07f),
        surfaceColorRgb = Triple(0.95f, 0.87f, 0.74f),
        accentColorRgb = Triple(0.96f, 0.72f, 0.25f)
    ),
    OBSIDIAN(
        id = "obsidian",
        displayName = "Obsidian Onyx",
        frameColorRgb = Triple(0.11f, 0.13f, 0.19f),
        surfaceColorRgb = Triple(0.18f, 0.21f, 0.29f),
        accentColorRgb = Triple(0.22f, 0.74f, 0.97f)
    ),
    MARBLE(
        id = "marble",
        displayName = "Ivory Marble",
        frameColorRgb = Triple(0.66f, 0.56f, 0.42f),
        surfaceColorRgb = Triple(0.97f, 0.96f, 0.93f),
        accentColorRgb = Triple(0.85f, 0.58f, 0.16f)
    ),
    EMERALD(
        id = "emerald",
        displayName = "Emerald Velvet",
        frameColorRgb = Triple(0.20f, 0.12f, 0.08f),
        surfaceColorRgb = Triple(0.08f, 0.34f, 0.25f),
        accentColorRgb = Triple(0.16f, 0.82f, 0.55f)
    );

    companion object {
        fun fromId(raw: String): BoardTheme =
            entries.firstOrNull { it.id == raw } ?: MAHOGANY
    }
}

enum class GraphicsQuality(val id: String, val label: String, val sphereSegments: Int, val enableShadows: Boolean, val enableReflections: Boolean) {
    LOW("low", "Battery / Low", 14, false, false),
    MEDIUM("medium", "Balanced", 22, true, false),
    HIGH("high", "Ultra PBR", 32, true, true);

    companion object {
        fun fromId(raw: String): GraphicsQuality =
            entries.firstOrNull { it.id == raw } ?: HIGH
    }
}

enum class TargetFps(val fps: Int, val label: String) {
    FPS_30(30, "30 FPS"),
    FPS_60(60, "60 FPS");

    companion object {
        fun fromValue(fps: Int): TargetFps = if (fps <= 35) FPS_30 else FPS_60
    }
}

enum class AiDifficulty(val id: String, val label: String) {
    EASY("easy", "Casual"),
    NORMAL("normal", "Tactical"),
    MASTER("master", "Grandmaster");

    companion object {
        fun fromId(raw: String): AiDifficulty =
            entries.firstOrNull { it.id == raw } ?: NORMAL
    }
}

enum class AvatarIcon(val id: String, val label: String) {
    CROWN("crown", "Royal Crown"),
    DICE("dice", "Lucky Dice"),
    TROPHY("trophy", "Champion"),
    DIAMOND("diamond", "Diamond"),
    BOLT("bolt", "Striker"),
    STAR("star", "All-Star");

    companion object {
        fun fromId(raw: String): AvatarIcon =
            entries.firstOrNull { it.id == raw } ?: CROWN
    }
}

enum class AchievementId(
    val id: String,
    val title: String,
    val description: String,
    val xpReward: Long
) {
    FIRST_VICTORY("first_victory", "Royal Debut", "Win your very first match in any 3D game", 120L),
    LUDO_MONARCH("ludo_monarch", "Ludo Monarch", "Win a Ludo Royal match", 180L),
    CARROM_SHARPSHOOTER("carrom_sharpshooter", "Pocket Master", "Score 100+ points in Carrom Board", 180L),
    BUBBLE_POP_HERO("bubble_pop_hero", "Prismatic Burst", "Reach 1,200+ points in Bubble Shooter", 160L),
    VIAL_GENIUS("vial_genius", "Alchemist", "Reach Level 3+ in Ball Sort", 160L),
    TILE_2048("tile_2048", "Cube Architect", "Score 1,500+ points in Casual 2048", 200L),
    STREAK_THREE("streak_three", "Unstoppable Trio", "Achieve a 3-win streak in any game", 220L),
    DAILY_CHAMPION("daily_champion", "Daily Challenger", "Complete a Daily Challenge", 250L);

    companion object {
        fun fromId(raw: String): AchievementId? = entries.firstOrNull { it.id == raw }
    }
}

data class DailyChallenge(
    val dateKey: String,
    val gameKey: GameKey,
    val title: String,
    val description: String,
    val targetScore: Long,
    val seed: Int,
    val xpBonus: Long = 250L
)

data class ArcadeSettings(
    val darkTheme: Boolean = true,
    val boardTheme: BoardTheme = BoardTheme.MAHOGANY,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val targetFps: TargetFps = TargetFps.FPS_60,
    val batterySaver: Boolean = false,
    val avatarIcon: AvatarIcon = AvatarIcon.CROWN
) {
    val effectiveFps: Int
        get() = if (batterySaver) 30 else targetFps.fps

    val effectiveQuality: GraphicsQuality
        get() = if (batterySaver && graphicsQuality == GraphicsQuality.HIGH) GraphicsQuality.MEDIUM else graphicsQuality
}

data class TournamentMatch(
    val round: Int, // 1 = Semifinal, 2 = Final
    val matchIndex: Int,
    val p1Name: String,
    val p2Name: String,
    val p1Score: Int = 0,
    val p2Score: Int = 0,
    val winnerName: String? = null
)

data class TournamentState(
    val id: String = "",
    val gameKey: GameKey = GameKey.LUDO,
    val title: String = "Royal Cup",
    val difficulty: AiDifficulty = AiDifficulty.NORMAL,
    val playerName: String = "Royal Player",
    val matches: List<TournamentMatch> = emptyList(),
    val championName: String? = null
)

data class MatchRecoverySnapshot(
    val gameKey: GameKey,
    val modeLabel: String,
    val summary: String,
    val payloadJson: String,
    val savedAtMs: Long
)

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    val userId: String = "",
    val displayName: String = "Arcade Player",
    val avatarColor: String = "amber",
    val avatarIcon: String = AvatarIcon.CROWN.id,
    val boardTheme: String = BoardTheme.MAHOGANY.id,
    val totalMatchesPlayed: Long = 0L,
    val totalWins: Long = 0L,
    val arcadeXp: Long = 0L,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val achievements: List<String> = emptyList(),
    val dailyStreak: Long = 0L,
    val lastDailyDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameStat(
    val userId: String = "",
    val gameKey: String = GameKey.LUDO.id,
    val highScore: Long = 0L,
    val bestLevel: Long = 1L,
    val matchesPlayed: Long = 0L,
    val wins: Long = 0L,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameKey: String = GameKey.LUDO.id,
    val modeLabel: String = "",
    val score: Long = 0L,
    val outcome: String = MatchOutcome.COMPLETED.id,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    val userId: String = "",
    val displayName: String = "Arcade Player",
    val avatarColor: String = "amber",
    val avatarIcon: String = AvatarIcon.CROWN.id,
    val arcadeXp: Long = 0L,
    val totalWins: Long = 0L,
    val totalMatchesPlayed: Long = 0L,
    val bestScore: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendInvite(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val toUid: String = "",
    val roomCode: String = "",
    val gameKey: String = GameKey.LUDO.id,
    val status: String = "pending", // pending, accepted, declined
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val gameKey: String = GameKey.LUDO.id,
    val hostUid: String = "",
    val hostName: String = "Host",
    val guestUid: String = "",
    val guestName: String = "",
    val memberUids: List<String> = emptyList(),
    @get:com.google.firebase.firestore.PropertyName("isPrivate")
    @com.google.firebase.firestore.PropertyName("isPrivate")
    val isPrivate: Boolean = false,
    val invitedUids: List<String> = emptyList(),
    val status: String = "waiting",
    val turnSeat: Long = 1L,
    val winnerSeat: Long = 0L,
    val boardPayload: String = "",
    val statusMessage: String = "Waiting for opponent...",
    val moveSeq: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
