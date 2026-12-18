package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ArcadeSettings
import com.example.data.BoardTheme
import com.example.data.GraphicsQuality
import com.example.data.TargetFps
import com.example.engine3d.CameraPreset
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold

@Composable
fun GameTopBar(
    title: String,
    subtitle: String,
    accentColor: Color,
    onBack: () -> Unit,
    onRestart: (() -> Unit)? = null,
    onNewGame: (() -> Unit)? = null,
    canResume: Boolean = false,
    onResumeMatch: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("game_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Home",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                actions()
                if (onRestart != null) {
                    IconButton(
                        onClick = onRestart,
                        modifier = Modifier.testTag("game_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Restart Game",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onOpenSettings != null) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("game_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Game Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("game_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Game Options Menu",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (onNewGame != null || onRestart != null) {
                            DropdownMenuItem(
                                text = { Text("New Game") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RoyalGold)
                                },
                                onClick = {
                                    menuExpanded = false
                                    (onNewGame ?: onRestart)?.invoke()
                                },
                                modifier = Modifier.testTag("menu_new_game")
                            )
                        }
                        if (onResumeMatch != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (canResume) "Resume Match" else "Resume Match (None)")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = if (canResume) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                enabled = canResume,
                                onClick = {
                                    menuExpanded = false
                                    onResumeMatch()
                                },
                                modifier = Modifier.testTag("menu_resume_match")
                            )
                        }
                        if (onRestart != null) {
                            DropdownMenuItem(
                                text = { Text("Restart") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ArcadeCyan)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRestart()
                                },
                                modifier = Modifier.testTag("menu_restart")
                            )
                        }
                        if (onOpenSettings != null) {
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Settings, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("menu_settings")
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Home") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Home, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onBack()
                            },
                            modifier = Modifier.testTag("menu_home")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArcadeQuickSettingsDialog(
    settings: ArcadeSettings,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    onUpdateSettings: (ArcadeSettings) -> Unit,
    onToggleAudio: (sound: Boolean, haptics: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.5f)),
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .testTag("settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "3D Studio & Match Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )

                // Dark / Light Studio Theme
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Royal Studio", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (settings.darkTheme) "Midnight navy studio" else "Warm pearl daylight",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.darkTheme,
                        onCheckedChange = { onUpdateSettings(settings.copy(darkTheme = it)) },
                        modifier = Modifier.testTag("settings_theme_toggle")
                    )
                }

                // 3D Graphics Quality
                Text("3D Rendering Quality", style = MaterialTheme.typography.labelLarge, color = RoyalGold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GraphicsQuality.entries.forEach { q ->
                        val selected = settings.graphicsQuality == q
                        Surface(
                            color = if (selected) RoyalGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUpdateSettings(settings.copy(graphicsQuality = q)) }
                                .testTag("settings_quality_${q.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = q.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Board Finish
                Text("3D Board Material", style = MaterialTheme.typography.labelLarge, color = EmeraldAccent)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BoardTheme.entries.forEach { theme ->
                        val selected = settings.boardTheme == theme
                        Surface(
                            color = if (selected) EmeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) EmeraldAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUpdateSettings(settings.copy(boardTheme = theme)) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = theme.displayName.split(" ").last(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Frame Rate & Battery Saver
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetFps.entries.forEach { fps ->
                        val selected = settings.targetFps == fps
                        Surface(
                            color = if (selected) ArcadeCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) ArcadeCyan else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUpdateSettings(settings.copy(targetFps = fps)) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = fps.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) ArcadeCyan else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Battery Saver (30 FPS Cap)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.batterySaver,
                        onCheckedChange = { onUpdateSettings(settings.copy(batterySaver = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sound Effects", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = soundEnabled,
                        onCheckedChange = { onToggleAudio(it, hapticsEnabled) },
                        modifier = Modifier.testTag("settings_sound_toggle")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Haptic Feedback", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = { onToggleAudio(soundEnabled, it) },
                        modifier = Modifier.testTag("settings_haptics_toggle")
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalGold,
                        contentColor = Color(0xFF0A0F1F)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_done_button")
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CameraControlsBar(
    currentPreset: CameraPreset,
    orbitMode: Boolean,
    accentColor: Color,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleOrbit: () -> Unit,
    onResetCamera: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CameraPreset.entries.forEach { preset ->
                val selected = currentPreset == preset
                Surface(
                    onClick = { onSelectPreset(preset) },
                    color = if (selected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    border = if (selected) BorderStroke(1.dp, accentColor) else null
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleOrbit,
                modifier = Modifier.testTag("camera_orbit_toggle")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ViewInAr,
                    contentDescription = if (orbitMode) "Disable 1-Finger Orbit" else "Enable 1-Finger Orbit",
                    tint = if (orbitMode) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onResetCamera,
                modifier = Modifier.testTag("camera_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "Reset Camera",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ScorePill(
    label: String,
    value: String,
    accent: Color = RoyalGold,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GameResultBanner(
    title: String,
    subtitle: String,
    scoreText: String,
    accentColor: Color,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    onBackToHub: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = "Trophy",
                tint = accentColor,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = scoreText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToHub,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Arcade Hub", color = MaterialTheme.colorScheme.onSurface)
                }
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color(0xFF0A0F1F)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("result_primary_button")
                ) {
                    Text(primaryActionLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
