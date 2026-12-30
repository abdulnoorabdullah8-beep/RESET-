package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

enum class ResetDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val subtitleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    @param:StringRes val phaseBadgeRes: Int?,
) {
    Dashboard(
        route = "dashboard",
        labelRes = R.string.nav_dashboard,
        subtitleRes = R.string.daily_progress_empty_subtitle,
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        phaseBadgeRes = null,
    ),
    Habits(
        route = "habits",
        labelRes = R.string.nav_habits,
        subtitleRes = R.string.habits_subtitle,
        selectedIcon = Icons.Rounded.CheckCircle,
        unselectedIcon = Icons.Outlined.CheckCircle,
        phaseBadgeRes = null,
    ),
    Mindset(
        route = "mindset",
        labelRes = R.string.nav_mindset,
        subtitleRes = R.string.mindset_subtitle,
        selectedIcon = Icons.Rounded.Psychology,
        unselectedIcon = Icons.Outlined.Psychology,
        phaseBadgeRes = null,
    ),
    Career(
        route = "career_devops",
        labelRes = R.string.nav_career,
        subtitleRes = R.string.career_subtitle,
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        phaseBadgeRes = null,
    ),
    DeepFocus(
        route = "deep_focus",
        labelRes = R.string.nav_deep_focus,
        subtitleRes = R.string.deep_focus_subtitle,
        selectedIcon = Icons.Rounded.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        phaseBadgeRes = null,
    ),
    Fitness(
        route = "fitness",
        labelRes = R.string.nav_fitness,
        subtitleRes = R.string.fitness_subtitle,
        selectedIcon = Icons.Rounded.DirectionsRun,
        unselectedIcon = Icons.Outlined.DirectionsRun,
        phaseBadgeRes = null,
    ),
    Sleep(
        route = "sleep",
        labelRes = R.string.nav_sleep,
        subtitleRes = R.string.sleep_subtitle,
        selectedIcon = Icons.Rounded.Bedtime,
        unselectedIcon = Icons.Outlined.Bedtime,
        phaseBadgeRes = null,
    ),
    Analytics(
        route = "analytics",
        labelRes = R.string.nav_analytics,
        subtitleRes = R.string.analytics_subtitle,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        phaseBadgeRes = null,
    ),
}
