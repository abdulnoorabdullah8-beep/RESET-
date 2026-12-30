package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.ResetDateUtils
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.rememberTodayDateKey

@Composable
fun HabitsScreen(
    habits: List<Habit>,
    completions: List<HabitCompletion>,
    onSaveHabit: (id: String?, title: String, notes: String?, scheduleDays: List<Int>) -> Unit,
    onDeleteHabit: (String) -> Unit,
    onToggleComplete: (habitId: String, dateKey: String, completed: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val todayKey = rememberTodayDateKey()
    val todayIso = remember(todayKey) { ResetDateUtils.isoDayOfWeekForDateKey(todayKey) }
    val last7Days = remember(todayKey) { ResetDateUtils.recentDateKeys(7) }
    val completedKeys = remember(completions) { completions.map { "${it.habitId}_${it.dateKey}" }.toSet() }

    val activeHabits = remember(habits) { habits.filter { it.active } }
    val dueToday = remember(activeHabits, todayIso) {
        activeHabits.filter { habit -> habit.scheduleDays.any { it.toInt() == todayIso } }
    }
    val completedTodayCount = remember(dueToday, completedKeys, todayKey) {
        dueToday.count { "${it.id}_$todayKey" in completedKeys }
    }

    var editingHabit by remember { mutableStateOf<Habit?>(null) }
    var deletingHabit by remember { mutableStateOf<Habit?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("habits_list"),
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
                        IconButton(onClick = onBack, modifier = Modifier.testTag("habits_back")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Go back")
                        }
                        Text("Habits", style = MaterialTheme.typography.headlineMedium)
                    }
                    Button(
                        onClick = {
                            editingHabit = null
                            showEditor = true
                        },
                        modifier = Modifier.height(48.dp).testTag("add_habit_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("New", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            item {
                val pct = if (dueToday.isEmpty()) 0 else (completedTodayCount * 100) / dueToday.size
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "$completedTodayCount of ${dueToday.size} scheduled today",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (dueToday.isEmpty()) "No habits scheduled today — start small and add one."
                        else "$pct% done today. Missing a day is fine; just restart tomorrow.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (activeHabits.isEmpty()) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Build your routine", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap New to add a custom daily or weekly habit. Every completion syncs instantly across Android and web.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                item {
                    SectionHeaderRow(title = "Your routines (${activeHabits.size})")
                }
                items(activeHabits, key = { it.id }) { habit ->
                    val isDoneToday = "${habit.id}_$todayKey" in completedKeys
                    val isScheduledToday = habit.scheduleDays.any { it.toInt() == todayIso }
                    val weekCount = last7Days.count { "${habit.id}_$it" in completedKeys }

                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("habit_card_${habit.id}"),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isDoneToday) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onToggleComplete(habit.id, todayKey, !isDoneToday)
                                        }
                                        .testTag("habit_toggle_${habit.id}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isDoneToday) MaterialTheme.colorScheme.tertiary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isDoneToday) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "Completed",
                                                tint = MaterialTheme.colorScheme.onTertiary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = habit.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isDoneToday) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (isDoneToday) TextDecoration.LineThrough else TextDecoration.None,
                                    )
                                    val sub = if (isScheduledToday) "$weekCount/7 days this week"
                                    else "Rest day · $weekCount/7 days"
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingHabit = habit
                                        showEditor = true
                                    },
                                    modifier = Modifier.testTag("habit_edit_${habit.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit habit",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { deletingHabit = habit },
                                    modifier = Modifier.testTag("habit_delete_${habit.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete habit",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (!habit.notes.isNullOrBlank()) {
                                Text(
                                    text = habit.notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }

                            // 7-day completion strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                last7Days.forEach { dayKey ->
                                    val done = "${habit.id}_$dayKey" in completedKeys
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    if (done) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                ),
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = ResetDateUtils.shortDayLetter(dayKey),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (dayKey == todayKey) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showEditor) {
        HabitEditorDialog(
            initial = editingHabit,
            onDismiss = { showEditor = false },
            onSave = { title, notes, days ->
                onSaveHabit(editingHabit?.id, title, notes, days)
                showEditor = false
            },
        )
    }

    deletingHabit?.let { habit ->
        AlertDialog(
            onDismissRequest = { deletingHabit = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete habit?") },
            text = {
                Text(
                    "\"${habit.title}\" and its completion history will be removed from your synced account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteHabit(habit.id)
                        deletingHabit = null
                    },
                    modifier = Modifier.testTag("confirm_delete_habit_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingHabit = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun HabitEditorDialog(
    initial: Habit?,
    onDismiss: () -> Unit,
    onSave: (title: String, notes: String?, scheduleDays: List<Int>) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    val selectedDays = remember(initial) {
        mutableStateListOf<Int>().apply {
            addAll(initial?.scheduleDays?.map { it.toInt() } ?: listOf(1, 2, 3, 4, 5, 6, 7))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (initial == null) "New habit" else "Edit habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Habit name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("habit_title_input"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Schedule days",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    (1..7).forEach { iso ->
                        val active = iso in selectedDays
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    if (active && selectedDays.size > 1) selectedDays.remove(iso)
                                    else if (!active) selectedDays.add(iso)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ResetDateUtils.weekdayLabel(iso),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, notes.takeIf { it.isNotBlank() }, selectedDays.toList()) },
                enabled = title.trim().isNotEmpty() && selectedDays.isNotEmpty(),
                modifier = Modifier.testTag("save_habit_dialog_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
