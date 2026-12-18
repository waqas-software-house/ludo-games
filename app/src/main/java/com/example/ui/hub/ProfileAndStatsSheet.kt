package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.data.BoardTheme
import com.example.data.GameKey
import com.example.data.GraphicsQuality
import com.example.data.MatchOutcome
import com.example.data.MatchRecord
import com.example.data.PlayerProfile
import com.example.data.TargetFps
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.VioletAccent

fun avatarAccentColor(key: String): Color = when (key) {
    "emerald" -> EmeraldAccent
    "cobalt" -> CobaltAccent
    "crimson" -> CrimsonAccent
    "violet" -> VioletAccent
    else -> AmberAccent
}

fun avatarVectorIcon(icon: AvatarIcon): ImageVector = when (icon) {
    AvatarIcon.CROWN -> Icons.Rounded.AutoAwesome
    AvatarIcon.DICE -> Icons.Rounded.Casino
    AvatarIcon.TROPHY -> Icons.Rounded.EmojiEvents
    AvatarIcon.DIAMOND -> Icons.Rounded.Diamond
    AvatarIcon.BOLT -> Icons.Rounded.Bolt
    AvatarIcon.STAR -> Icons.Rounded.Star
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileAndStatsSheet(
    profile: PlayerProfile?,
    settings: ArcadeSettings,
    history: List<MatchRecord>,
    isOnline: Boolean,
    onSavePreferences: (
        displayName: String,
        avatarColor: String,
        sound: Boolean,
        haptics: Boolean,
        avatarIcon: AvatarIcon,
        boardTheme: BoardTheme
    ) -> Unit,
    onUpdateSettings: (ArcadeSettings) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameInput by remember(profile?.displayName) {
        mutableStateOf(profile?.displayName ?: "Royal Player")
    }
    var selectedColor by remember(profile?.avatarColor) {
        mutableStateOf(profile?.avatarColor ?: "amber")
    }
    var selectedAvatarIcon by remember(settings.avatarIcon) {
        mutableStateOf(settings.avatarIcon)
    }
    var selectedBoardTheme by remember(settings.boardTheme) {
        mutableStateOf(settings.boardTheme)
    }
    var darkTheme by remember(settings.darkTheme) {
        mutableStateOf(settings.darkTheme)
    }
    var graphicsQuality by remember(settings.graphicsQuality) {
        mutableStateOf(settings.graphicsQuality)
    }
    var targetFps by remember(settings.targetFps) {
        mutableStateOf(settings.targetFps)
    }
    var batterySaver by remember(settings.batterySaver) {
        mutableStateOf(settings.batterySaver)
    }
    var soundEnabled by remember(profile?.soundEnabled) {
        mutableStateOf(profile?.soundEnabled ?: true)
    }
    var hapticsEnabled by remember(profile?.hapticsEnabled) {
        mutableStateOf(profile?.hapticsEnabled ?: true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isOnline) "Online Profile & 3D Studio" else "Offline Profile & 3D Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Surface(
                    color = if (isOnline) EmeraldAccent.copy(alpha = 0.14f) else CobaltAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isOnline) EmeraldAccent.copy(alpha = 0.45f) else CobaltAccent.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (isOnline) EmeraldAccent else CobaltAccent
                        )
                        Text(
                            text = if (isOnline) {
                                "Cloud sync active — live rooms & leaderboards unlocked."
                            } else {
                                "Instant Offline Mode — progress saved on device."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScorePill(
                        label = "Matches",
                        value = "${profile?.totalMatchesPlayed ?: 0L}",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Wins",
                        value = "${profile?.totalWins ?: 0L}",
                        accent = EmeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                    ScorePill(
                        label = "Arcade XP",
                        value = "${profile?.arcadeXp ?: 0L}",
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 40) nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RoyalGold,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Avatar Color + Icon Customization
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Avatar Badge Color & Emblem",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("amber", "emerald", "cobalt", "crimson", "violet").forEach { key ->
                            val c = avatarAccentColor(key)
                            val isSelected = selectedColor == key
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedColor = key },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) Color.White else Color.Transparent,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = key,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AvatarIcon.entries.forEach { icon ->
                            val selected = selectedAvatarIcon == icon
                            FilterChip(
                                selected = selected,
                                onClick = { selectedAvatarIcon = icon },
                                leadingIcon = {
                                    Icon(
                                        imageVector = avatarVectorIcon(icon),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(icon.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RoyalGold.copy(alpha = 0.22f),
                                    selectedLabelColor = RoyalGold
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            // 3D Board Material Theme
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "3D Board Theme",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BoardTheme.entries.forEach { theme ->
                            val selected = selectedBoardTheme == theme
                            val (r, g, b) = theme.accentColorRgb
                            val swatch = Color(r, g, b)
                            FilterChip(
                                selected = selected,
                                onClick = { selectedBoardTheme = theme },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                    )
                                },
                                label = { Text(theme.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = swatch.copy(alpha = 0.22f),
                                    selectedLabelColor = swatch
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            // Performance, FPS, Theme & Audio Toggles
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = RoyalGold)
                                Text("Dark Luxury Theme", style = MaterialTheme.typography.bodyLarge)
                            }
                            Switch(
                                checked = darkTheme,
                                onCheckedChange = {
                                    darkTheme = it
                                    onUpdateSettings(settings.copy(darkTheme = it))
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = RoyalGold)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                        Text(
                            text = "3D Graphics Quality",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GraphicsQuality.entries.forEach { q ->
                                FilterChip(
                                    selected = graphicsQuality == q,
                                    onClick = { graphicsQuality = q },
                                    label = { Text(q.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ArcadeCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = ArcadeCyan
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }

                        Text(
                            text = "Target Frame Rate",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TargetFps.entries.forEach { fps ->
                                FilterChip(
                                    selected = targetFps == fps,
                                    onClick = { targetFps = fps },
                                    label = { Text(fps.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldAccent.copy(alpha = 0.22f),
                                        selectedLabelColor = EmeraldAccent
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = EmeraldAccent)
                                Text("Battery Saver Mode", style = MaterialTheme.typography.bodyLarge)
                            }
                            Switch(
                                checked = batterySaver,
                                onCheckedChange = { batterySaver = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = EmeraldAccent)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = RoyalGold)
                                Text("Arcade Sound Effects", style = MaterialTheme.typography.bodyLarge)
                            }
                            Switch(
                                checked = soundEnabled,
                                onCheckedChange = { soundEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = RoyalGold)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Vibration, contentDescription = null, tint = EmeraldAccent)
                                Text("Haptic Feedback", style = MaterialTheme.typography.bodyLarge)
                            }
                            Switch(
                                checked = hapticsEnabled,
                                onCheckedChange = { hapticsEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = EmeraldAccent)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isOnline) {
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign Out",
                                tint = CrimsonAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Go Offline", color = CrimsonAccent)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onSignIn,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sheet_sign_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Login,
                                contentDescription = "Go Online",
                                tint = EmeraldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Go Online", color = EmeraldAccent)
                        }
                    }
                    Button(
                        onClick = {
                            onUpdateSettings(
                                ArcadeSettings(
                                    darkTheme = darkTheme,
                                    boardTheme = selectedBoardTheme,
                                    graphicsQuality = graphicsQuality,
                                    targetFps = targetFps,
                                    batterySaver = batterySaver,
                                    avatarIcon = selectedAvatarIcon
                                )
                            )
                            onSavePreferences(
                                nameInput.ifBlank { "Royal Player" },
                                selectedColor,
                                soundEnabled,
                                hapticsEnabled,
                                selectedAvatarIcon,
                                selectedBoardTheme
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalGold,
                            contentColor = Color(0xFF0A0F1F)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_profile_button")
                    ) {
                        Text("Save & Apply", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Text(
                    text = "Recent Match History",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (history.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Play any game to record your wins, high scores, and streaks here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(history, key = { it.id }) { rec ->
                    val gKey = GameKey.fromId(rec.gameKey)
                    val outcome = MatchOutcome.fromId(rec.outcome)
                    val outcomeColor = when (outcome) {
                        MatchOutcome.WIN -> EmeraldAccent
                        MatchOutcome.COMPLETED -> RoyalGold
                        MatchOutcome.LOSS -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = outcomeColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "${gKey.title} • ${rec.modeLabel}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = outcome.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = outcomeColor
                                    )
                                }
                            }
                            Text(
                                text = "${rec.score} pts",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
