package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CallerPolicy
import com.example.data.model.DEEP_FOCUS_DURATION_PRESETS
import com.example.data.model.DeepFocusSessionRecord
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.data.model.ResetDateUtils
import com.example.focus.DeepFocusPermissions
import com.example.ui.components.PhaseTag
import com.example.ui.components.ResetCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.state.DeepFocusUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeepFocusScreen(
    uiState: DeepFocusUiState,
    onRefreshStatus: () -> Unit,
    onSelectDuration: (Int) -> Unit,
    onTogglePackage: (String) -> Unit,
    onSetAllowPause: (Boolean) -> Unit,
    onSetCallsOnlyEnabled: (Boolean) -> Unit,
    onSetCallerPolicy: (CallerPolicy) -> Unit,
    onSetAllowRepeatCallers: (Boolean) -> Unit,
    onSetAllowAlarms: (Boolean) -> Unit,
    onSetEmergencyContact: (String) -> Unit,
    onAcceptAccessibilityDisclosure: (Boolean) -> Unit,
    onStartNow: () -> Unit,
    onSchedule: (startWallMs: Long, endWallMs: Long) -> Unit,
    onCancelScheduled: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEndEarly: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    onRequestSignIn: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshStatus() }

    var showAppPicker by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showEndConfirm by remember { mutableStateOf(false) }
    var showCustomDurationDialog by remember { mutableStateOf(false) }
    var deletingRecord by remember { mutableStateOf<DeepFocusSessionRecord?>(null) }

    val session = uiState.session
    val isActiveOrPaused = session.status.isOngoing
    val isScheduled = session.status == DeepFocusStatus.SCHEDULED
    val perms = uiState.permissions
    val displaySeconds = if (isActiveOrPaused) session.remainingSeconds else uiState.durationMinutes * 60

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("deep_focus_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("deep_focus_back")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Go back")
                        }
                        Text("Deep Focus", style = MaterialTheme.typography.headlineMedium)
                    }
                    PhaseTag(
                        label = when (session.status) {
                            DeepFocusStatus.ACTIVE -> "ACTIVE"
                            DeepFocusStatus.PAUSED -> "PAUSED"
                            DeepFocusStatus.SCHEDULED -> "SCHEDULED"
                            else -> "READY"
                        },
                        accentColor = when (session.status) {
                            DeepFocusStatus.ACTIVE -> MaterialTheme.colorScheme.tertiary
                            DeepFocusStatus.PAUSED -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }

            // Main Countdown Hero Card
            item {
                ResetCard(modifier = Modifier.fillMaxWidth().testTag("deep_focus_timer_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = when (session.status) {
                                    DeepFocusStatus.ACTIVE -> "Time remaining"
                                    DeepFocusStatus.PAUSED -> "Session paused"
                                    DeepFocusStatus.SCHEDULED -> "Scheduled session"
                                    else -> "Focus duration"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = DeepFocusTimeUtils.formatCountdown(displaySeconds),
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (session.status == DeepFocusStatus.ACTIVE) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.testTag("deep_focus_countdown"),
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Deep Focus shield",
                            tint = if (isActiveOrPaused) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    if (isActiveOrPaused) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { session.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "${session.selectedPackages.size} apps selected · " +
                                if (session.callsOnlyApplied) "Calls-Only active (${session.callerPolicy.label})"
                                else if (session.callsOnlyEnabled) "Calls-Only requested (check DND access)"
                                else "Calls-Only off",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (session.selectedPackages.isNotEmpty() && !perms.canDetectBlockedApps) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "App blocking paused — grant Usage Access below.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (session.allowPause) {
                                Button(
                                    onClick = { if (session.status == DeepFocusStatus.ACTIVE) onPause() else onResume() },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("deep_focus_pause_resume_button"),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(
                                        if (session.status == DeepFocusStatus.ACTIVE) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.size(6.dp))
                                    Text(if (session.status == DeepFocusStatus.ACTIVE) "Pause" else "Resume")
                                }
                            }
                            OutlinedButton(
                                onClick = { showEndConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("deep_focus_end_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("End session")
                            }
                        }
                    } else if (isScheduled) {
                        Spacer(Modifier.height(10.dp))
                        val fmt = remember { SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault()) }
                        Text(
                            text = "Starts ${fmt.format(Date(session.scheduledStartWallMs))} (${ResetDateUtils.formatMinutes(session.targetDurationMinutes)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onCancelScheduled,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("deep_focus_cancel_schedule_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Cancel scheduled session")
                        }
                    } else {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !perms.notificationsGranted) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    onStartNow()
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("deep_focus_start_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Start Focus")
                            }
                            OutlinedButton(
                                onClick = { showScheduleDialog = true },
                                modifier = Modifier.height(48.dp).testTag("deep_focus_schedule_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = "Schedule session", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Duration presets (when idle)
            if (!isActiveOrPaused && !isScheduled) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Duration", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DEEP_FOCUS_DURATION_PRESETS.forEach { preset ->
                                val selected = uiState.durationMinutes == preset.minutes
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onSelectDuration(preset.minutes) }
                                        .testTag("duration_preset_${preset.minutes}"),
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
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showCustomDurationDialog = true }
                                    .testTag("duration_preset_custom"),
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Allow pausing", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "You can always end a session early in an emergency.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.allowPause,
                                onCheckedChange = onSetAllowPause,
                            )
                        }
                    }
                }
            }

            // Selected distracting apps card
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Distracting apps", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${uiState.selectedPackages.size} selected · Essential system, Phone & Emergency apps are never blocked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { showAppPicker = true },
                            enabled = !isActiveOrPaused,
                            modifier = Modifier.testTag("select_blocked_apps_button"),
                        ) {
                            Text("Select")
                        }
                    }
                    if (uiState.selectedPackages.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val previewApps = uiState.installedApps.filter { it.packageName in uiState.selectedPackages }.take(6)
                        if (previewApps.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                previewApps.forEach { app ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Apps,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = app.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                val remaining = uiState.selectedPackages.size - previewApps.size
                                if (remaining > 0) {
                                    PhaseTag(label = "+$remaining more")
                                }
                            }
                        } else {
                            Text(
                                text = "${uiState.selectedPackages.size} package(s) saved on this device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Calls-Only Mode (Android Do Not Disturb)
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow Calls Only", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Uses Android Do Not Disturb to silence app notifications while allowing chosen callers. Saves and restores your previous DND settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.callsOnlyEnabled,
                            onCheckedChange = onSetCallsOnlyEnabled,
                            enabled = !isActiveOrPaused,
                            modifier = Modifier.testTag("calls_only_switch"),
                        )
                    }

                    if (uiState.callsOnlyEnabled) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "ALLOW CALLS FROM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CallerPolicy.entries.forEach { policy ->
                                val selected = uiState.callerPolicy == policy
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(enabled = !isActiveOrPaused) { onSetCallerPolicy(policy) }
                                        .testTag("caller_policy_${policy.name.lowercase()}"),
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
                                        text = policy.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Allow repeat callers", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = uiState.allowRepeatCallers,
                                onCheckedChange = onSetAllowRepeatCallers,
                                enabled = !isActiveOrPaused,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Allow alarms", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = uiState.allowAlarms,
                                onCheckedChange = onSetAllowAlarms,
                                enabled = !isActiveOrPaused,
                            )
                        }
                        if (!perms.dndAccessGranted) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { DeepFocusPermissions.safeStartActivity(context, DeepFocusPermissions.dndPolicySettingsIntent()) },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_dnd_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Grant Do Not Disturb access")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Notification suppression depends on Android settings and manufacturer behavior. Emergency calls are never blocked.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Permissions & Safety Status (device-local only)
            item {
                ResetCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Permissions & safety", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Permissions are stored locally on this Android device and never synced.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))

                    PermissionStatusRow(
                        label = "Usage Access (app blocking)",
                        granted = perms.usageAccessGranted,
                        actionLabel = if (perms.usageAccessGranted) "Manage" else "Enable",
                        onClick = { DeepFocusPermissions.safeStartActivity(context, DeepFocusPermissions.usageAccessSettingsIntent()) },
                        testTag = "perm_usage_access_button",
                    )
                    PermissionStatusRow(
                        label = "Do Not Disturb (Calls-Only)",
                        granted = perms.dndAccessGranted,
                        actionLabel = if (perms.dndAccessGranted) "Manage" else "Enable",
                        onClick = { DeepFocusPermissions.safeStartActivity(context, DeepFocusPermissions.dndPolicySettingsIntent()) },
                        testTag = "perm_dnd_button",
                    )
                    PermissionStatusRow(
                        label = "Accessibility Monitor (optional)",
                        granted = perms.accessibilityServiceEnabled && perms.accessibilityDisclosureAccepted,
                        actionLabel = if (perms.accessibilityServiceEnabled) "Disable" else "Review",
                        onClick = {
                            if (perms.accessibilityServiceEnabled) {
                                DeepFocusPermissions.safeStartActivity(context, DeepFocusPermissions.accessibilitySettingsIntent())
                            } else {
                                showAccessibilityDisclosure = true
                            }
                        },
                        testTag = "perm_accessibility_button",
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.emergencyContact,
                        onValueChange = onSetEmergencyContact,
                        label = { Text("Emergency contact number (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = if (uiState.emergencyContact.isNotBlank()) {
                                DeepFocusPermissions.dialIntent(uiState.emergencyContact)
                            } else {
                                DeepFocusPermissions.emergencyDialIntent()
                            }
                            DeepFocusPermissions.safeStartActivity(context, intent)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("deep_focus_emergency_call_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Open Emergency Dialer")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Engine: ${perms.blockingEngineLabel}. RESET never claims an unbreakable lock — you can always access Phone, Settings, and emergency services.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Session History (cloud-synced for signed-in users)
            item {
                SectionHeaderRow(title = "Deep Focus history (${uiState.history.size})")
            }

            if (isPreview) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Sign in with Google to save and sync your Deep Focus session history.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onRequestSignIn, modifier = Modifier.height(48.dp)) {
                            Text("Sign in")
                        }
                    }
                }
            } else if (uiState.historyError != null) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = uiState.historyError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else if (uiState.history.isEmpty()) {
                item {
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No Deep Focus sessions recorded yet. Sessions of 1 minute or longer sync automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(uiState.history, key = { it.sessionId.ifBlank { it.id } }) { record ->
                    ResetCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ResetDateUtils.shortDateLabel(record.dateKey)} · ${ResetDateUtils.formatMinutes(record.durationMinutes.toInt())}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${record.status} · ${record.selectedAppCount} apps" +
                                        if (record.callsOnlyEnabled) " · Calls-Only" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { deletingRecord = record },
                                modifier = Modifier.testTag("deep_focus_delete_${record.sessionId}"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete session",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAppPicker) {
        AppPickerBottomSheet(
            apps = uiState.installedApps,
            isLoading = uiState.isLoadingApps,
            selectedPackages = uiState.selectedPackages,
            onTogglePackage = onTogglePackage,
            onDismiss = { showAppPicker = false },
        )
    }

    if (showScheduleDialog) {
        ScheduleDeepFocusDialog(
            defaultDurationMinutes = uiState.durationMinutes,
            onDismiss = { showScheduleDialog = false },
            onConfirmSchedule = { startMs, endMs ->
                showScheduleDialog = false
                onSchedule(startMs, endMs)
            },
        )
    }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onAcceptAndOpenSettings = {
                onAcceptAccessibilityDisclosure(true)
                showAccessibilityDisclosure = false
                DeepFocusPermissions.safeStartActivity(context, DeepFocusPermissions.accessibilitySettingsIntent())
            },
            onDecline = { showAccessibilityDisclosure = false },
        )
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            initialMinutes = uiState.durationMinutes,
            onDismiss = { showCustomDurationDialog = false },
            onSave = { mins ->
                onSelectDuration(mins)
                showCustomDurationDialog = false
            },
        )
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("End Deep Focus early?") },
            text = {
                Text(
                    "Selected apps will be unlocked immediately and previous Do Not Disturb settings will be restored if unchanged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirm = false
                        onEndEarly()
                    },
                    modifier = Modifier.testTag("confirm_end_deep_focus_button"),
                ) { Text("End session") }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirm = false }) { Text("Keep focusing") }
            },
        )
    }

    deletingRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { deletingRecord = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete focus record?") },
            text = {
                Text(
                    "Remove this ${ResetDateUtils.formatMinutes(rec.durationMinutes.toInt())} session from your cloud history?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteHistory(rec.sessionId.ifBlank { rec.id })
                        deletingRecord = null
                    },
                    modifier = Modifier.testTag("confirm_delete_deep_focus_button"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingRecord = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (granted) "Enabled" else "Not granted",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun CustomDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var input by remember { mutableStateOf(initialMinutes.toString()) }
    val parsed = input.toIntOrNull()
    val valid = parsed != null && parsed in 1..720

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Custom duration") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= 3) input = it.filter(Char::isDigit) },
                label = { Text("Minutes (1–720)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("custom_duration_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsed!!) },
                enabled = valid,
                modifier = Modifier.testTag("save_custom_duration_button"),
            ) { Text("Set") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
