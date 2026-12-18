package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AchievementId
import com.example.data.AiDifficulty
import com.example.data.GameKey
import com.example.data.LeaderboardEntry
import com.example.data.PlayerProfile
import com.example.data.TournamentState
import com.example.data.UiState
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.VioletAccent

enum class ArcadeFeatureTab(val label: String) {
    LEADERBOARDS("Leaderboards"),
    TOURNAMENTS("Tournaments"),
    ACHIEVEMENTS("Achievements")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcadeFeaturesSheet(
    initialTab: ArcadeFeatureTab,
    isOnline: Boolean,
    currentUserId: String?,
    profile: PlayerProfile?,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    tournamentState: TournamentState?,
    onStartTournament: (GameKey, AiDifficulty) -> Unit,
    onPlayTournamentMatch: (GameKey) -> Unit,
    onResetTournament: () -> Unit,
    onGoOnlineSignIn: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedGame by remember { mutableStateOf(GameKey.LUDO) }
    var selectedDifficulty by remember { mutableStateOf(AiDifficulty.NORMAL) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Royal Arena Hub",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ArcadeFeatureTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        color = if (selected) RoyalGold.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("feature_tab_${tab.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            when (activeTab) {
                ArcadeFeatureTab.LEADERBOARDS -> LeaderboardTabContent(
                    isOnline = isOnline,
                    currentUserId = currentUserId,
                    leaderboardState = leaderboardState,
                    onGoOnlineSignIn = onGoOnlineSignIn
                )
                ArcadeFeatureTab.TOURNAMENTS -> TournamentTabContent(
                    tournamentState = tournamentState,
                    selectedGame = selectedGame,
                    onSelectGame = { selectedGame = it },
                    selectedDifficulty = selectedDifficulty,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onStartTournament = { onStartTournament(selectedGame, selectedDifficulty) },
                    onPlayTournamentMatch = {
                        onDismiss()
                        onPlayTournamentMatch(it)
                    },
                    onResetTournament = onResetTournament
                )
                ArcadeFeatureTab.ACHIEVEMENTS -> AchievementsTabContent(profile = profile)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LeaderboardTabContent(
    isOnline: Boolean,
    currentUserId: String?,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    onGoOnlineSignIn: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().height(420.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        if (!isOnline) {
            item {
                Surface(
                    color = ArcadeCyan.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ArcadeCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = ArcadeCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Device Standing",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sign in with Google to compete on Global Top-25 Leaderboards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onGoOnlineSignIn,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Go Online")
                        }
                    }
                }
            }
        }

        when (leaderboardState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RoyalGold)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(leaderboardState.message, color = CrimsonAccent, modifier = Modifier.padding(12.dp))
                }
            }
            is UiState.Success -> {
                val entries = leaderboardState.data
                if (entries.isEmpty()) {
                    item {
                        Text(
                            text = "Play matches to post your XP & High Score onto the leaderboard!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    itemsIndexed(entries, key = { idx, item -> "${idx}_${item.userId}" }) { index, entry ->
                        val rank = index + 1
                        val rankColor = when (rank) {
                            1 -> RoyalGold
                            2 -> Color(0xFFCBD5E1)
                            3 -> Color(0xFFCD7F32)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val isMe = currentUserId != null && entry.userId == currentUserId
                        val badgeColor = avatarAccentColor(entry.avatarColor)

                        Surface(
                            color = if (isMe) RoyalGold.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (isMe) RoyalGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "#$rank",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = rankColor,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.width(34.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor.copy(alpha = 0.22f))
                                        .border(1.5.dp, badgeColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = entry.displayName.take(1).uppercase().ifEmpty { "R" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isMe) "${entry.displayName} (You)" else entry.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.totalWins} Wins • Best ${entry.bestScore} pts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${entry.arcadeXp} XP",
                                    style = MaterialTheme.typography.titleSmall,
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
}

@Composable
private fun TournamentTabContent(
    tournamentState: TournamentState?,
    selectedGame: GameKey,
    onSelectGame: (GameKey) -> Unit,
    selectedDifficulty: AiDifficulty,
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onStartTournament: () -> Unit,
    onPlayTournamentMatch: (GameKey) -> Unit,
    onResetTournament: () -> Unit
) {
    val cupGames = remember { listOf(GameKey.LUDO, GameKey.CARROM, GameKey.CASUAL_2048) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().height(420.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        if (tournamentState == null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = RoyalGold)
                            Text(
                                text = "Royal Cup — 4-Player Knockout",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Win Semifinal & Championship Final matches to lift the Royal Cup trophy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Choose Discipline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cupGames.forEach { game ->
                                FilterChip(
                                    selected = selectedGame == game,
                                    onClick = { onSelectGame(game) },
                                    label = { Text(game.title) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoyalGold.copy(alpha = 0.22f),
                                        selectedLabelColor = RoyalGold
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                        Text(
                            text = "Opponent Skill",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiDifficulty.entries.forEach { diff ->
                                FilterChip(
                                    selected = selectedDifficulty == diff,
                                    onClick = { onSelectDifficulty(diff) },
                                    label = { Text(diff.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.22f),
                                        selectedLabelColor = EmeraldAccent
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                        Button(
                            onClick = onStartTournament,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = Color(0xFF0A0F1F)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_tournament_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Enter Royal Cup", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = RoyalGold.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${tournamentState.gameKey.title} • ${tournamentState.difficulty.label} Cup",
                                style = MaterialTheme.typography.titleMedium,
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = onResetTournament) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reset Cup", tint = RoyalGold)
                            }
                        }
                        if (tournamentState.championName != null) {
                            Text(
                                text = "Champion: ${tournamentState.championName}",
                                style = MaterialTheme.typography.titleLarge,
                                color = EmeraldAccent,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            Text(
                                text = "Win your bracket match in ${tournamentState.gameKey.title} (Cup mode records automatically!)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            itemsIndexed(tournamentState.matches) { _, m ->
                val roundLabel = if (m.round == 1) "Semifinal ${m.matchIndex + 1}" else "Championship Final"
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(roundLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = ArcadeCyan)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = m.p1Name,
                                color = if (m.winnerName == m.p1Name) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (m.winnerName == m.p1Name) FontWeight.Bold else FontWeight.Medium
                            )
                            Text("vs", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = m.p2Name,
                                color = if (m.winnerName == m.p2Name) EmeraldAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (m.winnerName == m.p2Name) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        if (m.winnerName != null) {
                            Text(
                                text = "Winner: ${m.winnerName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldAccent
                            )
                        }
                    }
                }
            }

            item {
                if (tournamentState.championName == null) {
                    Button(
                        onClick = { onPlayTournamentMatch(tournamentState.gameKey) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color(0xFF0A0F1F)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play Next Cup Match", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onResetTournament,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Start New Royal Cup")
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementsTabContent(profile: PlayerProfile?) {
    val unlockedSet = (profile?.achievements ?: emptyList()).toSet()
    val progress = unlockedSet.size.toFloat() / AchievementId.entries.size.toFloat()

    LazyColumn(
        modifier = Modifier.fillMaxWidth().height(420.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Unlocked ${unlockedSet.size} / ${AchievementId.entries.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Whatshot, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Daily Streak: ${profile?.dailyStreak ?: 0L}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalGold
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = RoyalGold,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        itemsIndexed(AchievementId.entries) { _, ach ->
            val unlocked = ach.id in unlockedSet
            val tint = if (unlocked) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant
            Surface(
                color = if (unlocked) EmeraldAccent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (unlocked) EmeraldAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (unlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                        contentDescription = if (unlocked) "Unlocked" else "Locked",
                        tint = tint,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ach.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ach.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = (if (unlocked) RoyalGold else VioletAccent).copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(12.dp))
                            Text(
                                text = "+${ach.xpReward} XP",
                                style = MaterialTheme.typography.labelSmall,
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
