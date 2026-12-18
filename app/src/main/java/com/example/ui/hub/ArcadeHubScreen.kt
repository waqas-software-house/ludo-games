package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiDifficulty
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.data.BoardTheme
import com.example.data.DailyChallenge
import com.example.data.GameCategory
import com.example.data.GameKey
import com.example.data.GameStat
import com.example.data.LeaderboardEntry
import com.example.data.MatchRecord
import com.example.data.MatchRecoverySnapshot
import com.example.data.PlayEnvironmentMode
import com.example.data.PlayerProfile
import com.example.data.TournamentState
import com.example.data.UiState
import com.example.engine3d.ArcadeGLSurfaceView
import com.example.engine3d.LobbyShowcase3DScene
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CarromQueenRed
import com.example.ui.theme.CarromWoodBoard
import com.example.ui.theme.CinematicStudioStage
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.LocalArcadeExtendedColors
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoYellow
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.VioletAccent

private enum class HubFilter(val label: String) {
    ALL("All Games"),
    BOARD("Board Classics"),
    CASUAL("Casual Puzzles")
}

data class GameLaunchOptions(
    val gameKey: GameKey,
    val recover: Boolean = false,
    val dailySeed: Int? = null,
    val isCupMatch: Boolean = false,
    val manualPlayers: Int? = null,
    val openPlayerSetup: Boolean = false
)

