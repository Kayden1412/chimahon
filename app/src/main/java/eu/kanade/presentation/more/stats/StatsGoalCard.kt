package eu.kanade.presentation.more.stats

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.stats.StatsPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

@Composable
fun StatsGoalCard(
    analytics: StatsAnalyticsState,
    onUpdateGoal: (StatsMetric, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }
    val progress = analytics.goalProgress
    val metric = analytics.metric
    val preferences = analytics.preferences

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(KMR.strings.stats_goal_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = formatGoalTarget(metric, progress.target),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showDialog = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(KMR.strings.stats_goal_edit),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val current = when (metric) {
                    StatsMetric.Time -> formatGoalDuration(progress.todayDurationMs)
                    StatsMetric.Characters -> formatStatsCount(progress.todayCharacters)
                }
                Text(
                    text = stringResource(
                        KMR.strings.stats_goal_progress_value,
                        current,
                        formatGoalTarget(metric, progress.target),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = if (progress.goalMetToday) {
                        stringResource(KMR.strings.stats_goal_met)
                    } else {
                        stringResource(KMR.strings.stats_goal_in_progress, progress.percent.coerceAtLeast(0))
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (progress.goalMetToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Text(
                text = stringResource(KMR.strings.stats_goal_days_met, progress.goalMetDays),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StreakTile(
                    icon = Icons.Outlined.LocalFireDepartment,
                    label = stringResource(KMR.strings.stats_streak_current),
                    value = analytics.streaks.currentStreak,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                StreakTile(
                    icon = Icons.Outlined.Star,
                    label = stringResource(KMR.strings.stats_streak_best),
                    value = analytics.streaks.bestStreak,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }

    if (showDialog) {
        StatsGoalDialog(
            preferences = preferences,
            onDismiss = { showDialog = false },
            onSave = { newMetric, newTarget, rolloverHour ->
                onUpdateGoal(newMetric, newTarget, rolloverHour)
            },
        )
    }
}

@Composable
private fun StreakTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatStreakDays(value),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatsGoalDialog(
    preferences: StatsPreferencesSnapshot,
    onDismiss: () -> Unit,
    onSave: (StatsMetric, Int, Int) -> Unit,
) {
    var metric by remember { mutableStateOf(preferences.goalMetric) }
    var minutes by remember {
        mutableStateOf(StatsPreferences.normalizeMinutes(preferences.goalMinutes))
    }
    var characters by remember {
        mutableStateOf(StatsPreferences.normalizeCharacters(preferences.goalCharacters))
    }
    var rolloverHour by remember {
        mutableStateOf(StatsPreferences.normalizeRolloverHour(preferences.rolloverHour))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.stats_goal_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = metric == StatsMetric.Time,
                        onClick = { metric = StatsMetric.Time },
                        label = { Text(stringResource(KMR.strings.stats_goal_metric_time)) },
                    )
                    FilterChip(
                        selected = metric == StatsMetric.Characters,
                        onClick = { metric = StatsMetric.Characters },
                        label = { Text(stringResource(KMR.strings.stats_goal_metric_characters)) },
                    )
                }

                val isTime = metric == StatsMetric.Time
                val target = if (isTime) minutes else characters
                val minValue = if (isTime) StatsPreferences.MIN_GOAL_MINUTES else StatsPreferences.MIN_GOAL_CHARACTERS
                val maxValue = if (isTime) StatsPreferences.MAX_GOAL_MINUTES else StatsPreferences.MAX_GOAL_CHARACTERS
                val step = if (isTime) StatsPreferences.GOAL_MINUTES_STEP else StatsPreferences.GOAL_CHARACTERS_STEP

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (isTime) {
                                minutes = StatsPreferences.normalizeMinutes((minutes - step).coerceAtLeast(minValue))
                            } else {
                                characters = StatsPreferences.normalizeCharacters((characters - step).coerceAtLeast(minValue))
                            }
                        },
                        enabled = target > minValue,
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = stringResource(KMR.strings.stats_goal_decrease))
                    }
                    Text(
                        text = formatGoalTarget(metric, target),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (isTime) {
                                minutes = StatsPreferences.normalizeMinutes((minutes + step).coerceAtMost(maxValue))
                            } else {
                                characters = StatsPreferences.normalizeCharacters((characters + step).coerceAtMost(maxValue))
                            }
                        },
                        enabled = target < maxValue,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(KMR.strings.stats_goal_increase))
                    }
                }

                Slider(
                    value = target.toFloat(),
                    onValueChange = { raw ->
                        if (isTime) {
                            minutes = StatsPreferences.normalizeMinutes(raw.roundToInt())
                        } else {
                            characters = StatsPreferences.normalizeCharacters(raw.roundToInt())
                        }
                    },
                    valueRange = minValue.toFloat()..maxValue.toFloat(),
                    steps = (((maxValue - minValue) / step) - 1).coerceAtLeast(0),
                )

                Text(
                    text = stringResource(KMR.strings.stats_goal_rollover),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (StatsPreferences.MIN_ROLLOVER_HOUR..StatsPreferences.MAX_ROLLOVER_HOUR).forEach { hour ->
                        FilterChip(
                            selected = rolloverHour == hour,
                            onClick = { rolloverHour = hour },
                            label = {
                                Text(
                                    if (hour == 0) {
                                        stringResource(KMR.strings.stats_goal_rollover_midnight)
                                    } else {
                                        stringResource(KMR.strings.stats_goal_rollover_value, hour)
                                    },
                                )
                            },
                        )
                    }
                }
                Text(
                    text = stringResource(KMR.strings.stats_goal_rollover_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val target = if (metric == StatsMetric.Time) minutes else characters
                    onSave(metric, target, rolloverHour)
                    onDismiss()
                },
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}
