package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.ui.components.PhaseTag
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.rememberTodayDateKey

@Composable
fun SleepScreen(
    logs: List<SleepLog>,
    sleepGoalMinutes: Int,
    onSaveSleep: (bedHour: Int, bedMin: Int, wakeHour: Int, wakeMin: Int, notes: String?) -> Unit,
    onDeleteSleep: (dateKey: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val todayKey = rememberTodayDateKey()
    val todayLog = remember(logs, todayKey) { logs.firstOrNull { it.dateKey == todayKey } }
    val sortedLogs = remember(logs) { logs.sortedByDescending { it.dateKey }.take(14) }
    val last7Keys = remember(todayKey) { ResetDateUtils.recentDateKeys(7).toSet() }
    val weeklyLogs = remember(logs, last7Keys) { logs.filter { it.dateKey in last7Keys } }
    val weeklyAvg = remember(weeklyLogs) {
        if (weeklyLogs.isEmpty()) 0 else weeklyLogs.sumOf { it.durationMinutes.toInt() } / weeklyLogs.size
    }
    var deletingSleep by remember { mutableStateOf<SleepLog?>(null) }

    var bedHour by remember(todayLog?.dateKey, todayLog?.bedtimeHour) {
        mutableIntStateOf(todayLog?.bedtimeHour?.toInt() ?: 23)
    }
    var bedMin by remember(todayLog?.dateKey, todayLog?.bedtimeMinute) {
        mutableIntStateOf(todayLog?.bedtimeMinute?.toInt() ?: 30)
    }
    var wakeHour by remember(todayLog?.dateKey, todayLog?.wakeHour) {
        mutableIntStateOf(todayLog?.wakeHour?.toInt() ?: 7)
    }
    var wakeMin by remember(todayLog?.dateKey, todayLog?.wakeMinute) {
        mutableIntStateOf(todayLog?.wakeMinute?.toInt() ?: 15)
    }
    var notes by remember(todayLog?.dateKey, todayLog?.notes) {
        mutableStateOf(todayLog?.notes ?: "")
    }

    val previewMinutes = ResetDateUtils.computeSleepDurationMinutes(bedHour, bedMin, wakeHour, wakeMin)
    val crossesMidnight = (wakeHour * 60 + wakeMin) < (bedHour * 60 + bedMin)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("sleep_list"),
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
                        Text("Sleep", style = MaterialTheme.typography.headlineMedium)
                    }
                    PhaseTag(
                        label = "Goal: ${ResetDateUtils.formatMinutes(sleepGoalMinutes)}",
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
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
                            Text("Calculated duration", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = previewMinutes?.let { ResetDateUtils.formatMinutes(it) } ?: "Invalid",
                                style = MaterialTheme.typography.displaySmall,
                                color = if (previewMinutes != null) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.error,
                            )
                        }
                        if (weeklyAvg > 0) {
                            PhaseTag(
                                label = "7d avg: ${ResetDateUtils.formatMinutes(weeklyAvg)}",
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    if (crossesMidnight) {
                        Text(
                            text = "Cross-midnight session detected automatically",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    TimeStepperRow(
                        label = "Bedtime",
                        timeText = ResetDateUtils.formatClock(bedHour, bedMin),
                        onMinus15 = {
                            val total = ((bedHour * 60 + bedMin) - 15 + 1440) % 1440
                            bedHour = total / 60; bedMin = total % 60
                        },
                        onPlus15 = {
                            val total = ((bedHour * 60 + bedMin) + 15) % 1440
                            bedHour = total / 60; bedMin = total % 60
                        },
                        tagPrefix = "bedtime",
                    )
                    Spacer(Modifier.height(10.dp))
                    TimeStepperRow(
                        label = "Wake-up time",
                        timeText = ResetDateUtils.formatClock(wakeHour, wakeMin),
                        onMinus15 = {
                            val total = ((wakeHour * 60 + wakeMin) - 15 + 1440) % 1440
                            wakeHour = total / 60; wakeMin = total % 60
                        },
                        onPlus15 = {
                            val total = ((wakeHour * 60 + wakeMin) + 15) % 1440
                            wakeHour = total / 60; wakeMin = total % 60
                        },
                        tagPrefix = "wake",
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { if (it.length <= 500) notes = it },
                        label = { Text("Sleep notes (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onSaveSleep(bedHour, bedMin, wakeHour, wakeMin, notes.takeIf { it.isNotBlank() })
                        },
                        enabled = previewMinutes != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_sleep_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (todayLog == null) "Save sleep log" else "Update today's sleep")
                    }
                }
            }

            item {
                SectionHeaderRow(title = "Sleep history (${sortedLogs.size})")
            }

            if (sortedLogs.isEmpty()) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No sleep sessions recorded yet. Set your bedtime and wake-up time above.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(sortedLogs, key = { it.dateKey }) { log ->
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ResetDateUtils.shortDateLabel(log.dateKey)} · ${ResetDateUtils.formatMinutes(log.durationMinutes.toInt())}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${ResetDateUtils.formatClock(log.bedtimeHour.toInt(), log.bedtimeMinute.toInt())} → ${ResetDateUtils.formatClock(log.wakeHour.toInt(), log.wakeMinute.toInt())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { deletingSleep = log },
                                modifier = Modifier.testTag("sleep_delete_${log.dateKey}"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete sleep log",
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

    deletingSleep?.let { log ->
        AlertDialog(
            onDismissRequest = { deletingSleep = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete sleep log?") },
            text = {
                Text(
                    "Remove the sleep entry for ${ResetDateUtils.shortDateLabel(log.dateKey)} (${ResetDateUtils.formatMinutes(log.durationMinutes.toInt())})?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSleep(log.dateKey)
                        deletingSleep = null
                    },
                    modifier = Modifier.testTag("confirm_delete_sleep_button"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSleep = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TimeStepperRow(
    label: String,
    timeText: String,
    onMinus15: () -> Unit,
    onPlus15: () -> Unit,
    tagPrefix: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(timeText, style = MaterialTheme.typography.headlineSmall)
            }
            Row {
                IconButton(onClick = onMinus15, modifier = Modifier.testTag("${tagPrefix}_minus")) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Minus 15 minutes")
                }
                IconButton(onClick = onPlus15, modifier = Modifier.testTag("${tagPrefix}_plus")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Plus 15 minutes")
                }
            }
        }
    }
}
