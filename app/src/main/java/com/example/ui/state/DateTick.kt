package com.example.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.ResetDateUtils
import kotlinx.coroutines.delay

/**
 * Returns today's local YYYY-MM-DD key and updates automatically on app resume
 * (e.g. timezone or date changes while backgrounded) and right after local midnight.
 */
@Composable
fun rememberTodayDateKey(): String {
    var todayKey by remember { mutableStateOf(ResetDateUtils.todayDateKey()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val latest = ResetDateUtils.todayDateKey()
                if (latest != todayKey) {
                    todayKey = latest
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(todayKey) {
        val waitMs = ResetDateUtils.millisUntilNextLocalMidnight()
        delay(waitMs)
        todayKey = ResetDateUtils.todayDateKey()
    }

    return todayKey
}