@Composable
fun ArcadeHubScreen(
    environmentMode: PlayEnvironmentMode,
    currentUserId: String?,
    settings: ArcadeSettings,
    profileState: UiState<PlayerProfile?>,
    statsState: UiState<Map<GameKey, GameStat>>,
    historyState: UiState<List<MatchRecord>>,
    recoverySnapshots: Map<GameKey, MatchRecoverySnapshot>,
    dailyChallenge: DailyChallenge,
    dailyCompletedToday: Boolean,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    tournamentState: TournamentState?,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
    onLaunchGame: (GameLaunchOptions) -> Unit,
    onDiscardRecovery: (GameKey) -> Unit,
    onOpenOnlineArena: () -> Unit,
    onStartTournament: (GameKey, AiDifficulty, String) -> Unit,
    onResetTournament: () -> Unit,
    onSavePreferences: (
        displayName: String,
        avatarColor: String,
        sound: Boolean,
        haptics: Boolean,
        avatarIcon: AvatarIcon,
        boardTheme: BoardTheme
    ) -> Unit,
    onUpdateSettings: (ArcadeSettings) -> Unit,
    onGoOnlineSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    var activeFilter by remember { mutableStateOf(HubFilter.ALL) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var featuresSheetTab by remember { mutableStateOf<ArcadeFeatureTab?>(null) }
    val isOnline = environmentMode == PlayEnvironmentMode.ONLINE
    val ext = LocalArcadeExtendedColors.current

    val profile = (profileState as? UiState.Success)?.data
    val statsMap = (statsState as? UiState.Success)?.data ?: emptyMap()
    val history = (historyState as? UiState.Success)?.data ?: emptyList()
    val playerName = profile?.displayName ?: "Royal Player"

    val showcaseScene = remember { LobbyShowcase3DScene() }

    val filteredGames = remember(activeFilter) {
        when (activeFilter) {
            HubFilter.ALL -> GameKey.entries
            HubFilter.BOARD -> GameKey.entries.filter { it.category == GameCategory.BOARD }
            HubFilter.CASUAL -> GameKey.entries.filter { it.category == GameCategory.CASUAL }
        }
    }

    CinematicStudioStage(
        accentColor = RoyalGold,
        is3DActive = true
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("hub_games_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Profile Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showProfileSheet = true }
                            .padding(end = 8.dp)
                            .testTag("open_profile_button")
                    ) {
                        val badgeColor = avatarAccentColor(profile?.avatarColor ?: "amber")
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = 0.22f))
                                .border(1.5.dp, badgeColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = avatarVectorIcon(settings.avatarIcon),
                                contentDescription = "Player Emblem",
                                tint = badgeColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = playerName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${profile?.arcadeXp ?: 0L} XP",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RoyalGold
                                )
                                Text(
                                    text = "• ${profile?.totalWins ?: 0L} Wins",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldAccent
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (isOnline) EmeraldAccent.copy(alpha = 0.16f) else ArcadeCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (isOnline) EmeraldAccent.copy(alpha = 0.55f) else ArcadeCyan.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    if (isOnline) onOpenOnlineArena() else onGoOnlineSignIn()
                                }
                                .testTag("hub_mode_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.WifiOff,
                                    contentDescription = if (isOnline) "Online Cloud Mode" else "Offline Mode",
                                    tint = if (isOnline) EmeraldAccent else ArcadeCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isOnline) "Online" else "Offline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        IconButton(
                            onClick = { showProfileSheet = true },
                            modifier = Modifier.testTag("hub_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Profile & 3D Studio Settings",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (statusMessage != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClearStatusMessage() }
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RoyalGold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Live Interactive OpenGL ES 3.0 3D Showcase Hero Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.2.dp, ext.glassBorder),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(212.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ArcadeGLSurfaceView(
                            scene = showcaseScene,
                            cameraController = showcaseScene.camera,
                            settings = settings,
                            orbitEnabled = true,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            ext.glassSurface.copy(alpha = 0.92f),
                                            ext.glassSurface.copy(alpha = 0.55f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = RoyalGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "OPENGL ES 3.0 PBR ENGINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalGold
                                )
                            }
                            Text(
                                text = "Royal Arcade 3D",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Custom players • Smart AI • Live multiplayer",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onLaunchGame(GameLaunchOptions(GameKey.LUDO, recover = false)) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RoyalGold,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_quick_play_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("New Ludo", fontWeight = FontWeight.Bold)
                                }
                                Surface(
                                    onClick = {
                                        onLaunchGame(
                                            GameLaunchOptions(
                                                gameKey = GameKey.LUDO,
                                                recover = false,
                                                openPlayerSetup = true
                                            )
                                        )
                                    },
                                    color = ext.glassSurface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("hero_manual_setup_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = "2-4P Manual Players Setup",
                                            tint = RoyalGold,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = "2–4P Setup",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RoyalGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Auto-Recovery Saved Match Banner
            if (recoverySnapshots.isNotEmpty()) {
                item {
                    val latest = recoverySnapshots.values.maxByOrNull { it.savedAtMs }
                    if (latest != null) {
                        Surface(
                            color = EmeraldAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.2.dp, EmeraldAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = EmeraldAccent)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Resume ${latest.gameKey.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = latest.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDiscardRecovery(latest.gameKey) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Discard Saved Match",
                                        tint = CrimsonAccent
                                    )
                                }
                                Button(
                                    onClick = { onLaunchGame(GameLaunchOptions(latest.gameKey, recover = true)) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldAccent,
                                        contentColor = Color(0xFF0A0F1F)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp).testTag("banner_resume_button")
                                ) {
                                    Text("Resume", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Hub Quick Access: Leaderboards, Royal Cup Tournaments, Achievements
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { featuresSheetTab = ArcadeFeatureTab.LEADERBOARDS },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("hub_leaderboards_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = ArcadeCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Ranks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Surface(
                        onClick = { featuresSheetTab = ArcadeFeatureTab.TOURNAMENTS },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("hub_tournaments_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Cup", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Surface(
                        onClick = { featuresSheetTab = ArcadeFeatureTab.ACHIEVEMENTS },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("hub_achievements_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = VioletAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${profile?.achievements?.size ?: 0}/8",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Daily Challenge Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (dailyCompletedToday) EmeraldAccent.copy(alpha = 0.6f) else RoyalGold.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background((if (dailyCompletedToday) EmeraldAccent else RoyalGold).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (dailyCompletedToday) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = if (dailyCompletedToday) EmeraldAccent else RoyalGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dailyChallenge.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (dailyCompletedToday) {
                                    "Completed Today! Streak: ${profile?.dailyStreak ?: 1L}d"
                                } else {
                                    "${dailyChallenge.description} (+${dailyChallenge.xpBonus} XP)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                onLaunchGame(
                                    GameLaunchOptions(
                                        gameKey = dailyChallenge.gameKey,
                                        recover = false,
                                        dailySeed = dailyChallenge.seed
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (dailyCompletedToday) EmeraldAccent else RoyalGold,
                                contentColor = Color(0xFF0A0F1F)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("daily_challenge_play_button")
                        ) {
                            Text(if (dailyCompletedToday) "Replay" else "Play", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Online Multiplayer Arena Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isOnline) EmeraldAccent.copy(alpha = 0.5f) else ArcadeCyan.copy(alpha = 0.45f)
                    ),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenOnlineArena() }
                        .testTag("open_online_arena_button")
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    (if (isOnline) EmeraldAccent else ArcadeCyan).copy(alpha = 0.16f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = if (isOnline) EmeraldAccent else ArcadeCyan,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Online 3D Arena",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isOnline) {
                                    "Public & Private rooms, Friend invites & Cloud sync"
                                } else {
                                    "Sign in anytime to host rooms & invite friends"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onOpenOnlineArena,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isOnline) EmeraldAccent else ArcadeCyan,
                                contentColor = Color(0xFF0A0F1F)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(if (isOnline) "Lobby" else "Online", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HubFilter.entries) { filter ->
                        val selected = activeFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { activeFilter = filter },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalGold.copy(alpha = 0.22f),
                                selectedLabelColor = RoyalGold,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = RoyalGold
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("filter_chip_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // Game Cards
            items(filteredGames, key = { it.id }) { game ->
                val stat = statsMap[game]
                val hasRecovery = recoverySnapshots.containsKey(game)
                ArcadeGameCard(
                    game = game,
                    stat = stat,
                    hasRecovery = hasRecovery,
                    onNewGame = { onLaunchGame(GameLaunchOptions(gameKey = game, recover = false)) },
                    onResumeGame = { onLaunchGame(GameLaunchOptions(gameKey = game, recover = true)) },
                    onManualPlayers = { count ->
                        onLaunchGame(
                            GameLaunchOptions(
                                gameKey = game,
                                recover = false,
                                manualPlayers = count
                            )
                        )
                    },
                    onOpenPlayersStudio = {
                        onLaunchGame(
                            GameLaunchOptions(
                                gameKey = game,
                                recover = false,
                                openPlayerSetup = true
                            )
                        )
                    }
                )
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showProfileSheet) {
        ProfileAndStatsSheet(
            profile = profile,
            settings = settings,
            history = history,
            isOnline = isOnline,
            onSavePreferences = onSavePreferences,
            onUpdateSettings = onUpdateSettings,
            onSignIn = {
                showProfileSheet = false
                onGoOnlineSignIn()
            },
            onSignOut = {
                showProfileSheet = false
                onSignOut()
            },
            onDismiss = { showProfileSheet = false }
        )
    }

    val openTab = featuresSheetTab
    if (openTab != null) {
        ArcadeFeaturesSheet(
            initialTab = openTab,
            isOnline = isOnline,
            currentUserId = currentUserId,
            profile = profile,
            leaderboardState = leaderboardState,
            tournamentState = tournamentState,
            onStartTournament = { game, diff -> onStartTournament(game, diff, playerName) },
            onPlayTournamentMatch = { game ->
                onLaunchGame(GameLaunchOptions(gameKey = game, recover = false, isCupMatch = true))
            },
            onResetTournament = onResetTournament,
            onGoOnlineSignIn = {
                featuresSheetTab = null
                onGoOnlineSignIn()
            },
            onDismiss = { featuresSheetTab = null }
        )
    }
}

@Composable
private fun ArcadeGameCard(
    game: GameKey,
    stat: GameStat?,
    hasRecovery: Boolean,
    onNewGame: () -> Unit,
    onResumeGame: () -> Unit,
    onManualPlayers: (Int) -> Unit,
    onOpenPlayersStudio: () -> Unit
) {
    val accent = when (game) {
        GameKey.LUDO -> RoyalGold
        GameKey.CARROM -> EmeraldAccent
        GameKey.BUBBLE -> ArcadeCyan
        GameKey.BALL_SORT -> VioletAccent
        GameKey.CASUAL_2048 -> AmberAccent
    }
    val supportsManualMultiplayer = game == GameKey.LUDO || game == GameKey.CARROM

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onNewGame)
            .testTag("game_card_${game.id}")
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GameArtworkThumbnail(game = game, accent = accent)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = game.category.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if ((stat?.bestStreak ?: 0L) > 1L) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Whatshot,
                                    contentDescription = null,
                                    tint = CrimsonAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${stat?.bestStreak}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonAccent
                                )
                            }
                        }
                    }
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = game.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        val metricText = when (game) {
                            GameKey.BALL_SORT -> "Best Lv ${stat?.bestLevel ?: 1L}"
                            GameKey.BUBBLE -> "Best ${stat?.highScore ?: 0L} • Lv ${stat?.bestLevel ?: 1L}"
                            else -> "Best ${stat?.highScore ?: 0L} pts"
                        }
                        Text(
                            text = metricText,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                        if ((stat?.wins ?: 0L) > 0L) {
                            Text(
                                text = "• ${stat?.wins} Wins",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Button(
                        onClick = onNewGame,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color(0xFF0A0F1F)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("play_button_${game.id}")
                    ) {
                        Text(if (hasRecovery) "New Game" else "Play", fontWeight = FontWeight.Bold)
                    }
                    if (hasRecovery) {
                        Surface(
                            onClick = onResumeGame,
                            color = EmeraldAccent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldAccent),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("resume_button_${game.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = "Resume",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (supportsManualMultiplayer) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OFFLINE MANUAL MULTIPLAYER (PASS & PLAY)",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "No Login Needed",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldAccent
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(2, 3, 4).forEach { count ->
                                Surface(
                                    onClick = { onManualPlayers(count) },
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("hub_${game.id}_manual_${count}p")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                        Text(
                                            text = "${count}P Manual",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = onOpenPlayersStudio,
                                color = accent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, accent),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(48.dp)
                                    .testTag("hub_${game.id}_studio")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = "Players",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameArtworkThumbnail(game: GameKey, accent: Color) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (game) {
                GameKey.LUDO -> {
                    val half = w * 0.46f
                    drawRoundRect(LudoGreen, Offset(0f, 0f), Size(half, half), CornerRadius(8f))
                    drawRoundRect(LudoYellow, Offset(w - half, 0f), Size(half, half), CornerRadius(8f))
                    drawRoundRect(LudoRed, Offset(0f, h - half), Size(half, half), CornerRadius(8f))
                    drawRoundRect(LudoBlue, Offset(w - half, h - half), Size(half, half), CornerRadius(8f))
                    drawCircle(Color.White, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f))
                }
                GameKey.CARROM -> {
                    drawRoundRect(CarromWoodBoard, Offset.Zero, size, CornerRadius(12f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.11f, center = Offset(w * 0.16f, h * 0.16f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.11f, center = Offset(w * 0.84f, h * 0.16f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.11f, center = Offset(w * 0.16f, h * 0.84f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.11f, center = Offset(w * 0.84f, h * 0.84f))
                    drawCircle(CarromQueenRed, radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
                    drawCircle(ArcadeCyan, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.78f))
                }
                GameKey.BUBBLE -> {
                    drawCircle(ArcadeCyan, radius = w * 0.2f, center = Offset(w * 0.3f, h * 0.32f))
                    drawCircle(CrimsonAccent, radius = w * 0.2f, center = Offset(w * 0.7f, h * 0.32f))
                    drawCircle(RoyalGold, radius = w * 0.2f, center = Offset(w * 0.5f, h * 0.66f))
                }
                GameKey.BALL_SORT -> {
                    val tubeW = w * 0.28f
                    drawRoundRect(Color(0x4438BDF8), Offset(w * 0.14f, h * 0.1f), Size(tubeW, h * 0.8f), CornerRadius(14f))
                    drawRoundRect(Color(0x4438BDF8), Offset(w * 0.58f, h * 0.1f), Size(tubeW, h * 0.8f), CornerRadius(14f))
                    drawCircle(VioletAccent, radius = w * 0.10f, center = Offset(w * 0.28f, h * 0.72f))
                    drawCircle(EmeraldAccent, radius = w * 0.10f, center = Offset(w * 0.28f, h * 0.48f))
                    drawCircle(RoyalGold, radius = w * 0.10f, center = Offset(w * 0.72f, h * 0.72f))
                }
                GameKey.CASUAL_2048 -> {
                    val cell = w * 0.45f
                    drawRoundRect(Color(0xFFEA580C), Offset(0f, 0f), Size(cell, cell), CornerRadius(8f))
                    drawRoundRect(Color(0xFFE11D48), Offset(w - cell, 0f), Size(cell, cell), CornerRadius(8f))
                    drawRoundRect(Color(0xFF9333EA), Offset(0f, h - cell), Size(cell, cell), CornerRadius(8f))
                    drawRoundRect(RoyalGold, Offset(w - cell, h - cell), Size(cell, cell), CornerRadius(8f))
                }
            }
        }
    }
}
