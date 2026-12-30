package com.example.focus

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.data.model.DeepFocusStatus
import com.example.data.model.DeepFocusTimeUtils
import com.example.ui.theme.ResetTheme
import kotlinx.coroutines.delay

/**
 * Minimal, calm blocked-app screen displayed when the user opens a distracting app
 * during an active Deep Focus session. Always includes Return to RESET, Emergency Call,
 * and an honest safety exit to end the session.
 */
class FocusBlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val blockedLabel = intent?.getStringExtra(EXTRA_BLOCKED_LABEL)
            ?.takeIf { it.isNotBlank() }
            ?: "This app"
        val emergencyContact = DeepFocusStore(this).getEmergencyContactNumber()

        setContent {
            ResetTheme {
                val store = remember { DeepFocusStore(this@FocusBlockActivity) }
                var remainingSec by remember {
                    val state = store.loadActiveState()
                    mutableIntStateOf(
                        DeepFocusTimeUtils.computeRemainingSeconds(
                            state,
                            SystemClock.elapsedRealtime(),
                            System.currentTimeMillis(),
                        )
                    )
                }
                var showEndConfirm by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    while (true) {
                        val current = DeepFocusController.refresh(this@FocusBlockActivity)
                        if (current.status != DeepFocusStatus.ACTIVE) {
                            finish()
                            break
                        }
                        remainingSec = current.remainingSeconds
                        delay(500L)
                    }
                }

                FocusBlockContent(
                    blockedAppLabel = blockedLabel,
                    remainingSeconds = remainingSec,
                    onReturnToReset = {
                        val mainIntent = Intent(this@FocusBlockActivity, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(mainIntent)
                        finish()
                    },
                    onEmergencyCall = {
                        val intent = if (emergencyContact.isNotBlank()) {
                            DeepFocusPermissions.dialIntent(emergencyContact)
                        } else {
                            DeepFocusPermissions.emergencyDialIntent()
                        }
                        DeepFocusPermissions.safeStartActivity(this@FocusBlockActivity, intent)
                    },
                    onRequestEndSession = { showEndConfirm = true },
                )

                if (showEndConfirm) {
                    AlertDialog(
                        onDismissRequest = { showEndConfirm = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        title = { Text("End Deep Focus early?") },
                        text = {
                            Text(
                                "Your selected apps will unlock and previous Do Not Disturb settings will be restored if unchanged.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    DeepFocusController.endSession(this@FocusBlockActivity, expiredNaturally = false)
                                    showEndConfirm = false
                                    finish()
                                },
                                modifier = Modifier.testTag("block_confirm_end_button"),
                            ) { Text("End session") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showEndConfirm = false }) { Text("Keep focusing") }
                        },
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCKED_LABEL = "extra_blocked_label"
    }
}

@Composable
fun FocusBlockContent(
    blockedAppLabel: String,
    remainingSeconds: Int,
    onReturnToReset: () -> Unit,
    onEmergencyCall: () -> Unit,
    onRequestEndSession: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Deep Focus active",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }

            Text(
                text = "You're in Deep Focus.",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Text(
                text = "Stay focused. Your goals are more important than this distraction.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "$blockedAppLabel is paused".uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Time remaining: ${DeepFocusTimeUtils.formatCountdown(remainingSeconds)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("block_remaining_time"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onReturnToReset,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("block_return_reset_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Return to RESET", style = MaterialTheme.typography.titleSmall)
            }

            OutlinedButton(
                onClick = onEmergencyCall,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("block_emergency_call_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Emergency Call / Dialer", style = MaterialTheme.typography.titleSmall)
            }

            TextButton(
                onClick = onRequestEndSession,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("block_end_session_button"),
            ) {
                Text("End session early")
            }
        }
    }
}
