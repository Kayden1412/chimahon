@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package eu.kanade.presentation.more.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val heatmapWeekdayLabels = listOf(
    DayOfWeek.MONDAY to KMR.strings.stats_weekday_monday,
    DayOfWeek.TUESDAY to KMR.strings.stats_weekday_tuesday,
    DayOfWeek.WEDNESDAY to KMR.strings.stats_weekday_wednesday,
    DayOfWeek.THURSDAY to KMR.strings.stats_weekday_thursday,
    DayOfWeek.FRIDAY to KMR.strings.stats_weekday_friday,
    DayOfWeek.SATURDAY to KMR.strings.stats_weekday_saturday,
    DayOfWeek.SUNDAY to KMR.strings.stats_weekday_sunday,
)

fun weekdayLabelResource(dayOfWeek: DayOfWeek) = when (dayOfWeek) {
    DayOfWeek.MONDAY -> KMR.strings.stats_weekday_monday
    DayOfWeek.TUESDAY -> KMR.strings.stats_weekday_tuesday
    DayOfWeek.WEDNESDAY -> KMR.strings.stats_weekday_wednesday
    DayOfWeek.THURSDAY -> KMR.strings.stats_weekday_thursday
    DayOfWeek.FRIDAY -> KMR.strings.stats_weekday_friday
    DayOfWeek.SATURDAY -> KMR.strings.stats_weekday_saturday
    DayOfWeek.SUNDAY -> KMR.strings.stats_weekday_sunday
}

@Composable
fun StatsHeatmapCard(
    analytics: StatsAnalyticsState,
    modifier: Modifier = Modifier,
) {
    var metric by remember(analytics.metric) { mutableStateOf(analytics.metric) }
    val heatmap = if (metric == StatsMetric.Time) analytics.heatmapTime else analytics.heatmapCharacters
    var selectedDay by remember { mutableStateOf<HeatmapDay?>(null) }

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
                Text(
                    text = stringResource(KMR.strings.stats_heatmap_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = metric == StatsMetric.Time,
                        onClick = { metric = StatsMetric.Time },
                        label = { Text(stringResource(KMR.strings.stats_heatmap_time)) },
                    )
                    FilterChip(
                        selected = metric == StatsMetric.Characters,
                        onClick = { metric = StatsMetric.Characters },
                        label = { Text(stringResource(KMR.strings.stats_heatmap_characters)) },
                    )
                }
            }

            HeatmapGrid(
                heatmap = heatmap,
                metric = metric,
                onDayClick = { selectedDay = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.stats_heatmap_less),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                val colors = heatmapLevelColors()
                colors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 1.5.dp)
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(color),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(KMR.strings.stats_heatmap_more),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    selectedDay?.let { day ->
        StatsDayDetailSheet(
            day = day,
            metric = metric,
            onDismiss = { selectedDay = null },
        )
    }
}

@Composable
private fun heatmapLevelColors(): List<Color> {
    val primary = MaterialTheme.colorScheme.primary
    return listOf(
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        primary.copy(alpha = 0.25f),
        primary.copy(alpha = 0.45f),
        primary.copy(alpha = 0.7f),
        primary,
    )
}

