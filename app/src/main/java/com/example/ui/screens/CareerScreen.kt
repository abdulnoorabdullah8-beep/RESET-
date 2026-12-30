package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.ResetDateUtils
import com.example.data.model.StudySession
import com.example.data.model.StudySource
import com.example.ui.components.PhaseTag
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.TimerState
import com.example.ui.state.rememberTodayDateKey

@Composable
fun CareerScreen(
    sessions: List<StudySession>,
    dailyGoalMinutes: Int,
    timerState: TimerState,
    onStartTimer: () -> Unit,
    onPauseTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onAddSession: (topic: String, durationMinutes: Int, notes: String?, lessonCompleted: Boolean, source: StudySource) -> Unit,
    onDeleteSession: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val todayKey = rememberTodayDateKey()
    val last7Keys = remember(todayKey) { ResetDateUtils.recentDateKeys(7).toSet() }
    val todayMinutes = remember(sessions, todayKey) {
        sessions.filter { it.dateKey == todayKey }.sumOf { it.durationMinutes.toInt() }
    }
    val weeklyMinutes = remember(sessions, last7Keys) {
        sessions.filter { it.dateKey in last7Keys }.sumOf { it.durationMinutes.toInt() }
    }
    val lessonsCompleted = remember(sessions) { sessions.count { it.lessonCompleted } }
    val sortedSessions = remember(sessions) {
        sessions.sortedWith(
            compareByDescending<StudySession> { it.dateKey }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )
    }

    var showLogDialog by remember { mutableStateOf(false) }
    var deletingSession by remember { mutableStateOf<StudySession?>(null) }
    var dialogSource by remember { mutableStateOf(StudySource.MANUAL) }
    var prefillMinutes by remember { mutableStateOf("30") }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("career_list"),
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
                        Text("DevOps", style = MaterialTheme.typography.headlineMedium)
                    }
                    Button(
                        onClick = {
                            dialogSource = StudySource.MANUAL
                            prefillMinutes = "30"
                            showLogDialog = true
                        },
                        modifier = Modifier.height(48.dp).testTag("log_study_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Log", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            // Daily Goal Progress Card
            item {
                val safeGoal = dailyGoalMinutes.coerceAtLeast(1)
                val progress = if (dailyGoalMinutes <= 0) 0f else (todayMinutes.toFloat() / safeGoal).coerceIn(0f, 1f)
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Today's focus", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${ResetDateUtils.formatMinutes(todayMinutes)} / ${ResetDateUtils.formatMinutes(dailyGoalMinutes)} goal",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        PhaseTag(label = "7d: ${ResetDateUtils.formatMinutes(weeklyMinutes)}")
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$lessonsCompleted lessons completed all-time · Path: Beginner → AWS DevOps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Live Focus Timer
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Focus session timer", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = ResetDateUtils.formatTimer(timerState.elapsedSeconds),
                        style = MaterialTheme.typography.displaySmall,
                        color = if (timerState.running) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("study_timer_display"),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { if (timerState.running) onPauseTimer() else onStartTimer() },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("timer_toggle_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                if (timerState.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(if (timerState.running) "Pause" else "Start")
                        }
                        OutlinedButton(
                            onClick = onResetTimer,
                            enabled = timerState.elapsedSeconds > 0,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer", modifier = Modifier.size(18.dp))
                        }
                        Button(
                            onClick = {
                                onPauseTimer()
                                val mins = (timerState.elapsedSeconds / 60).coerceAtLeast(1)
                                prefillMinutes = mins.toString()
                                dialogSource = StudySource.TIMER
                                showLogDialog = true
                            },
                            enabled = timerState.elapsedSeconds >= 60 && !timerState.isSubmitting,
                            modifier = Modifier.height(48.dp).testTag("save_timer_session_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(if (timerState.isSubmitting) "Saving…" else "Save")
                        }
                    }
                }
            }

            item {
                SectionHeaderRow(title = "Study log (${sortedSessions.size})")
            }

            if (sortedSessions.isEmpty()) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No study sessions yet. Start the timer or tap Log to record your first DevOps topic.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(sortedSessions, key = { it.id }) { session ->
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(session.topic, style = MaterialTheme.typography.titleMedium)
                                    if (session.lessonCompleted) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Lesson completed",
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${ResetDateUtils.shortDateLabel(session.dateKey)} · ${ResetDateUtils.formatMinutes(session.durationMinutes.toInt())} · ${session.source}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { deletingSession = session },
                                modifier = Modifier.testTag("study_delete_${session.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete session",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (!session.notes.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = session.notes,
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

    if (showLogDialog) {
        StudySessionDialog(
            initialMinutes = prefillMinutes,
            source = dialogSource,
            onDismiss = { showLogDialog = false },
            onSave = { topic, minutes, notes, lessonDone ->
                onAddSession(topic, minutes, notes, lessonDone, dialogSource)
                showLogDialog = false
            },
        )
    }

    deletingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete study session?") },
            text = {
                Text(
                    "Remove \"${session.topic}\" (${ResetDateUtils.formatMinutes(session.durationMinutes.toInt())}) from your log?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(session.id)
                        deletingSession = null
                    },
                    modifier = Modifier.testTag("confirm_delete_study_button"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StudySessionDialog(
    initialMinutes: String,
    source: StudySource,
    onDismiss: () -> Unit,
    onSave: (topic: String, minutes: Int, notes: String?, lessonCompleted: Boolean) -> Unit,
) {
    var topic by remember { mutableStateOf("") }
    var minutesText by remember(initialMinutes) { mutableStateOf(initialMinutes) }
    var notes by remember { mutableStateOf("") }
    var lessonCompleted by remember { mutableStateOf(false) }

    val parsedMinutes = minutesText.toIntOrNull()
    val valid = topic.trim().isNotEmpty() && parsedMinutes != null && parsedMinutes in 1..720

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (source == StudySource.TIMER) "Save timed session" else "Log study session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { if (it.length <= 120) topic = it },
                    label = { Text("Topic studied") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("study_topic_input"),
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { if (it.length <= 3) minutesText = it.filter(Char::isDigit) },
                    label = { Text("Duration (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("study_minutes_input"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 2000) notes = it },
                    label = { Text("Learning notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = lessonCompleted, onCheckedChange = { lessonCompleted = it })
                    Text("Mark lesson completed", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(topic, parsedMinutes!!, notes.takeIf { it.isNotBlank() }, lessonCompleted) },
                enabled = valid,
                modifier = Modifier.testTag("save_study_dialog_button"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
