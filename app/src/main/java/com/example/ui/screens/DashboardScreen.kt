package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FitnessLog
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.data.model.SleepLog
import com.example.data.model.StudySession
import com.example.data.model.TrackerSyncBanner
import com.example.ui.components.DailyProgressRing
import com.example.ui.components.DashboardMetricTile
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.SyncStatusBannerCard
import com.example.ui.components.SyncStatusChip
import com.example.ui.navigation.ResetDestination
import com.example.ui.state.ProfileUiState
import com.example.ui.state.ResetUiState
import com.example.ui.state.rememberTodayDateKey

@Composable
fun DashboardScreen(
    uiState: ResetUiState,
    profileState: ProfileUiState,
    habits: List<Habit>,
    completions: List<HabitCompletion>,
    mindsetEntries: List<MindsetEntry>,
    studySessions: List<StudySession>,
    fitnessLogs: List<FitnessLog>,
    sleepLogs: List<SleepLog>,
    onToggleHabit: (habitId: String, dateKey: String, completed: Boolean) -> Unit,
    onNavigate: (ResetDestination) -> Unit,
    onOpenAccountSheet: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    syncBanner: TrackerSyncBanner? = null,
    onRetrySync: () -> Unit = {},
) {
    val todayKey = rememberTodayDateKey()
    val todayIso = remember(todayKey) { ResetDateUtils.isoDayOfWeekForDateKey(todayKey) }
    val completedKeys = remember(completions) { completions.map { "${it.habitId}_${it.dateKey}" }.toSet() }
    val dueToday = remember(habits, todayIso) {
        habits.filter { it.active && it.scheduleDays.any { d -> d.toInt() == todayIso } }
    }
    val completedCount = remember(dueToday, completedKeys, todayKey) {
        dueToday.count { "${it.id}_$todayKey" in completedKeys }
    }
    val remainingCount = (dueToday.size - completedCount).coerceAtLeast(0)
    val completionPercent = if (dueToday.isEmpty()) 0 else (completedCount * 100) / dueToday.size

    val todaySleep = remember(sleepLogs, todayKey) { sleepLogs.firstOrNull { it.dateKey == todayKey } }
    val todayStudyMinutes = remember(studySessions, todayKey) {
        studySessions.filter { it.dateKey == todayKey }.sumOf { it.durationMinutes.toInt() }
    }
    val todayActivityMinutes = remember(fitnessLogs, todayKey) {
        fitnessLogs.filter { it.dateKey == todayKey }.sumOf { it.durationMinutes.toInt() }
    }
    val todayMood = remember(mindsetEntries, todayKey) {
        mindsetEntries.firstOrNull { it.dateKey == todayKey }
    }

    val loadedProfile = (profileState as? ProfileUiState.Success)?.profile
    val sleepGoalMinutes = loadedProfile?.sleepGoalMinutes?.toInt() ?: 480
    val studyGoalMinutes = loadedProfile?.dailyStudyGoalMinutes?.toInt() ?: 60

    val accentGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outline

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.brand_wordmark),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Text(
                            text = uiState.formattedDate,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SyncStatusChip(
                        isSynced = !isPreview && profileState is ProfileUiState.Success,
                        hasError = !isPreview && profileState is ProfileUiState.Error,
                        isPreview = isPreview,
                        onClick = onOpenAccountSheet,
                    )
                }
            }

            if (!isPreview && syncBanner != null && (syncBanner.errorKind != null || syncBanner.isLoading || syncBanner.isOfflineCache || syncBanner.hasPendingWrites)) {
                item {
                    SyncStatusBannerCard(
                        banner = syncBanner,
                        onRetry = onRetrySync,
                    )
                }
            }

            // Hero Daily Overview Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("daily_overview_card"),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = surfaceColor,
                    border = BorderStroke(1.dp, borderColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(accentGlow, surfaceColor.copy(alpha = 0f)),
                                        center = Offset(size.width * 0.85f, size.height * 0.1f),
                                        radius = size.width * 0.72f,
                                    ),
                                )
                            }
                            .padding(22.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            DailyProgressRing(percent = completionPercent)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.daily_progress_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "$completedCount completed · $remainingCount remaining",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = when {
                                        dueToday.isEmpty() -> "No habits scheduled today. Add one in Habits."
                                        remainingCount == 0 -> "Every scheduled routine is done today."
                                        else -> "Steady progress. Complete one priority at a time."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Today's Priorities Card (Live interactive toggle!)
            item {
                ResetCard(modifier = Modifier.fillMaxWidth().testTag("priorities_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_priorities_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "View all",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onNavigate(ResetDestination.Habits) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (dueToday.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(ResetDestination.Habits) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.PlaylistAddCheck,
                                    contentDescription = "Add habits",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.section_priorities_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            dueToday.take(4).forEach { habit ->
                                val done = "${habit.id}_$todayKey" in completedKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleHabit(habit.id, todayKey, !done) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (done) MaterialTheme.colorScheme.tertiary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (done) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "Completed",
                                                tint = MaterialTheme.colorScheme.onTertiary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = habit.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Core Live Metric Grid (2 x 2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DashboardMetricTile(
                            title = stringResource(R.string.section_sleep_title),
                            value = todaySleep?.let { ResetDateUtils.formatMinutes(it.durationMinutes.toInt()) } ?: "—",
                            subtitle = "Goal: ${ResetDateUtils.formatMinutes(sleepGoalMinutes)}",
                            icon = Icons.Rounded.Bedtime,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            testTag = "tile_sleep",
                            onClick = { onNavigate(ResetDestination.Sleep) },
                            modifier = Modifier.weight(1f),
                        )
                        DashboardMetricTile(
                            title = stringResource(R.string.section_career_title),
                            value = ResetDateUtils.formatMinutes(todayStudyMinutes),
                            subtitle = "Goal: ${ResetDateUtils.formatMinutes(studyGoalMinutes)}",
                            icon = Icons.Rounded.Terminal,
                            accentColor = MaterialTheme.colorScheme.primary,
                            testTag = "tile_career",
                            onClick = { onNavigate(ResetDestination.Career) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DashboardMetricTile(
                            title = stringResource(R.string.section_fitness_title),
                            value = ResetDateUtils.formatMinutes(todayActivityMinutes),
                            subtitle = if (todayActivityMinutes > 0) "Active today" else "Not logged",
                            icon = Icons.Rounded.DirectionsRun,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            testTag = "tile_fitness",
                            onClick = { onNavigate(ResetDestination.Fitness) },
                            modifier = Modifier.weight(1f),
                        )
                        DashboardMetricTile(
                            title = stringResource(R.string.section_mood_title),
                            value = todayMood?.let { MoodOption.fromRaw(it.mood).label } ?: "—",
                            subtitle = todayMood?.let { "Confidence ${it.confidenceScore}/10" } ?: "Not logged",
                            icon = Icons.Rounded.Psychology,
                            accentColor = MaterialTheme.colorScheme.primary,
                            testTag = "tile_mood",
                            onClick = { onNavigate(ResetDestination.Mindset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Quick Access list
            item {
                SectionHeaderRow(
                    title = stringResource(R.string.quick_access_title),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            item {
                val quickDestinations = ResetDestination.entries.filter { it != ResetDestination.Dashboard }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column {
                        quickDestinations.forEachIndexed { index, dest ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(dest) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("quick_access_${dest.route}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(dest.subtitleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (index < quickDestinations.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
