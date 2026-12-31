package eu.kanade.presentation.more.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StatsPeriodDeltaBadge(
    delta: PeriodDelta,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    if (!delta.visible) return
    val change = when (metric) {
        StatsMetric.Time -> delta.durationChangePercent
        StatsMetric.Characters -> delta.charactersChangePercent
    } ?: return
    val positive = change >= 0.0
    val tint = if (positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (positive) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = formatDeltaPercent(change),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
            Text(
                text = stringResource(KMR.strings.stats_delta_previous),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StatsActivityMixCard(
    mix: List<ActivityMixSlice>,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
    )
    val mediaTypes = listOf(StatsMediaType.Manga, StatsMediaType.Novels, StatsMediaType.Anime)
    val total = mix.sumOf { it.value }
    val charsUnit = stringResource(KMR.strings.stats_goal_characters_unit)

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(KMR.strings.stats_activity_mix_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (total > 0L) {
                    mix.filter { it.value > 0L }.forEach { slice ->
                        val index = mediaTypes.indexOf(slice.mediaType).coerceAtLeast(0)
                        Box(
                            modifier = Modifier
                                .weight(slice.value.toFloat())
                                .fillMaxHeight()
                                .background(colors[index % colors.size]),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                mix.forEach { slice ->
                    val index = mediaTypes.indexOf(slice.mediaType).coerceAtLeast(0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors[index % colors.size]),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (slice.mediaType) {
                                StatsMediaType.Manga -> stringResource(KMR.strings.stats_media_manga)
                                StatsMediaType.Novels -> stringResource(KMR.strings.stats_media_novels)
                                StatsMediaType.Anime -> stringResource(KMR.strings.stats_media_anime)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = when (metric) {
                                StatsMetric.Time -> formatStatsDuration(slice.durationMs)
                                StatsMetric.Characters -> "${formatStatsCount(slice.characters)} $charsUnit"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = String.format(Locale.getDefault(), "%.0f%%", slice.percent),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(48.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsWeekdayRhythmCard(
    rhythm: List<WeekdayRhythmPoint>,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    val values = rhythm.map { point ->
        when (metric) {
            StatsMetric.Time -> point.averageDurationMs
            StatsMetric.Characters -> point.averageCharacters
        }
    }
    val maxValue = values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val primary = MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(
                    text = stringResource(KMR.strings.stats_weekday_rhythm_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(KMR.strings.stats_weekday_rhythm_avg_day),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                rhythm.forEachIndexed { index, _ ->
                    val value = values.getOrElse(index) { 0.0 }
                    val fraction = (value / maxValue).toFloat().coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction.coerceAtLeast(0.04f))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(primary),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rhythm.forEach { point ->
                    Text(
                        text = stringResource(weekdayLabelResource(point.dayOfWeek)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun StatsReadingSpeedTrendCard(
    points: List<ReadingSpeedTrendPoint>,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.stats_speed_trend_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (points.isNotEmpty()) {
                    Text(
                        text = formatSpeed(points.last().charsPerHour),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (points.isEmpty()) {
                Text(
                    text = stringResource(KMR.strings.stats_speed_trend_no_data),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val primary = MaterialTheme.colorScheme.primary
                val maxValue = points.maxOf { it.charsPerHour }.coerceAtLeast(1.0)
                val minValue = points.minOf { it.charsPerHour }
                val topValue = maxValue.coerceAtLeast(minValue.coerceAtLeast(1.0))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                ) {
                    val width = size.width
                    val height = size.height
                    val verticalPadding = 8.dp.toPx()
                    fun xFor(index: Int): Float = if (points.size == 1) {
                        width / 2f
                    } else {
                        width * index.toFloat() / (points.size - 1).toFloat()
                    }
                    fun yFor(value: Double): Float {
                        val fraction = (value / topValue).toFloat().coerceIn(0f, 1f)
                        return height - verticalPadding - fraction * (height - verticalPadding * 2f)
                    }

                    if (points.size == 1) {
                        val point = points.first()
                        drawCircle(
                            color = primary,
                            radius = 5.dp.toPx(),
                            center = Offset(xFor(0), yFor(point.charsPerHour)),
                        )
                    } else {
                        val linePath = Path()
                        points.forEachIndexed { index, point ->
                            val x = xFor(index)
                            val y = yFor(point.charsPerHour)
                            if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                        }
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(xFor(points.lastIndex), height)
                            lineTo(xFor(0), height)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(primary.copy(alpha = 0.35f), primary.copy(alpha = 0f)),
                                startY = 0f,
                                endY = height,
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = primary,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                        points.forEachIndexed { index, point ->
                            drawCircle(
                                color = primary,
                                radius = 3.5.dp.toPx(),
                                center = Offset(xFor(index), yFor(point.charsPerHour)),
                            )
                        }
                    }
                }

                val wideLabels = points.first().bucketStart.year != points.last().bucketStart.year ||
                    points.last().bucketStart.toEpochDay() - points.first().bucketStart.toEpochDay() > 180
                val labels = buildList {
                    add(points.first().bucketStart)
                    if (points.size > 2) add(points[points.size / 2].bucketStart)
                    if (points.size > 1) add(points.last().bucketStart)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    labels.forEach { date ->
                        Text(
                            text = formatBucketLabel(date, wideLabels),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatBucketLabel(date: LocalDate, wide: Boolean): String {
    val pattern = if (wide) "MMM yy" else "MMM d"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

@Composable
fun StatsHighlightsCard(
    highlights: HighlightStats,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    val charsUnit = stringResource(KMR.strings.stats_goal_characters_unit)
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    }
    val busiestValue = highlights.busiestDay?.let { day ->
        day.date.format(dateFormatter)
    } ?: stringResource(KMR.strings.stats_highlight_none)
    val busiestSubtitle = highlights.busiestDay?.let { day ->
        when (metric) {
            StatsMetric.Time -> formatStatsDuration(day.durationMs)
            StatsMetric.Characters -> "${formatStatsCount(day.characters)} $charsUnit"
        }
    }
    val topTitleValue = highlights.topTitle?.titleName ?: stringResource(KMR.strings.stats_highlight_none)
    val topTitleSubtitle = highlights.topTitle?.let { title ->
        when (metric) {
            StatsMetric.Time -> formatStatsDuration(title.durationMs)
            StatsMetric.Characters -> "${formatStatsCount(title.characters)} $charsUnit"
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(KMR.strings.stats_highlights_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HighlightTile(
                    label = stringResource(KMR.strings.stats_highlight_busiest_day),
                    value = busiestValue,
                    subtitle = busiestSubtitle,
                    modifier = Modifier.weight(1f),
                )
                HighlightTile(
                    label = stringResource(KMR.strings.stats_highlight_longest_streak),
                    value = if (highlights.longestStreak > 0) {
                        formatStreakDays(highlights.longestStreak)
                    } else {
                        stringResource(KMR.strings.stats_highlight_none)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HighlightTile(
                    label = stringResource(KMR.strings.stats_highlight_top_title),
                    value = topTitleValue,
                    subtitle = topTitleSubtitle,
                    modifier = Modifier.weight(1f),
                )
                HighlightTile(
                    label = stringResource(KMR.strings.stats_highlight_active_days),
                    value = formatStatsCount(highlights.activeDays.toLong()),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HighlightTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.height(100.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
