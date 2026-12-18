package com.example.games.carrom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.RoyalGold

@Composable
fun CarromSetupDialog(
    initialConfig: CarromMatchConfig,
    onDismiss: () -> Unit,
    onConfirm: (CarromMatchConfig) -> Unit
) {
    var mode by remember { mutableStateOf(initialConfig.mode) }
    var difficulty by remember { mutableStateOf(initialConfig.difficulty) }
    val names = remember {
        mutableStateMapOf(
            1 to (initialConfig.seats.getOrNull(0)?.name ?: "Player 1"),
            2 to (initialConfig.seats.getOrNull(1)?.name ?: "Player 2"),
            3 to (initialConfig.seats.getOrNull(2)?.name ?: "Player 3"),
            4 to (initialConfig.seats.getOrNull(3)?.name ?: "Player 4")
        )
    }
    val humans = remember {
        mutableStateMapOf(
            1 to (initialConfig.seats.getOrNull(0)?.isHuman ?: true),
            2 to (initialConfig.seats.getOrNull(1)?.isHuman ?: false),
            3 to (initialConfig.seats.getOrNull(2)?.isHuman ?: true),
            4 to (initialConfig.seats.getOrNull(3)?.isHuman ?: false)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Carrom Match Setup",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Format (Singles 2P or Doubles 4P)", style = MaterialTheme.typography.labelLarge, color = EmeraldAccent)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CarromMode.entries.forEach { m ->
                        val sel = mode == m
                        Surface(
                            color = if (sel) EmeraldAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (sel) EmeraldAccent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    mode = m
                                    when (m) {
                                        CarromMode.FREESTYLE_AI -> { humans[1] = true; humans[2] = false }
                                        CarromMode.PASS_AND_PLAY -> { humans[1] = true; humans[2] = true }
                                        CarromMode.DOUBLES_AI -> { humans[1] = true; humans[2] = false; humans[3] = false; humans[4] = false }
                                        CarromMode.DOUBLES_4P -> { humans[1] = true; humans[2] = true; humans[3] = true; humans[4] = true }
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = m.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text("AI Difficulty", style = MaterialTheme.typography.labelLarge, color = RoyalGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                for (seat in 1..mode.seatCount) {
                    val isHuman = humans[seat] ?: true
                    val teamLabel = if (seat % 2 == 1) "Ivory" else "Onyx"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = names[seat] ?: "Player $seat",
                            onValueChange = { if (it.length <= 18) names[seat] = it },
                            label = { Text("Seat $seat ($teamLabel)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = if (isHuman) EmeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldAccent),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { humans[seat] = !isHuman }
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isHuman) "Human" else "AI",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanNames = names.mapValues { (k, v) -> v.trim().ifEmpty { "Player $k" } }
                    onConfirm(CarromMatchConfig.fromMode(mode, difficulty, cleanNames, humans.toMap()))
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color(0xFF0A0F1F)),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.testTag("carrom_start_custom_button")
            ) {
                Text("Start 3D Match", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
