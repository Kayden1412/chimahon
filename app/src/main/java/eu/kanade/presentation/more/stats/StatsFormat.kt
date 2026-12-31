package eu.kanade.presentation.more.stats

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.util.toDurationString
import eu.kanade.tachiyomi.util.lang.toCountString
import kotlin.time.Duration.Companion.milliseconds
import tachiyomi.core.common.i18n.stringResource as contextStringResource
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File
import java.util.Locale

fun formatStatsDurationText(context: Context, durationMs: Long): String {
    val totalMinutes = durationMs.coerceAtLeast(0L) / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> context.contextStringResource(
            KMR.strings.stats_duration_hours_minutes,
            hours,
            minutes,
        )
        hours > 0L -> context.contextStringResource(KMR.strings.stats_duration_hours, hours)
        else -> context.contextStringResource(KMR.strings.stats_duration_minutes, minutes)
    }
}

@Composable
fun formatStatsDuration(durationMs: Long): String =
    formatStatsDurationText(LocalContext.current, durationMs)

@Composable
fun formatGoalDuration(durationMs: Long): String {
    val safeDurationMs = durationMs.coerceAtLeast(0L)
    val seconds = (safeDurationMs / 1000L) % 60L
    return if (safeDurationMs < 10 * 60_000L && seconds > 0L) {
        val fallback = formatStatsDuration(safeDurationMs)
        safeDurationMs.milliseconds.toDurationString(LocalContext.current, fallback)
    } else {
        formatStatsDuration(safeDurationMs)
    }
}

@Composable
fun formatStatsCount(value: Long): String = String.format(Locale.getDefault(), "%,d", value)

fun formatGoalTargetText(context: Context, metric: StatsMetric, target: Int): String = when (metric) {
    StatsMetric.Time -> context.contextStringResource(KMR.strings.stats_goal_target_minutes, target)
    StatsMetric.Characters -> context.contextStringResource(
        KMR.strings.stats_goal_target_characters,
        target.toLong().toCountString(),
    )
}

@Composable
fun formatGoalTarget(metric: StatsMetric, target: Int): String = when (metric) {
    StatsMetric.Time -> stringResource(KMR.strings.stats_goal_target_minutes, target)
    StatsMetric.Characters -> stringResource(
        KMR.strings.stats_goal_target_characters,
        target.toLong().toCountString(),
    )
}

fun formatSpeedValue(charsPerHour: Double): String {
    if (!charsPerHour.isFinite() || charsPerHour <= 0.0) return "0"
    return if (charsPerHour >= 100.0) {
        String.format(Locale.getDefault(), "%,.0f", charsPerHour)
    } else {
        String.format(Locale.getDefault(), "%.1f", charsPerHour)
    }
}

fun formatSpeedText(context: Context, charsPerHour: Double): String =
    context.contextStringResource(KMR.strings.stats_chars_per_hour_value, formatSpeedValue(charsPerHour))

@Composable
fun formatSpeed(charsPerHour: Double): String =
    stringResource(KMR.strings.stats_chars_per_hour_value, formatSpeedValue(charsPerHour))

@Composable
fun formatStreakDays(days: Int): String {
    return if (days == 1) {
        stringResource(KMR.strings.stats_streak_day, days)
    } else {
        stringResource(KMR.strings.stats_streak_days, days)
    }
}

fun formatDeltaPercent(value: Double): String =
    String.format(Locale.getDefault(), "%+.1f%%", value)

fun statsCoverModel(coverUrl: String?): Any? {
    if (coverUrl.isNullOrBlank()) return null
    return if (coverUrl.startsWith("http://") || coverUrl.startsWith("https://")) {
        coverUrl
    } else {
        val file = File(coverUrl)
        if (file.exists()) file else coverUrl
    }
}
