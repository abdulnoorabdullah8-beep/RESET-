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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.MindsetEntry
import com.example.data.model.MoodOption
import com.example.data.model.ResetDateUtils
import com.example.ui.components.PhaseTag
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.rememberTodayDateKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MindsetScreen(
    entries: List<MindsetEntry>,
    onSaveEntry: (
        mood: MoodOption,
        confidenceScore: Int,
        overthinkingNote: String?,
        comparisonNote: String?,
        wentWellNote: String?,
        improvementNote: String?,
        reflectionNote: String?,
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val todayKey = rememberTodayDateKey()
    val todayEntry = remember(entries, todayKey) { entries.firstOrNull { it.dateKey == todayKey } }
    val recentHistory = remember(entries) { entries.sortedByDescending { it.dateKey }.take(10) }

    var selectedMood by remember(todayEntry?.dateKey, todayEntry?.mood) {
        mutableStateOf(MoodOption.fromRaw(todayEntry?.mood))
    }
    var confidence by remember(todayEntry?.dateKey, todayEntry?.confidenceScore) {
        mutableIntStateOf(todayEntry?.confidenceScore?.toInt()?.coerceIn(1, 10) ?: 5)
    }
    var overthinking by remember(todayEntry?.dateKey, todayEntry?.overthinkingNote) {
        mutableStateOf(todayEntry?.overthinkingNote ?: "")
    }
    var comparison by remember(todayEntry?.dateKey, todayEntry?.comparisonNote) {
        mutableStateOf(todayEntry?.comparisonNote ?: "")
    }
    var wentWell by remember(todayEntry?.dateKey, todayEntry?.wentWellNote) {
        mutableStateOf(todayEntry?.wentWellNote ?: "")
    }
    var improvement by remember(todayEntry?.dateKey, todayEntry?.improvementNote) {
        mutableStateOf(todayEntry?.improvementNote ?: "")
    }
    var reflection by remember(todayEntry?.dateKey, todayEntry?.reflectionNote) {
        mutableStateOf(todayEntry?.reflectionNote ?: "")
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("mindset_list"),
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
                        Text("Mindset", style = MaterialTheme.typography.headlineMedium)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Private",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.height(16.dp),
                        )
                        PhaseTag(label = "Private")
                    }
                }
            }

            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Daily mood check-in", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoodOption.entries.forEach { mood ->
                            val selected = selectedMood == mood
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedMood = mood }
                                    .testTag("mood_${mood.name.lowercase()}"),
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
                                    text = mood.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Confidence today", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$confidence / 10",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = confidence.toFloat(),
                        onValueChange = { confidence = it.toInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8,
                        modifier = Modifier.fillMaxWidth().testTag("confidence_slider"),
                    )
                }
            }

            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Private journal", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = wentWell,
                        onValueChange = { if (it.length <= 1500) wentWell = it },
                        label = { Text("What went well today") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = improvement,
                        onValueChange = { if (it.length <= 1500) improvement = it },
                        label = { Text("What needs improvement") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = overthinking,
                        onValueChange = { if (it.length <= 1500) overthinking = it },
                        label = { Text("Overthinking check") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = comparison,
                        onValueChange = { if (it.length <= 1500) comparison = it },
                        label = { Text("Social comparison notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reflection,
                        onValueChange = { if (it.length <= 2000) reflection = it },
                        label = { Text("Personal reflection") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onSaveEntry(
                                selectedMood,
                                confidence,
                                overthinking.takeIf { it.isNotBlank() },
                                comparison.takeIf { it.isNotBlank() },
                                wentWell.takeIf { it.isNotBlank() },
                                improvement.takeIf { it.isNotBlank() },
                                reflection.takeIf { it.isNotBlank() },
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_mindset_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (todayEntry == null) "Save today's check-in" else "Update today's check-in")
                    }
                }
            }

            if (recentHistory.isNotEmpty()) {
                item {
                    SectionHeaderRow(title = "Recent check-ins")
                }
                items(recentHistory, key = { it.dateKey }) { entry ->
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ResetDateUtils.shortDateLabel(entry.dateKey),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${MoodOption.fromRaw(entry.mood).label} · ${entry.confidenceScore}/10",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        val noteSections = listOfNotNull(
                            entry.wentWellNote?.takeIf { it.isNotBlank() }?.let { "Went well" to it },
                            entry.improvementNote?.takeIf { it.isNotBlank() }?.let { "Improve" to it },
                            entry.overthinkingNote?.takeIf { it.isNotBlank() }?.let { "Overthinking" to it },
                            entry.comparisonNote?.takeIf { it.isNotBlank() }?.let { "Comparison" to it },
                            entry.reflectionNote?.takeIf { it.isNotBlank() }?.let { "Reflection" to it },
                        )
                        noteSections.forEach { (heading, body) ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = heading.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
