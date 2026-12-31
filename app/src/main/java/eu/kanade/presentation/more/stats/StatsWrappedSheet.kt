@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package eu.kanade.presentation.more.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StatsWrappedSheet(
    analytics: StatsAnalyticsState,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { LocalDate.now() }
    var range by remember { mutableStateOf(WrappedRange.Month) }
    var anchorDate by remember { mutableStateOf(today) }
    val pagerState = rememberPagerState { wrappedPageTitles.size }
    val summary = remember(
        range,
        anchorDate,
        analytics.dailyRecords,
        analytics.ankiRecords,
        analytics.metric,
    ) {
        buildWrappedSummary(
            records = analytics.dailyRecords,
            ankiRecords = analytics.ankiRecords,
            range = range,
            anchorDate = anchorDate,
            metric = analytics.metric,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.stats_wrapped_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(
                        KMR.strings.stats_wrapped_page_indicator,
                        pagerState.currentPage + 1,
                        wrappedPageTitles.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = range == WrappedRange.Month,
                    onClick = { range = WrappedRange.Month },
                    label = { Text(stringResource(KMR.strings.stats_wrapped_range_month)) },
                )
                FilterChip(
                    selected = range == WrappedRange.Year,
                    onClick = { range = WrappedRange.Year },
                    label = { Text(stringResource(KMR.strings.stats_wrapped_range_year)) },
                )
                FilterChip(
                    selected = range == WrappedRange.AllTime,
                    onClick = { range = WrappedRange.AllTime },
                    label = { Text(stringResource(KMR.strings.stats_wrapped_range_all_time)) },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val canStep = range != WrappedRange.AllTime
                val canStepForward = when (range) {
                    WrappedRange.Month -> anchorDate.withDayOfMonth(1).plusMonths(1) <= today.withDayOfMonth(1)
                    WrappedRange.Year -> anchorDate.year + 1 <= today.year
                    WrappedRange.AllTime -> false
                }
                IconButton(
                    onClick = {
                        anchorDate = when (range) {
                            WrappedRange.Month -> anchorDate.minusMonths(1)
                            WrappedRange.Year -> anchorDate.minusYears(1)
                            WrappedRange.AllTime -> anchorDate
                        }
                    },
                    enabled = canStep,
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(KMR.strings.stats_period_previous))
                }
                Text(
                    text = when (range) {
                        WrappedRange.Month -> anchorDate.format(
                            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()),
                        )
                        WrappedRange.Year -> anchorDate.year.toString()
                        WrappedRange.AllTime -> stringResource(KMR.strings.stats_wrapped_range_all_time)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        anchorDate = when (range) {
                            WrappedRange.Month -> anchorDate.plusMonths(1)
                            WrappedRange.Year -> anchorDate.plusYears(1)
                            WrappedRange.AllTime -> anchorDate
                        }
                    },
                    enabled = canStep && canStepForward,
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(KMR.strings.stats_period_next))
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                when (page) {
                    0 -> WrappedOverviewPage(summary)
                    1 -> WrappedStreaksPage(summary)
                    2 -> WrappedActivityMixPage(summary, analytics.metric)
                    3 -> WrappedTopTitlesPage(summary)
                    else -> WrappedHighlightsPage(summary, analytics.metric)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                wrappedPageTitles.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (index == pagerState.currentPage) 8.dp else 6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (index == pagerState.currentPage) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                },
                            ),
                    )
                }
            }

            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var sharing by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    if (sharing) return@Button
                    sharing = true
                    scope.launch {
                        runCatching {
                            shareWrappedSummary(context, summary)
                        }.onFailure {
                            context.toast(KMR.strings.stats_wrapped_share_error)
                        }
                        sharing = false
                    }
                },
                enabled = !sharing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(KMR.strings.stats_wrapped_share))
            }
        }
    }
}

