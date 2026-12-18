package com.example.games.carrom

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
fun CarromSetupDialog(
    initialConfig: CarromMatchConfig,
    settings: ArcadeSettings = ArcadeSettings(),
    onDismiss: () -> Unit,
    onConfirm: (CarromMatchConfig) -> Unit
) {
    var difficulty by remember { mutableStateOf(initialConfig.difficulty) }

    val defaultSides = listOf(
        CarromBaselineSide.BOTTOM,
        CarromBaselineSide.RIGHT,
        CarromBaselineSide.TOP,
        CarromBaselineSide.LEFT
    )

    val seatNames = remember {
        mutableStateMapOf<Int, String>().apply {
            for (s in 1..4) {
                val found = initialConfig.seats.firstOrNull { it.seatNumber == s }
                put(s, found?.name ?: "Player $s")
            }
        }
    }
    val seatControls = remember {
        mutableStateMapOf<Int, CarromControlType>().apply {
            for (s in 1..4) {
                val found = initialConfig.seats.firstOrNull { it.seatNumber == s }
                put(s, found?.control ?: CarromControlType.DISABLED)
            }
        }
    }
    val seatTeams = remember {
        mutableStateMapOf<Int, Int>().apply {
            for (s in 1..4) {
                val found = initialConfig.seats.firstOrNull { it.seatNumber == s }
                put(s, found?.team ?: if (s % 2 == 1) 1 else 2)
            }
        }
    }
    val seatAvatars = remember {
        mutableStateMapOf<Int, AvatarIcon>().apply {
            for (s in 1..4) {
                val found = initialConfig.seats.firstOrNull { it.seatNumber == s }
                put(s, found?.avatar ?: AvatarIcon.entries[(s - 1) % AvatarIcon.entries.size])
            }
        }
    }
    val seatColors = remember {
        mutableStateMapOf<Int, CarromSeatColor>().apply {
            for (s in 1..4) {
                val found = initialConfig.seats.firstOrNull { it.seatNumber == s }
                put(s, found?.seatColor ?: CarromSeatColor.entries[(s - 1) % CarromSeatColor.entries.size])
            }
        }
    }

    val activeCount = (1..4).count { (seatControls[it] ?: CarromControlType.DISABLED) != CarromControlType.DISABLED }
    val showcaseScene = remember { PlayerShowcase3DScene() }
    showcaseScene.players = (1..4).mapNotNull { seatNum ->
        val ctrl = seatControls[seatNum] ?: CarromControlType.DISABLED
        if (ctrl == CarromControlType.DISABLED) null else {
            val col = seatColors[seatNum] ?: CarromSeatColor.CYAN
            ShowcasePlayerItem(
                label = seatNames[seatNum] ?: "Player $seatNum",
                rgb = col.rgb,
                isHuman = ctrl == CarromControlType.HUMAN,
                isCarromStriker = true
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
            border = BorderStroke(1.2.dp, EmeraldAccent.copy(alpha = 0.55f)),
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
                            text = "3D Carrom Player Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "2–4 Players • Custom strikers, teams & avatars",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent
                        )
                    }
                    Surface(
                        color = EmeraldAccent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "${activeCount}P Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Live 3D Striker Showcase
                Surface(
                    color = Color(0xFF0A0F1E),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    ArcadeGLSurfaceView(
                        scene = showcaseScene,
                        cameraController = showcaseScene.camera,
                        settings = settings,
                        orbitEnabled = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("carrom_3d_player_showcase")
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick 2P / 3P / 4P Seat Count selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 3, 4).forEach { count ->
                            val sel = activeCount == count
                            Surface(
                                color = if (sel) EmeraldAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (sel) EmeraldAccent else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        for (s in 1..4) {
                                            if (s <= count) {
                                                if ((seatControls[s] ?: CarromControlType.DISABLED) == CarromControlType.DISABLED) {
                                                    seatControls[s] = CarromControlType.HUMAN
                                                }
                                            } else {
                                                seatControls[s] = CarromControlType.DISABLED
                                            }
                                        }
                                    }
                                    .testTag("carrom_count_$count")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = when (count) {
                                            2 -> "2P Singles"
                                            3 -> "3P Custom"
                                            else -> "4P Doubles"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (sel) EmeraldAccent else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // AI Difficulty
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiDifficulty.entries.forEach { diff ->
                            val sel = difficulty == diff
                            Surface(
                                color = if (sel) RoyalGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (sel) RoyalGold else MaterialTheme.colorScheme.outline),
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
                                        color = if (sel) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    for (seatNum in 1..4) {
                        val ctrl = seatControls[seatNum] ?: CarromControlType.DISABLED
                        val team = seatTeams[seatNum] ?: if (seatNum % 2 == 1) 1 else 2
                        val avatar = seatAvatars[seatNum] ?: AvatarIcon.BOLT
                        val sColor = seatColors[seatNum] ?: CarromSeatColor.CYAN
                        val isActive = ctrl != CarromControlType.DISABLED
                        val sideLabel = defaultSides[seatNum - 1].label

                        Surface(
                            color = if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isActive) sColor.composeColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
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
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        // Avatar Button (48dp touch target)
                                        Surface(
                                            color = sColor.composeColor.copy(alpha = 0.18f),
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, sColor.composeColor),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    val nextOrd = (avatar.ordinal + 1) % AvatarIcon.entries.size
                                                    seatAvatars[seatNum] = AvatarIcon.entries[nextOrd]
                                                }
                                                .testTag("carrom_seat_avatar_$seatNum")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = avatarVectorIcon(avatar),
                                                    contentDescription = "Cycle Avatar for Seat $seatNum",
                                                    tint = sColor.composeColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }

                                        Column {
                                            Text(
                                                text = "Seat $seatNum • $sideLabel",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (team == 1) "Team Ivory (White)" else "Team Onyx (Black)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (team == 1) RoyalGold else ArcadeCyan
                                            )
                                        }
                                    }

                                    // 3-way Human / AI / Off toggle
                                    Surface(
                                        color = when (ctrl) {
                                            CarromControlType.HUMAN -> EmeraldAccent.copy(alpha = 0.22f)
                                            CarromControlType.AI -> ArcadeCyan.copy(alpha = 0.16f)
                                            CarromControlType.DISABLED -> MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            when (ctrl) {
                                                CarromControlType.HUMAN -> EmeraldAccent
                                                CarromControlType.AI -> ArcadeCyan
                                                CarromControlType.DISABLED -> MaterialTheme.colorScheme.outline
                                            }
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                seatControls[seatNum] = when (ctrl) {
                                                    CarromControlType.HUMAN -> CarromControlType.AI
                                                    CarromControlType.AI -> if (activeCount > 2) CarromControlType.DISABLED else CarromControlType.HUMAN
                                                    CarromControlType.DISABLED -> CarromControlType.HUMAN
                                                }
                                            }
                                            .testTag("carrom_seat_ctrl_$seatNum")
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = when (ctrl) {
                                                    CarromControlType.HUMAN -> "Human"
                                                    CarromControlType.AI -> "AI Bot"
                                                    CarromControlType.DISABLED -> "Off"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when (ctrl) {
                                                    CarromControlType.HUMAN -> EmeraldAccent
                                                    CarromControlType.AI -> ArcadeCyan
                                                    CarromControlType.DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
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
                                            value = seatNames[seatNum] ?: "Player $seatNum",
                                            onValueChange = { if (it.length <= 18) seatNames[seatNum] = it },
                                            label = { Text("Player $seatNum Name") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("carrom_seat_name_$seatNum")
                                        )
                                        Surface(
                                            color = if (team == 1) RoyalGold.copy(alpha = 0.2f) else ArcadeCyan.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (team == 1) RoyalGold else ArcadeCyan),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { seatTeams[seatNum] = if (team == 1) 2 else 1 }
                                                .testTag("carrom_seat_team_$seatNum")
                                        ) {
                                            Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = if (team == 1) "Ivory" else "Onyx",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (team == 1) RoyalGold else ArcadeCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    // Striker color swatches (48dp touch targets)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Striker Color",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            CarromSeatColor.entries.forEach { candidate ->
                                                val isSel = sColor == candidate
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .clickable { seatColors[seatNum] = candidate }
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(candidate.composeColor)
                                                            .border(
                                                                width = if (isSel) 2.5.dp else 0.dp,
                                                                color = if (isSel) Color.White else Color.Transparent,
                                                                shape = CircleShape
                                                            )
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
                            val builtSeats = (1..4).map { s ->
                                val ctrl = seatControls[s] ?: CarromControlType.DISABLED
                                val raw = seatNames[s].orEmpty().trim()
                                val cleanName = raw.ifEmpty {
                                    if (ctrl == CarromControlType.AI) "Bot $s" else "Player $s"
                                }
                                val side = if (activeCount == 2 && ctrl != CarromControlType.DISABLED && s == 2) {
                                    CarromBaselineSide.TOP
                                } else {
                                    defaultSides[s - 1]
                                }
                                CarromSeatConfig(
                                    seatNumber = s,
                                    name = cleanName,
                                    isHuman = ctrl == CarromControlType.HUMAN,
                                    team = seatTeams[s] ?: if (s % 2 == 1) 1 else 2,
                                    side = side,
                                    control = ctrl,
                                    avatar = seatAvatars[s] ?: AvatarIcon.BOLT,
                                    seatColor = seatColors[s] ?: CarromSeatColor.CYAN
                                )
                            }
                            onConfirm(CarromMatchConfig.customPlayers(builtSeats, difficulty))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color(0xFF0A0F1F)),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("carrom_start_custom_button")
                    ) {
                        Text("Start 3D Match", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
