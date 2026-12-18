package com.example.games.ludo

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AiDifficulty
import com.example.data.ArcadeSettings
import com.example.data.AvatarIcon
import com.example.engine3d.ArcadeGLSurfaceView
import com.example.engine3d.PlayerShowcase3DScene
import com.example.engine3d.ShowcasePlayerItem
import com.example.ui.hub.avatarVectorIcon
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold

@Composable
fun LudoCustomPlayersDialog(
    initialConfig: LudoMatchConfig,
    settings: ArcadeSettings = ArcadeSettings(),
    onDismiss: () -> Unit,
    onConfirm: (LudoMatchConfig) -> Unit
) {
    var difficulty by remember { mutableStateOf(initialConfig.difficulty) }
    var teamMode by remember { mutableStateOf(initialConfig.teamMode) }

    val orderedInitialColors = remember {
        val active = initialConfig.activeColors.ifEmpty { LudoColor.entries }
        val remaining = LudoColor.entries.filter { it !in active }
        (active + remaining).take(4)
    }

    val slotColors = remember {
        mutableStateMapOf(
            0 to orderedInitialColors[0],
            1 to orderedInitialColors[1],
            2 to orderedInitialColors[2],
            3 to orderedInitialColors[3]
        )
    }
    val slotNames = remember {
        mutableStateMapOf<Int, String>().apply {
            for (i in 0..3) {
                val c = orderedInitialColors[i]
                put(i, initialConfig.seats.firstOrNull { it.color == c }?.name ?: "Player ${i + 1}")
            }
        }
    }
    val slotControls = remember {
        mutableStateMapOf<Int, LudoControlType>().apply {
            for (i in 0..3) {
                val c = orderedInitialColors[i]
                val ctrl = initialConfig.seats.firstOrNull { it.color == c }?.control ?: LudoControlType.OFF
                put(i, ctrl)
            }
        }
    }
    val slotAvatars = remember {
        mutableStateMapOf<Int, AvatarIcon>().apply {
            for (i in 0..3) {
                val c = orderedInitialColors[i]
                val av = initialConfig.seats.firstOrNull { it.color == c }?.avatar
                    ?: AvatarIcon.entries[i % AvatarIcon.entries.size]
                put(i, av)
            }
        }
    }
    val slotTeams = remember {
        mutableStateMapOf<Int, Int>().apply {
            for (i in 0..3) {
                val c = orderedInitialColors[i]
                val tm = initialConfig.seats.firstOrNull { it.color == c }?.team ?: ((i % 2) + 1)
                put(i, if (tm in 1..2) tm else ((i % 2) + 1))
            }
        }
    }

    val activeCount = (0..3).count { (slotControls[it] ?: LudoControlType.OFF) != LudoControlType.OFF }
    val showcaseScene = remember { PlayerShowcase3DScene() }
    showcaseScene.players = (0..3).mapNotNull { slot ->
        val ctrl = slotControls[slot] ?: LudoControlType.OFF
        if (ctrl == LudoControlType.OFF) null else {
            val c = slotColors[slot] ?: LudoColor.entries[slot]
            ShowcasePlayerItem(
                label = slotNames[slot] ?: c.displayName,
                rgb = c.rgb,
                isHuman = ctrl == LudoControlType.HUMAN,
                isCarromStriker = false
            )
        }
    }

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
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "3D Ludo Player Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Drag 3D pawns • Offline instant play • Min 2 seats",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalGold
                        )
                    }
                    Surface(
                        color = RoyalGold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "${activeCount}P Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Live 3D Pawn Showcase
                Surface(
                    color = Color(0xFF0A0F1E),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                ) {
                    ArcadeGLSurfaceView(
                        scene = showcaseScene,
                        cameraController = showcaseScene.camera,
                        settings = settings,
                        orbitEnabled = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ludo_3d_player_showcase")
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick active count + Team mode row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 3, 4).forEach { count ->
                            val selected = activeCount == count
                            Surface(
                                color = if (selected) RoyalGold.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        for (i in 0..3) {
                                            if (i < count) {
                                                if ((slotControls[i] ?: LudoControlType.OFF) == LudoControlType.OFF) {
                                                    slotControls[i] = LudoControlType.HUMAN
                                                }
                                            } else {
                                                slotControls[i] = LudoControlType.OFF
                                            }
                                        }
                                    }
                                    .testTag("ludo_count_$count")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${count}P",
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) RoyalGold else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Surface(
                            color = if (teamMode) ArcadeCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (teamMode) ArcadeCyan else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { teamMode = !teamMode }
                                .testTag("ludo_team_toggle")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = if (teamMode) "Teams: 2v2" else "Solo FFA",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (teamMode) ArcadeCyan else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // AI Difficulty
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiDifficulty.entries.forEach { diff ->
                            val selected = difficulty == diff
                            Surface(
                                color = if (selected) RoyalGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { difficulty = diff }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = diff.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // All 4 Seats independently configurable (Human / AI / Off)
                    for (slot in 0..3) {
                        val c = slotColors[slot] ?: LudoColor.entries[slot]
                        val ctrl = slotControls[slot] ?: LudoControlType.OFF
                        val nameVal = slotNames[slot] ?: "Player ${slot + 1}"
                        val avatar = slotAvatars[slot] ?: AvatarIcon.CROWN
                        val team = slotTeams[slot] ?: ((slot % 2) + 1)
                        val isActive = ctrl != LudoControlType.OFF

                        Surface(
                            color = if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (isActive) c.primaryColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        // Avatar Cycler (48dp touch target)
                                        Surface(
                                            color = c.primaryColor.copy(alpha = 0.18f),
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, c.primaryColor),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    val nextOrd = (avatar.ordinal + 1) % AvatarIcon.entries.size
                                                    slotAvatars[slot] = AvatarIcon.entries[nextOrd]
                                                }
                                                .testTag("ludo_seat_avatar_$slot")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = avatarVectorIcon(avatar),
                                                    contentDescription = "Cycle Avatar for P${slot + 1}",
                                                    tint = c.primaryColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }

                                        // Color swap circles (each wrapped in 48dp touch target!)
                                        LudoColor.entries.forEach { candidate ->
                                            val isMine = c == candidate
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        if (!isMine) {
                                                            val otherSlot = (0..3).firstOrNull { slotColors[it] == candidate }
                                                            if (otherSlot != null) {
                                                                slotColors[otherSlot] = c
                                                            }
                                                            slotColors[slot] = candidate
                                                        }
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(candidate.primaryColor)
                                                        .border(
                                                            width = if (isMine) 2.5.dp else 0.dp,
                                                            color = if (isMine) Color.White else Color.Transparent,
                                                            shape = CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }

                                    // Independent 3-state Human / AI / Off control
                                    Surface(
                                        color = when (ctrl) {
                                            LudoControlType.HUMAN -> c.primaryColor.copy(alpha = 0.22f)
                                            LudoControlType.AI -> ArcadeCyan.copy(alpha = 0.16f)
                                            LudoControlType.OFF -> MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            when (ctrl) {
                                                LudoControlType.HUMAN -> c.primaryColor
                                                LudoControlType.AI -> ArcadeCyan
                                                LudoControlType.OFF -> MaterialTheme.colorScheme.outline
                                            }
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                slotControls[slot] = when (ctrl) {
                                                    LudoControlType.HUMAN -> LudoControlType.AI
                                                    LudoControlType.AI -> if (activeCount > 2) LudoControlType.OFF else LudoControlType.HUMAN
                                                    LudoControlType.OFF -> LudoControlType.HUMAN
                                                }
                                            }
                                            .testTag("ludo_seat_ctrl_$slot")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = when (ctrl) {
                                                    LudoControlType.HUMAN -> "Human"
                                                    LudoControlType.AI -> "AI Bot"
                                                    LudoControlType.OFF -> "Off"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when (ctrl) {
                                                    LudoControlType.HUMAN -> c.primaryColor
                                                    LudoControlType.AI -> ArcadeCyan
                                                    LudoControlType.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (isActive) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = nameVal,
                                            onValueChange = { if (it.length <= 18) slotNames[slot] = it },
                                            label = { Text("${c.displayName} Name") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("ludo_seat_name_$slot")
                                        )
                                        if (teamMode) {
                                            Surface(
                                                color = if (team == 1) RoyalGold.copy(alpha = 0.2f) else EmeraldAccent.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, if (team == 1) RoyalGold else EmeraldAccent),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { slotTeams[slot] = if (team == 1) 2 else 1 }
                                                    .testTag("ludo_seat_team_$slot")
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 12.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "Team $team",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (team == 1) RoyalGold else EmeraldAccent,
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = activeCount >= 2,
                        onClick = {
                            val seatsByColor = LudoColor.entries.associateWith { color ->
                                val slotIdx = (0..3).firstOrNull { slotColors[it] == color }
                                val ctrl = if (slotIdx != null) slotControls[slotIdx] ?: LudoControlType.OFF else LudoControlType.OFF
                                val rawName = if (slotIdx != null) slotNames[slotIdx].orEmpty().trim() else ""
                                val cleanName = rawName.ifEmpty {
                                    if (ctrl == LudoControlType.AI) "${color.displayName} AI"
                                    else if (slotIdx != null) "Player ${slotIdx + 1}"
                                    else color.displayName
                                }
                                LudoSeatConfig(
                                    color = color,
                                    name = cleanName,
                                    control = ctrl,
                                    avatar = if (slotIdx != null) slotAvatars[slotIdx] ?: AvatarIcon.CROWN else AvatarIcon.CROWN,
                                    team = if (slotIdx != null) slotTeams[slotIdx] ?: (color.ordinal + 1) else (color.ordinal + 1)
                                )
                            }
                            val orderedSeats = (0..3).mapNotNull { slot ->
                                slotColors[slot]?.let { c -> seatsByColor[c] }
                            }
                            val humanCount = orderedSeats.count { it.control == LudoControlType.HUMAN }
                            val aiCount = orderedSeats.count { it.control == LudoControlType.AI }
                            val title = when {
                                teamMode -> "${activeCount}P Teams"
                                aiCount == 0 -> "${activeCount}P Manual"
                                humanCount == 1 -> "${activeCount}P vs AI"
                                else -> "${activeCount}P Custom"
                            }
                            onConfirm(
                                LudoMatchConfig(
                                    title = title,
                                    seats = orderedSeats,
                                    difficulty = difficulty,
                                    teamMode = teamMode
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF0A0F1F)),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("ludo_custom_start_button")
                    ) {
                        Text("Start 3D Match", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
