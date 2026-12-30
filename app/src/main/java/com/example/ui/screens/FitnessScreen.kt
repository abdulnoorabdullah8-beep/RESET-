package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.FitnessLog
import com.example.data.model.FitnessType
import com.example.data.model.ResetDateUtils
import com.example.ui.components.PhaseTag
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.rememberTodayDateKey
import java.util.Locale

@Composable
fun FitnessScreen(
    logs: List<FitnessLog>,
    onAddLog: (FitnessType, String, Int, Double?, String?) -> Unit,
    onDeleteLog: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val todayKey = rememberTodayDateKey()
    val last7Keys = remember(todayKey) { ResetDateUtils.recentDateKeys(7).toSet() }
    val todayMinutes = remember(logs, todayKey) {
        logs.filter { it.dateKey == todayKey }.sumOf { it.durationMinutes.toInt() }
    }
    val weeklyLogs = remember(logs, last7Keys) { logs.filter { it.dateKey in last7Keys } }
    val weeklyMinutes = remember(weeklyLogs) { weeklyLogs.sumOf { it.durationMinutes.toInt() } }
    val weeklyDistance = remember(weeklyLogs) { weeklyLogs.sumOf { it.distanceKm ?: 0.0 } }
    val sortedLogs = remember(logs) {
        logs.sortedWith(
            compareByDescending<FitnessLog> { it.dateKey }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )
    }

    var showDialog by remember { mutableStateOf(false) }
    var deletingLog by remember { mutableStateOf<FitnessLog?>(null) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("fitness_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Go back")
                        }
                        Text("Fitness", style = MaterialTheme.typography.headlineMedium)
                    }
                    Button(
                        onClick = { showDialog = true },
                        modifier = Modifier.height(48.dp).testTag("log_fitness_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Log", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Active today", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = ResetDateUtils.formatMinutes(todayMinutes),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        PhaseTag(
                            label = "7d: ${ResetDateUtils.formatMinutes(weeklyMinutes)}",
                            accentColor = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val distLabel = if (weeklyDistance > 0.0) {
                        String.format(Locale.US, " · %.1f km walked/run this week", weeklyDistance)
                    } else ""
                    Text(
                        text = "${weeklyLogs.size} sessions this week$distLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionHeaderRow(title = "Activity history (${sortedLogs.size})")
            }

            if (sortedLogs.isEmpty()) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No walking or workout logs yet. Tap Log to record movement without needing a wearable.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(sortedLogs, key = { it.id }) { log ->
                    val type = FitnessType.fromRaw(log.activityType)
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.title, style = MaterialTheme.typography.titleMedium)
                                val dist = log.distanceKm?.let {
                                    String.format(Locale.US, " · %.1f km", it)
                                } ?: ""
                                Text(
                                    text = "${ResetDateUtils.shortDateLabel(log.dateKey)} · ${type.label} · ${ResetDateUtils.formatMinutes(log.durationMinutes.toInt())}$dist",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { deletingLog = log },
                                modifier = Modifier.testTag("fitness_delete_${log.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete activity",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (!log.notes.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = log.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showDialog) {
        FitnessLogDialog(
            onDismiss = { showDialog = false },
            onSave = { type, title, mins, dist, notes ->
                onAddLog(type, title, mins, dist, notes)
                showDialog = false
            },
        )
    }

    deletingLog?.let { log ->
        AlertDialog(
            onDismissRequest = { deletingLog = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete activity log?") },
            text = {
                Text(
                    "Remove \"${log.title}\" (${ResetDateUtils.formatMinutes(log.durationMinutes.toInt())}) from your history?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLog(log.id)
                        deletingLog = null
                    },
                    modifier = Modifier.testTag("confirm_delete_fitness_button"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingLog = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FitnessLogDialog(
    onDismiss: () -> Unit,
    onSave: (FitnessType, String, Int, Double?, String?) -> Unit,
) {
    var selectedType by remember { mutableStateOf(FitnessType.WALK) }
    var title by remember { mutableStateOf("Daily Walk") }
    var durationText by remember { mutableStateOf("30") }
    var distanceText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val mins = durationText.toIntOrNull()
    val dist = distanceText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val distValid = distanceText.isBlank() || (dist != null && dist in 0.0..200.0)
    val valid = title.trim().isNotEmpty() && mins != null && mins in 1..480 && distValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Log activity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FitnessType.entries.forEach { type ->
                        val active = type == selectedType
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    selectedType = type
                                    if (title == "Daily Walk" || title in FitnessType.entries.map { "${it.label} session" }) {
                                        title = if (type == FitnessType.WALK) "Daily Walk" else "${type.label} session"
                                    }
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.outline,
                            ),
                        ) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Activity name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fitness_title_input"),
                )
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { if (it.length <= 3) durationText = it.filter(Char::isDigit) },
                    label = { Text("Duration (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = distanceText,
                    onValueChange = { if (it.length <= 6) distanceText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Distance in km (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 500) notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedType, title, mins!!, dist, notes.takeIf { it.isNotBlank() }) },
                enabled = valid,
                modifier = Modifier.testTag("save_fitness_dialog_button"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
