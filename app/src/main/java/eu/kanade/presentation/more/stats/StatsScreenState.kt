package eu.kanade.presentation.more.stats

import androidx.compose.runtime.Immutable
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.presentation.more.stats.data.StatsType

import chimahon.anki.AnkiProfile

enum class StatsDateScale {
    Day, Week, Month, Year, AllTime
}

data class StatsAnalyticsState(
    val dailyRecords: List<DailyStatRecord>,
    val ankiRecords: List<DailyAnkiRecord>,
    val preferences: StatsPreferencesSnapshot,
    val metric: StatsMetric,
    val streaks: StreakStats,
    val goalProgress: GoalProgress,
    val periodDelta: PeriodDelta,
    val heatmapTime: ActivityHeatmap,
    val heatmapCharacters: ActivityHeatmap,
    val activityMix: List<ActivityMixSlice>,
    val weekdayRhythm: List<WeekdayRhythmPoint>,
    val readingSpeedTrend: List<ReadingSpeedTrendPoint>,
    val highlights: HighlightStats,
)

sealed interface StatsScreenState {
    @Immutable
    data object Loading : StatsScreenState

    @Immutable
    data class Success(
        val overview: StatsData.Overview,
        val titles: StatsData.Titles,
        val chapters: StatsData.Chapters,
        val trackers: StatsData.Trackers,
        val dateScale: StatsDateScale,
        val dateOffset: Int,
        val statsType: StatsType,
        val activeProfileId: String?,
        val profiles: List<AnkiProfile>,
        val analytics: StatsAnalyticsState,
    ) : StatsScreenState
}
