package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PhaseTag
import com.example.ui.components.QuietEmptyCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.navigation.ResetDestination

private data class SectionBlueprint(
    val emptyTitleRes: Int,
    val emptyBodyRes: Int,
    val phaseLabelRes: Int,
    val plannedCapabilities: List<String>,
)

private fun blueprintFor(destination: ResetDestination): SectionBlueprint = when (destination) {
    ResetDestination.Habits -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_habits_title,
        emptyBodyRes = R.string.empty_state_habits_body,
        phaseLabelRes = R.string.phase_badge_phase_3,
        plannedCapabilities = listOf(
            "Create, edit, and delete custom habits",
            "Daily or selected-day schedules",
            "Complete habits with duplicate protection",
            "Weekly & monthly completion history without penalties",
        ),
    )
    ResetDestination.Mindset -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_mindset_title,
        emptyBodyRes = R.string.empty_state_mindset_body,
        phaseLabelRes = R.string.phase_badge_phase_3,
        plannedCapabilities = listOf(
            "Daily mood check-in & confidence tracker",
            "Overthinking & social comparison journals",
            "What went well / what needs improvement notes",
            "Private to your authenticated Google account",
        ),
    )
    ResetDestination.Career -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_career_title,
        emptyBodyRes = R.string.empty_state_career_body,
        phaseLabelRes = R.string.phase_badge_phase_3,
        plannedCapabilities = listOf(
            "User-managed daily DevOps study goals",
            "Focus session timer & manual session logging",
            "Topics studied, learning notes & completed lessons",
            "Weekly study hours synced across devices",
        ),
    )
    ResetDestination.Fitness -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_fitness_title,
        emptyBodyRes = R.string.empty_state_fitness_body,
        phaseLabelRes = R.string.phase_badge_phase_3,
        plannedCapabilities = listOf(
            "Daily walking duration & optional distance",
            "Workout type and duration logging",
            "Weekly activity summary",
            "Manual entry — no wearable required",
        ),
    )
    ResetDestination.Sleep -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_sleep_title,
        emptyBodyRes = R.string.empty_state_sleep_body,
        phaseLabelRes = R.string.phase_badge_phase_3,
        plannedCapabilities = listOf(
            "Manual bedtime & wake-up entry",
            "Accurate cross-midnight duration calculation",
            "Daily sleep goal & history log",
            "Weekly sleep consistency trends",
        ),
    )
    ResetDestination.Analytics -> SectionBlueprint(
        emptyTitleRes = R.string.empty_state_analytics_title,
        emptyBodyRes = R.string.empty_state_analytics_body,
        phaseLabelRes = R.string.phase_badge_phase_4,
        plannedCapabilities = listOf(
            "Daily completion percentage history",
            "Weekly habit rates & monthly progress",
            "DevOps study hours & sleep consistency",
            "Fitness activity trends with clear charts",
        ),
    )
    ResetDestination.Dashboard -> SectionBlueprint(
        emptyTitleRes = R.string.daily_progress_title,
        emptyBodyRes = R.string.daily_progress_empty_subtitle,
        phaseLabelRes = R.string.phase_badge_phase_2,
        plannedCapabilities = emptyList(),
    )
}

@Composable
fun SectionOverviewScreen(
    destination: ResetDestination,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val blueprint = blueprintFor(destination)
    val phaseText = stringResource(blueprint.phaseLabelRes)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("section_screen_${destination.route}"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("back_to_dashboard_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_button_cd),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Text(
                            text = stringResource(destination.labelRes),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    PhaseTag(label = phaseText)
                }
            }

            item {
                Text(
                    text = stringResource(destination.subtitleRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item {
                QuietEmptyCard(
                    icon = destination.selectedIcon,
                    title = stringResource(blueprint.emptyTitleRes),
                    body = stringResource(blueprint.emptyBodyRes),
                    phaseLabel = phaseText,
                )
            }

            item {
                SectionHeaderRow(
                    title = "Planned structure",
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        blueprint.plannedCapabilities.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                                )
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (index < blueprint.plannedCapabilities.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
