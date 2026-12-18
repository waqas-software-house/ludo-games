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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.AiDifficulty
import com.example.ui.theme.RoyalGold

@Composable
fun LudoCustomPlayersDialog(
    initialConfig: LudoMatchConfig,
    onDismiss: () -> Unit,
    onConfirm: (LudoMatchConfig) -> Unit
) {
    var playerCount by remember { mutableIntStateOf(initialConfig.activeSeats.size.coerceIn(2, 4)) }
    var difficulty by remember { mutableStateOf(initialConfig.difficulty) }

    // Per slot (0..3): selected color, name, human/AI
    val defaultColors = remember {
        val active = initialConfig.activeColors.ifEmpty { LudoColor.entries }
        val remaining = LudoColor.entries.filter { it !in active }
        (active + remaining).take(4)
    }
    val slotColors = remember {
        mutableStateMapOf(
            0 to defaultColors[0],
            1 to defaultColors[1],
            2 to defaultColors[2],
            3 to defaultColors[3]
        )
    }
    val slotNames = remember {
        mutableStateMapOf<Int, String>().apply {
            for (i in 0..3) {
                val c = defaultColors[i]
                put(i, initialConfig.seats.firstOrNull { it.color == c }?.name ?: "Player ${i + 1}")
            }
        }
    }
    val slotControls = remember {
        mutableStateMapOf<Int, LudoControlType>().apply {
            for (i in 0..3) {
                val c = defaultColors[i]
                val ctrl = initialConfig.seats.firstOrNull { it.color == c }?.control
                put(i, if (ctrl != null && ctrl != LudoControlType.OFF) ctrl else LudoControlType.HUMAN)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Custom Ludo Players",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Players (2, 3, or 4)",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalGold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2, 3, 4).forEach { count ->
                        val selected = playerCount == count
                        Surface(
                            color = if (selected) RoyalGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) RoyalGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { playerCount = count }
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
                }

                Text(
                    text = "AI Difficulty",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalGold
                )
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

                for (slot in 0 until playerCount) {
                    val c = slotColors[slot] ?: LudoColor.entries[slot]
                    val ctrl = slotControls[slot] ?: LudoControlType.HUMAN
                    val nameVal = slotNames[slot] ?: "Player ${slot + 1}"

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, c.primaryColor.copy(alpha = 0.5f))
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
                                    Text(
                                        text = "P${slot + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.primaryColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    // Color swap circles (ensures unique colors across slots)
                                    LudoColor.entries.forEach { candidate ->
                                        val isMine = c == candidate
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(candidate.primaryColor)
                                                .border(
                                                    width = if (isMine) 2.5.dp else 0.dp,
                                                    color = if (isMine) Color.White else Color.Transparent,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    if (!isMine) {
                                                        val otherSlot = (0..3).firstOrNull { slotColors[it] == candidate }
                                                        if (otherSlot != null) {
                                                            slotColors[otherSlot] = c
                                                        }
                                                        slotColors[slot] = candidate
                                                    }
                                                }
                                        )
                                    }
                                }

                                Surface(
                                    color = if (ctrl == LudoControlType.HUMAN) c.primaryColor.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, c.primaryColor),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            slotControls[slot] =
                                                if (ctrl == LudoControlType.HUMAN) LudoControlType.AI else LudoControlType.HUMAN
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (ctrl == LudoControlType.HUMAN) "Human" else "AI Bot",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = c.primaryColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = nameVal,
                                onValueChange = { if (it.length <= 18) slotNames[slot] = it },
                                label = { Text("${c.displayName} Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val seatsByColor = LudoColor.entries.associateWith { color ->
                        val activeSlot = (0 until playerCount).firstOrNull { slotColors[it] == color }
                        if (activeSlot != null) {
                            val ctrl = slotControls[activeSlot] ?: LudoControlType.HUMAN
                            val rawName = slotNames[activeSlot].orEmpty().trim()
                            val cleanName = rawName.ifEmpty {
                                if (ctrl == LudoControlType.AI) "${color.displayName} AI" else "Player ${activeSlot + 1}"
                            }
                            LudoSeatConfig(color, cleanName, ctrl)
                        } else {
                            LudoSeatConfig(color, color.displayName, LudoControlType.OFF)
                        }
                    }
                    // Preserve active turn order starting from Slot 0 -> Slot N-1
                    val orderedSeats = (0 until playerCount).mapNotNull { slotColors[it]?.let { c -> seatsByColor[c] } } +
                        LudoColor.entries.mapNotNull { c ->
                            if ((0 until playerCount).none { slotColors[it] == c }) seatsByColor[c] else null
                        }
                    val humanCount = orderedSeats.count { it.control == LudoControlType.HUMAN }
                    val aiCount = orderedSeats.count { it.control == LudoControlType.AI }
                    val title = when {
                        aiCount == 0 -> "${playerCount}P Manual"
                        humanCount == 1 -> "${playerCount}P vs AI"
                        else -> "${playerCount}P Custom"
                    }
                    onConfirm(LudoMatchConfig(title = title, seats = orderedSeats, difficulty = difficulty))
                },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF0A0F1F)),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.testTag("ludo_custom_start_button")
            ) {
                Text("Start 3D Match", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
