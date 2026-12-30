package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FitnessLog
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.ui.components.BarDatum
import com.example.ui.components.ResetBarChart
import com.example.ui.components.ResetCard
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun isoWeekdayForKey(dateKey: String): Int {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = sdf.parse(dateKey) ?: return 1
        val cal = Calendar.getInstance().apply { time = parsed }
        ResetDateUtils.isoDayOfWeek(cal)
    } catch (_: Exception) {
        1
    }
}

@Composable
fun AnalyticsScreen(
    habits: List<Habit>,
    completions: List<HabitCompletion>,
    mindsetEntries: List<MindsetEntry>,
    studySessions: List<StudySession>,
    fitnessLogs: List<FitnessLog>,
    sleepLogs: List<SleepLog>,
    sleepGoalMinutes: Int,
    studyGoalMinutes: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var rangeDays by remember { mutableIntStateOf(7) }
    val dateKeys = remember(rangeDays) { ResetDateUtils.recentDateKeys(rangeDays) }
    val dateKeySet = remember(dateKeys) { dateKeys.toSet() }
    val activeHabits = remember(habits) { habits.filter { it.active } }
    val completionSet = remember(completions) { completions.map { "${it.habitId}_${it.dateKey}" }.toSet() }

    // Daily habit completion rates
    val habitChartData = remember(dateKeys, activeHabits, completionSet) {
        var totalDue = 0
        var totalDone = 0
        val bars = dateKeys.map { key ->
            val iso = isoWeekdayForKey(key)
            val due = activeHabits.filter { h -> h.scheduleDays.any { it.toInt() == iso } }
            val done = due.count { "${it.id}_$key" in completionSet }
            totalDue += due.size
            totalDone += done
            val pct = if (due.isEmpty()) 0f else (done * 100f) / due.size
            BarDatum(label = ResetDateUtils.shortDayLetter(key), value = pct)
        }
        Triple(bars, totalDone, totalDue)
    }
    val habitOverallPct = if (habitChartData.third == 0) 0 else (habitChartData.second * 100) / habitChartData.third

    // Study minutes per day
    val studyByDay = remember(studySessions, dateKeySet) {
        studySessions.filter { it.dateKey in dateKeySet }
            .groupBy { it.dateKey }
            .mapValues { (_, list) -> list.sumOf { it.durationMinutes.toInt() } }
    }
    val studyTotalMinutes = studyByDay.values.sum()
    val lessonsDoneInRange = remember(studySessions, dateKeySet) {
        studySessions.count { it.dateKey in dateKeySet && it.lessonCompleted }
    }
    val studyBars = remember(dateKeys, studyByDay) {
        dateKeys.map { key -> BarDatum(ResetDateUtils.shortDayLetter(key), (studyByDay[key] ?: 0).toFloat()) }
    }
    val studyChartMax = maxOf(
        studyGoalMinutes.toFloat().coerceAtLeast(30f),
        studyBars.maxOfOrNull { it.value } ?: 60f,
    )

    // Sleep duration per day
    val sleepByDay = remember(sleepLogs, dateKeySet) {
        sleepLogs.filter { it.dateKey in dateKeySet }.associate { it.dateKey to it.durationMinutes.toInt() }
    }
    val sleepAvgMinutes = if (sleepByDay.isEmpty()) 0 else sleepByDay.values.sum() / sleepByDay.size
    val sleepBars = remember(dateKeys, sleepByDay) {
        dateKeys.map { key -> BarDatum(ResetDateUtils.shortDayLetter(key), (sleepByDay[key] ?: 0).toFloat()) }
    }
    val sleepChartMax = maxOf(
        sleepGoalMinutes.toFloat().coerceAtLeast(480f),
        sleepBars.maxOfOrNull { it.value } ?: 540f,
    )

    // Fitness minutes per day
    val fitnessInRange = remember(fitnessLogs, dateKeySet) { fitnessLogs.filter { it.dateKey in dateKeySet } }
    val fitnessByDay = remember(fitnessInRange) {
        fitnessInRange.groupBy { it.dateKey }.mapValues { (_, list) -> list.sumOf { it.durationMinutes.toInt() } }
    }
    val fitnessTotalMinutes = fitnessByDay.values.sum()
    val fitnessDistance = fitnessInRange.sumOf { it.distanceKm ?: 0.0 }
    val fitnessBars = remember(dateKeys, fitnessByDay) {
        dateKeys.map { key -> BarDatum(ResetDateUtils.shortDayLetter(key), (fitnessByDay[key] ?: 0).toFloat()) }
    }
    val fitnessChartMax = maxOf(30f, fitnessBars.maxOfOrNull { it.value } ?: 30f)

    // Mindset summary
    val mindsetInRange = remember(mindsetEntries, dateKeySet) { mindsetEntries.filter { it.dateKey in dateKeySet } }
    val avgConfidence = remember(mindsetInRange) {
        if (mindsetInRange.isEmpty()) 0.0 else mindsetInRange.map { it.confidenceScore }.average()
    }
    val topMood = remember(mindsetInRange) {
        mindsetInRange.groupingBy { it.mood }.eachCount().maxByOrNull { it.value }?.key?.let { MoodOption.fromRaw(it) }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("analytics_list"),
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
                        Text("Analytics", style = MaterialTheme.typography.headlineMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7 to "7D", 30 to "30D").forEach { (days, label) ->
                            val selected = rangeDays == days
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { rangeDays = days }
                                    .testTag("analytics_range_${days}d"),
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Summary KPI Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryStatCard(
                            label = "Habits",
                            value = "$habitOverallPct%",
                            detail = "${habitChartData.second}/${habitChartData.third} done",
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatCard(
                            label = "DevOps study",
                            value = ResetDateUtils.formatMinutes(studyTotalMinutes),
                            detail = "$lessonsDoneInRange lessons",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryStatCard(
                            label = "Avg sleep",
                            value = if (sleepAvgMinutes > 0) ResetDateUtils.formatMinutes(sleepAvgMinutes) else "—",
                            detail = "${sleepByDay.size} nights logged",
                            modifier = Modifier.weight(1f),
                        )
                        SummaryStatCard(
                            label = "Fitness",
                            value = ResetDateUtils.formatMinutes(fitnessTotalMinutes),
                            detail = if (fitnessDistance > 0.0) String.format(Locale.US, "%.1f km", fitnessDistance)
                            else "${fitnessInRange.size} sessions",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Habit Completion Chart
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Daily habit completion", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Last $rangeDays days · percentage of scheduled habits completed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    ResetBarChart(
                        data = habitChartData.first,
                        maxValue = 100f,
                        barColor = MaterialTheme.colorScheme.tertiary,
                        showLabels = rangeDays == 7,
                    )
                }
            }

            // DevOps Study Hours Chart
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("DevOps study minutes", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Dashed line marks your ${ResetDateUtils.formatMinutes(studyGoalMinutes)} daily goal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    ResetBarChart(
                        data = studyBars,
                        maxValue = studyChartMax,
                        barColor = MaterialTheme.colorScheme.primary,
                        goalLineValue = studyGoalMinutes.toFloat(),
                        showLabels = rangeDays == 7,
                    )
                }
            }

            // Sleep Consistency Chart
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Sleep consistency", style = MaterialTheme.typography.titleMedium)
                    val insight = when {
                        sleepByDay.isEmpty() -> "No nights logged in this period yet."
                        sleepAvgMinutes >= sleepGoalMinutes -> "Averaging ${ResetDateUtils.formatMinutes(sleepAvgMinutes)} — meeting your ${ResetDateUtils.formatMinutes(sleepGoalMinutes)} goal."
                        else -> "Averaging ${ResetDateUtils.formatMinutes(sleepAvgMinutes)} — ${ResetDateUtils.formatMinutes(sleepGoalMinutes - sleepAvgMinutes)} below your goal."
                    }
                    Text(
                        text = insight,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    ResetBarChart(
                        data = sleepBars,
                        maxValue = sleepChartMax,
                        barColor = MaterialTheme.colorScheme.secondary,
                        goalLineValue = sleepGoalMinutes.toFloat(),
                        showLabels = rangeDays == 7,
                    )
                }
            }

            // Fitness Chart
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Fitness activity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${fitnessInRange.size} sessions · ${ResetDateUtils.formatMinutes(fitnessTotalMinutes)} total",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    ResetBarChart(
                        data = fitnessBars,
                        maxValue = fitnessChartMax,
                        barColor = MaterialTheme.colorScheme.tertiary,
                        showLabels = rangeDays == 7,
                    )
                }
            }

            // Mindset Summary Card
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Mindset summary", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    if (mindsetInRange.isEmpty()) {
                        Text(
                            text = "No mood check-ins logged in the last $rangeDays days.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Average confidence: %.1f / 10 across %d check-ins · Most common mood: %s",
                                avgConfidence,
                                mindsetInRange.size,
                                topMood?.label ?: "Steady",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    ResetCard(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