private val wrappedPageTitles = listOf(
    KMR.strings.stats_wrapped_page_overview,
    KMR.strings.stats_wrapped_page_streaks,
    KMR.strings.stats_wrapped_page_mix,
    KMR.strings.stats_wrapped_page_top_titles,
    KMR.strings.stats_wrapped_page_highlights,
)

@Composable
private fun WrappedOverviewPage(summary: WrappedSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (summary.totalDurationMs == 0L && summary.totalCharacters == 0L && summary.activeDays == 0) {
            Text(
                text = stringResource(KMR.strings.stats_wrapped_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        WrappedStatTile(
            label = stringResource(KMR.strings.stats_wrapped_total_time),
            value = formatStatsDuration(summary.totalDurationMs),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_total_characters),
                value = formatStatsCount(summary.totalCharacters),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_active_days),
                value = formatStatsCount(summary.activeDays.toLong()),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_best_streak),
                value = if (summary.bestStreak > 0) formatStreakDays(summary.bestStreak) else "-",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_avg_speed),
                value = summary.averageReadingSpeed?.let { formatSpeed(it) } ?: "-",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        summary.ankiCardsAdded?.let { cards ->
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_anki_cards),
                value = formatStatsCount(cards),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WrappedStreaksPage(summary: WrappedSummary) {
    val weekday = summary.favoriteWeekday?.let { dayOfWeek ->
        stringResource(weekdayLabelResource(dayOfWeek))
    } ?: stringResource(KMR.strings.stats_highlight_none)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(KMR.strings.stats_wrapped_page_streaks),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_best_streak),
                value = if (summary.bestStreak > 0) formatStreakDays(summary.bestStreak) else "-",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_favorite_weekday),
                value = weekday,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_active_days),
                value = formatStatsCount(summary.activeDays.toLong()),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_highlight_busiest_day),
                value = summary.busiestDay?.date?.format(
                    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()),
                ) ?: "-",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        summary.busiestDay?.let { busiest ->
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_busiest_day),
                value = formatStatsDuration(busiest.durationMs),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WrappedActivityMixPage(
    summary: WrappedSummary,
    metric: StatsMetric,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatsActivityMixCard(
            mix = summary.activityMix,
            metric = metric,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WrappedTopTitlesPage(summary: WrappedSummary) {
    val charsUnit = stringResource(KMR.strings.stats_goal_characters_unit)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(KMR.strings.stats_wrapped_page_top_titles),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (summary.topTitles.isEmpty()) {
            Text(
                text = stringResource(KMR.strings.stats_wrapped_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            summary.topTitles.forEachIndexed { index, title ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(20.dp),
                    )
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
                                StatsMediaType.Manga -> stringResource(KMR.strings.stats_media_manga)
                                StatsMediaType.Novels -> stringResource(KMR.strings.stats_media_novels)
                                StatsMediaType.Anime -> stringResource(KMR.strings.stats_media_anime)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatStatsDuration(title.durationMs),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${formatStatsCount(title.characters)} $charsUnit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedHighlightsPage(
    summary: WrappedSummary,
    metric: StatsMetric,
) {
    val favoriteWeekday = summary.favoriteWeekday?.let { stringResource(weekdayLabelResource(it)) }
    val topTitle = summary.topTitles.firstOrNull()?.let { title ->
        HighlightTitle(
            titleId = title.titleId,
            titleName = title.titleName,
            mediaType = title.mediaType,
            durationMs = title.durationMs,
            characters = title.characters,
            value = title.value,
            coverUrl = title.coverUrl,
        )
    }
    val highlights = HighlightStats(
        busiestDay = summary.busiestDay,
        longestStreak = summary.bestStreak,
        topTitle = topTitle,
        activeDays = summary.activeDays,
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatsHighlightsCard(
            highlights = highlights,
            metric = metric,
            modifier = Modifier.fillMaxWidth(),
        )
        if (favoriteWeekday != null) {
            WrappedStatTile(
                label = stringResource(KMR.strings.stats_wrapped_favorite_weekday),
                value = favoriteWeekday,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WrappedStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