@Composable
private fun HeatmapGrid(
    heatmap: ActivityHeatmap,
    metric: StatsMetric,
    onDayClick: (HeatmapDay) -> Unit,
) {
    val weeks = remember(heatmap.startDate, heatmap.endDate) {
        val gridStart = heatmap.startDate.minusDays((heatmap.startDate.dayOfWeek.value - 1).toLong())
        val gridEnd = heatmap.endDate.plusDays((7 - heatmap.endDate.dayOfWeek.value).toLong())
        val result = mutableListOf<List<LocalDate?>>()
        var weekStart = gridStart
        while (!weekStart.isAfter(gridEnd)) {
            result += (0L..6L).map { offset ->
                val date = weekStart.plusDays(offset)
                if (date.isBefore(heatmap.startDate) || date.isAfter(heatmap.endDate)) null else date
            }
            weekStart = weekStart.plusWeeks(1)
        }
        result
    }
    val dayByDate = remember(heatmap.days) { heatmap.days.associateBy { it.date } }
    val colors = heatmapLevelColors()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val cellSize = 14.dp
    val cellSpacing = 3.dp
    val cellSizePx = with(density) { cellSize.toPx() }
    val cellSpacingPx = with(density) { cellSpacing.toPx() }
    val cornerRadiusPx = with(density) { 3.dp.toPx() }
    val gridWidth = cellSize * weeks.size.toFloat() + cellSpacing * (weeks.size - 1).coerceAtLeast(0).toFloat()
    val gridHeight = cellSize * 7f + cellSpacing * 6f
    LaunchedEffect(scrollState.maxValue) {
        if (scrollState.maxValue > 0) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            heatmapWeekdayLabels.forEach { (_, label) ->
                Box(
                    modifier = Modifier
                        .height(14.dp)
                        .width(24.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(label),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
        ) {
            Canvas(
                modifier = Modifier
                    .width(gridWidth)
                    .height(gridHeight)
                    .pointerInput(weeks, dayByDate, cellSizePx, cellSpacingPx) {
                        detectTapGestures { offset ->
                            val stride = cellSizePx + cellSpacingPx
                            val weekIndex = (offset.x / stride).toInt()
                            val dayIndex = (offset.y / stride).toInt()
                            if (weekIndex !in weeks.indices || dayIndex !in 0..6) return@detectTapGestures
                            if (offset.x - weekIndex * stride > cellSizePx) return@detectTapGestures
                            if (offset.y - dayIndex * stride > cellSizePx) return@detectTapGestures
                            val date = weeks[weekIndex].getOrNull(dayIndex) ?: return@detectTapGestures
                            val day = dayByDate[date] ?: return@detectTapGestures
                            onDayClick(day)
                        }
                    },
            ) {
                val stride = cellSizePx + cellSpacingPx
                weeks.forEachIndexed { weekIndex, week ->
                    val x = weekIndex * stride
                    week.forEachIndexed { dayIndex, date ->
                        if (date == null) return@forEachIndexed
                        val day = dayByDate[date]
                        val level = day?.level?.coerceIn(0, 4) ?: 0
                        val y = dayIndex * stride
                        drawRoundRect(
                            color = colors[level],
                            topLeft = Offset(x, y),
                            size = Size(cellSizePx, cellSizePx),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsDayDetailSheet(
    day: HeatmapDay,
    metric: StatsMetric,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    }
    val mediaManga = stringResource(KMR.strings.stats_media_manga)
    val mediaNovels = stringResource(KMR.strings.stats_media_novels)
    val mediaAnime = stringResource(KMR.strings.stats_media_anime)
    val charsUnit = stringResource(KMR.strings.stats_goal_characters_unit)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(
                    KMR.strings.stats_heatmap_day_title,
                    day.date.format(dateFormatter),
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DayTotalTile(
                    label = stringResource(KMR.strings.stats_heatmap_time),
                    value = formatStatsDuration(day.durationMs),
                    modifier = Modifier.weight(1f),
                )
                DayTotalTile(
                    label = stringResource(KMR.strings.stats_heatmap_characters),
                    value = "${formatStatsCount(day.characters)} $charsUnit",
                    modifier = Modifier.weight(1f),
                )
            }

            if (day.titles.isEmpty()) {
                Text(
                    text = stringResource(KMR.strings.stats_heatmap_no_activity),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                day.titles.forEach { title ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            val model = statsCoverModel(title.coverUrl)
                            if (model != null) {
                                AsyncImage(
                                    model = model,
                                    contentDescription = title.titleName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.titleName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when (title.mediaType) {
                                    StatsMediaType.Manga -> mediaManga
                                    StatsMediaType.Novels -> mediaNovels
                                    StatsMediaType.Anime -> mediaAnime
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val primaryValue = if (metric == StatsMetric.Time) {
                                formatStatsDuration(title.durationMs)
                            } else {
                                "${formatStatsCount(title.characters)} $charsUnit"
                            }
                            Text(
                                text = primaryValue,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val secondaryValue = if (metric == StatsMetric.Time) {
                                "${formatStatsCount(title.characters)} $charsUnit"
                            } else {
                                formatStatsDuration(title.durationMs)
                            }
                            Text(
                                text = secondaryValue,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTotalTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
