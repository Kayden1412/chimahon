package eu.kanade.presentation.more.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil

enum class StatsMetric {
    Time,
    Characters,
}

enum class StatsMediaType {
    Manga,
    Novels,
    Anime,
}

data class DailyStatRecord(
    val dateKey: String,
    val mediaType: StatsMediaType,
    val titleId: String,
    val titleName: String,
    val durationMs: Long,
    val characters: Int,
    val coverUrl: String? = null,
)

data class DailyAnkiRecord(
    val dateKey: String,
    val cards: Int,
)

data class DailyGoalSettings(
    val metric: StatsMetric = StatsMetric.Time,
    val target: Int = 30,
    val rolloverHour: Int = 0,
)

data class StatsPreferencesSnapshot(
    val goalMetric: StatsMetric = StatsMetric.Time,
    val goalMinutes: Int = 30,
    val goalCharacters: Int = 10_000,
    val rolloverHour: Int = 0,
) {
    fun targetFor(metric: StatsMetric): Int = when (metric) {
        StatsMetric.Time -> goalMinutes
        StatsMetric.Characters -> goalCharacters
    }

    fun goalSettings(): DailyGoalSettings = DailyGoalSettings(
        metric = goalMetric,
        target = targetFor(goalMetric),
        rolloverHour = rolloverHour.coerceIn(0, 5),
    )
}

data class StreakStats(
    val currentStreak: Int,
    val bestStreak: Int,
)

data class GoalProgress(
    val metric: StatsMetric,
    val todayValue: Long,
    val target: Int,
    val progress: Float,
    val percent: Int,
    val goalMetToday: Boolean,
    val goalMetDays: Int,
    val todayDurationMs: Long,
    val todayCharacters: Long,
)

data class PeriodDelta(
    val currentDurationMs: Long,
    val previousDurationMs: Long,
    val currentCharacters: Long,
    val previousCharacters: Long,
    val durationChangePercent: Double?,
    val charactersChangePercent: Double?,
    val visible: Boolean,
)

data class DayTitleBreakdown(
    val titleId: String,
    val titleName: String,
    val mediaType: StatsMediaType,
    val durationMs: Long,
    val characters: Long,
    val coverUrl: String?,
)

data class HeatmapDay(
    val date: LocalDate,
    val dateKey: String,
    val durationMs: Long,
    val characters: Long,
    val value: Long,
    val level: Int,
    val titles: List<DayTitleBreakdown>,
)

data class ActivityHeatmap(
    val days: List<HeatmapDay>,
    val metric: StatsMetric,
    val maxValue: Long,
    val startDate: LocalDate,
    val endDate: LocalDate,
) {
    fun dayFor(date: LocalDate): HeatmapDay? = days.firstOrNull { it.date == date }
}

data class ActivityMixSlice(
    val mediaType: StatsMediaType,
    val durationMs: Long,
    val characters: Long,
    val value: Long,
    val percent: Double,
)

data class WeekdayRhythmPoint(
    val dayOfWeek: DayOfWeek,
    val activeDays: Int,
    val totalDurationMs: Long,
    val totalCharacters: Long,
    val averageDurationMs: Double,
    val averageCharacters: Double,
)

enum class SpeedTrendBucket {
    Day,
    Week,
    Month,
    Year,
}

data class ReadingSpeedTrendPoint(
    val bucketStart: LocalDate,
    val bucketEnd: LocalDate,
    val durationMs: Long,
    val characters: Long,
    val charsPerHour: Double,
)

data class HighlightDay(
    val date: LocalDate,
    val dateKey: String,
    val durationMs: Long,
    val characters: Long,
    val value: Long,
)

data class HighlightTitle(
    val titleId: String,
    val titleName: String,
    val mediaType: StatsMediaType,
    val durationMs: Long,
    val characters: Long,
    val value: Long,
    val coverUrl: String?,
)

data class HighlightStats(
    val busiestDay: HighlightDay?,
    val longestStreak: Int,
    val topTitle: HighlightTitle?,
    val activeDays: Int,
)

enum class WrappedRange {
    Month,
    Year,
    AllTime,
}

data class WrappedTopTitle(
    val titleId: String,
    val titleName: String,
    val mediaType: StatsMediaType,
    val durationMs: Long,
    val characters: Long,
    val value: Long,
    val coverUrl: String?,
)

data class WrappedSummary(
    val range: WrappedRange,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalDurationMs: Long,
    val totalCharacters: Long,
    val activeDays: Int,
    val bestStreak: Int,
    val busiestDay: HighlightDay?,
    val favoriteWeekday: DayOfWeek?,
    val activityMix: List<ActivityMixSlice>,
    val topTitles: List<WrappedTopTitle>,
    val averageReadingSpeed: Double?,
    val ankiCardsAdded: Long?,
)

data class StatsExportRow(
    val dateKey: String,
    val mediaType: String,
    val title: String,
    val durationSeconds: Long,
    val characters: Long,
)

fun parseStatsDateKey(dateKey: String): LocalDate? = try {
    LocalDate.parse(dateKey)
} catch (_: Exception) {
    null
}

private class StatsDateKeyCache {
    private val cache = HashMap<String, LocalDate?>()

    fun parse(dateKey: String): LocalDate? {
        if (cache.containsKey(dateKey)) return cache[dateKey]
        val parsed = parseStatsDateKey(dateKey)
        cache[dateKey] = parsed
        return parsed
    }
}

private class SpeedBucketTotals {
    var durationMs: Long = 0L
    var characters: Long = 0L
}

fun logicalToday(now: LocalDateTime, rolloverHour: Int): LocalDate {
    val rollover = rolloverHour.coerceIn(0, 23)
    return if (now.hour < rollover) {
        now.toLocalDate().minusDays(1)
    } else {
        now.toLocalDate()
    }
}

fun resolveStatsDateRange(
    scale: StatsDateScale,
    offset: Int,
    today: LocalDate,
): Pair<LocalDate, LocalDate> = when (scale) {
    StatsDateScale.Day -> {
        val date = today.plusDays(offset.toLong())
        date to date
    }
    StatsDateScale.Week -> {
        val start = today.plusWeeks(offset.toLong()).with(DayOfWeek.MONDAY)
        start to start.plusDays(6)
    }
    StatsDateScale.Month -> {
        val start = today.plusMonths(offset.toLong()).withDayOfMonth(1)
        start to start.plusMonths(1).minusDays(1)
    }
    StatsDateScale.Year -> {
        val start = today.plusYears(offset.toLong()).withDayOfYear(1)
        start to start.plusYears(1).minusDays(1)
    }
    StatsDateScale.AllTime -> LocalDate.of(2000, 1, 1) to today
}

fun previousStatsDateRange(
    scale: StatsDateScale,
    offset: Int,
    today: LocalDate,
): Pair<LocalDate, LocalDate>? = when (scale) {
    StatsDateScale.AllTime -> null
    StatsDateScale.Day -> {
        val date = today.plusDays(offset.toLong()).minusDays(1)
        date to date
    }
    StatsDateScale.Week -> {
        val start = today.plusWeeks(offset.toLong()).with(DayOfWeek.MONDAY).minusWeeks(1)
        start to start.plusDays(6)
    }
    StatsDateScale.Month -> {
        val start = today.plusMonths(offset.toLong()).withDayOfMonth(1).minusMonths(1)
        start to start.plusMonths(1).minusDays(1)
    }
    StatsDateScale.Year -> {
        val start = today.plusYears(offset.toLong()).withDayOfYear(1).minusYears(1)
        start to start.plusYears(1).minusDays(1)
    }
}

private fun DailyStatRecord.hasActivity(): Boolean = durationMs > 0L || characters > 0

private fun dailyValue(durationMs: Long, characters: Long, metric: StatsMetric): Long = when (metric) {
    StatsMetric.Time -> durationMs
    StatsMetric.Characters -> characters
}

private fun activeDates(
    records: List<DailyStatRecord>,
    dateCache: StatsDateKeyCache = StatsDateKeyCache(),
): Set<LocalDate> = records
    .asSequence()
    .filter { it.hasActivity() }
    .mapNotNull { dateCache.parse(it.dateKey) }
    .toSet()

fun computeStreaks(
    records: List<DailyStatRecord>,
    today: LocalDate,
): StreakStats = computeStreaks(records, today, StatsDateKeyCache())

private fun computeStreaks(
    records: List<DailyStatRecord>,
    today: LocalDate,
    dateCache: StatsDateKeyCache,
): StreakStats {
    val days = activeDates(records, dateCache)
    if (days.isEmpty()) return StreakStats(0, 0)

    var current = 0
    var cursor = when {
        today in days -> today
        today.minusDays(1) in days -> today.minusDays(1)
        else -> null
    }
    while (cursor != null && cursor in days) {
        current++
        cursor = cursor.minusDays(1)
    }

    return StreakStats(currentStreak = current, bestStreak = computeBestStreak(days))
}

private fun computeBestStreak(days: Set<LocalDate>): Int {
    if (days.isEmpty()) return 0
    val sorted = days.sorted()
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in sorted) {
        run = if (previous != null && ChronoUnit.DAYS.between(previous, day) == 1L) run + 1 else 1
        if (run > best) best = run
        previous = day
    }
    return best
}

fun computeStreaks(
    records: List<DailyStatRecord>,
    now: LocalDateTime,
    rolloverHour: Int = 0,
): StreakStats = computeStreaks(records, logicalToday(now, rolloverHour))

fun computeGoalProgress(
    allRecords: List<DailyStatRecord>,
    periodRecords: List<DailyStatRecord>,
    now: LocalDateTime,
    rolloverHour: Int,
    metric: StatsMetric,
    target: Int,
): GoalProgress {
    val safeTarget = target.coerceAtLeast(1)
    val todayKey = logicalToday(now, rolloverHour).toString()
    val todayRecords = allRecords.filter { it.dateKey == todayKey }
    val todayDurationMs = todayRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
    val todayCharacters = todayRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
    val todayValue = when (metric) {
        StatsMetric.Time -> todayDurationMs / 60_000L
        StatsMetric.Characters -> todayCharacters
    }
    val rawProgress = when (metric) {
        StatsMetric.Time -> todayDurationMs.toDouble() / (safeTarget * 60_000.0)
        StatsMetric.Characters -> todayCharacters.toDouble() / safeTarget.toDouble()
    }
    val goalMetToday = rawProgress >= 1.0

    val dateCache = StatsDateKeyCache()
    val goalMetDays = periodRecords
        .groupBy { it.dateKey }
        .count { (dateKey, dayRecords) ->
            if (dateCache.parse(dateKey) == null) return@count false
            val value = when (metric) {
                StatsMetric.Time -> dayRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
                StatsMetric.Characters -> dayRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
            }
            val threshold = when (metric) {
                StatsMetric.Time -> safeTarget * 60_000L
                StatsMetric.Characters -> safeTarget.toLong()
            }
            value >= threshold
        }

    return GoalProgress(
        metric = metric,
        todayValue = todayValue,
        target = safeTarget,
        progress = rawProgress.toFloat().coerceAtLeast(0f),
        percent = (rawProgress * 100.0).toInt().coerceAtLeast(0),
        goalMetToday = goalMetToday,
        goalMetDays = goalMetDays,
        todayDurationMs = todayDurationMs,
        todayCharacters = todayCharacters,
    )
}

fun computePeriodDelta(
    currentRecords: List<DailyStatRecord>,
    previousRecords: List<DailyStatRecord>,
    scale: StatsDateScale,
): PeriodDelta {
    val currentDuration = currentRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
    val previousDuration = previousRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
    val currentCharacters = currentRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
    val previousCharacters = previousRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
    return PeriodDelta(
        currentDurationMs = currentDuration,
        previousDurationMs = previousDuration,
        currentCharacters = currentCharacters,
        previousCharacters = previousCharacters,
        durationChangePercent = if (previousDuration > 0L) {
            ((currentDuration - previousDuration).toDouble() / previousDuration.toDouble()) * 100.0
        } else {
            null
        },
        charactersChangePercent = if (previousCharacters > 0L) {
            ((currentCharacters - previousCharacters).toDouble() / previousCharacters.toDouble()) * 100.0
        } else {
            null
        },
        visible = scale != StatsDateScale.AllTime && (previousDuration > 0L || previousCharacters > 0L),
    )
}

fun buildActivityHeatmap(
    records: List<DailyStatRecord>,
    startDate: LocalDate,
    endDate: LocalDate,
    metric: StatsMetric,
): ActivityHeatmap {
    val safeEnd = if (endDate.isBefore(startDate)) startDate else endDate
    val startKey = startDate.toString()
    val endKey = safeEnd.toString()
    val recordsByDate = records
        .filter { it.dateKey in startKey..endKey }
        .groupBy { it.dateKey }

    val days = mutableListOf<HeatmapDay>()
    var date = startDate
    while (!date.isAfter(safeEnd)) {
        val dateKey = date.toString()
        val dayRecords = recordsByDate[dateKey].orEmpty()
        val durationMs = dayRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
        val characters = dayRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
        val value = dailyValue(durationMs, characters, metric)
        val titles = dayRecords
            .groupBy { Triple(it.mediaType, it.titleId, it.titleName) }
            .map { (key, rows) ->
                DayTitleBreakdown(
                    titleId = key.second,
                    titleName = key.third,
                    mediaType = key.first,
                    durationMs = rows.sumOf { it.durationMs.coerceAtLeast(0L) },
                    characters = rows.sumOf { it.characters.coerceAtLeast(0).toLong() },
                    coverUrl = rows.firstNotNullOfOrNull { it.coverUrl },
                )
            }
            .sortedWith(
                compareByDescending<DayTitleBreakdown> {
                    dailyValue(it.durationMs, it.characters, metric)
                }.thenByDescending { it.durationMs }.thenBy { it.titleName },
            )
        days += HeatmapDay(
            date = date,
            dateKey = dateKey,
            durationMs = durationMs,
            characters = characters,
            value = value,
            level = 0,
            titles = titles,
        )
        date = date.plusDays(1)
    }

    val maxValue = days.maxOfOrNull { it.value } ?: 0L
    val scaledDays = if (maxValue <= 0L) {
        days
    } else {
        days.map { day ->
            val level = if (day.value <= 0L) {
                0
            } else {
                ceil(day.value.toDouble() / maxValue.toDouble() * 4.0).toInt().coerceIn(1, 4)
            }
            day.copy(level = level)
        }
    }

    return ActivityHeatmap(
        days = scaledDays,
        metric = metric,
        maxValue = maxValue,
        startDate = startDate,
        endDate = safeEnd,
    )
}

fun computeActivityMix(
    records: List<DailyStatRecord>,
    metric: StatsMetric,
): List<ActivityMixSlice> {
    val mediaOrder = listOf(StatsMediaType.Manga, StatsMediaType.Novels, StatsMediaType.Anime)
    val raw = mediaOrder.map { media ->
        val mediaRecords = records.filter { it.mediaType == media }
        val duration = mediaRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
        val characters = mediaRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
        ActivityMixSlice(
            mediaType = media,
            durationMs = duration,
            characters = characters,
            value = dailyValue(duration, characters, metric),
            percent = 0.0,
        )
    }
    val total = raw.sumOf { it.value }
    return raw.map { slice ->
        slice.copy(
            percent = if (total > 0L) slice.value.toDouble() / total.toDouble() * 100.0 else 0.0,
        )
    }
}

fun computeWeekdayRhythm(records: List<DailyStatRecord>): List<WeekdayRhythmPoint> {
    val dateCache = StatsDateKeyCache()
    val byDate = records
        .asSequence()
        .mapNotNull { record ->
            val date = dateCache.parse(record.dateKey) ?: return@mapNotNull null
            if (!record.hasActivity()) return@mapNotNull null
            date to record
        }
        .groupBy({ it.first }, { it.second })

    val weekdays = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY,
    )
    return weekdays.map { weekday ->
        val dayTotals = byDate
            .filterKeys { it.dayOfWeek == weekday }
            .mapValues { (_, rows) ->
                val duration = rows.sumOf { it.durationMs.coerceAtLeast(0L) }
                val characters = rows.sumOf { it.characters.coerceAtLeast(0).toLong() }
                duration to characters
            }
            .values
        val activeDays = dayTotals.size
        val totalDuration = dayTotals.sumOf { it.first }
        val totalCharacters = dayTotals.sumOf { it.second }
        WeekdayRhythmPoint(
            dayOfWeek = weekday,
            activeDays = activeDays,
            totalDurationMs = totalDuration,
            totalCharacters = totalCharacters,
            averageDurationMs = if (activeDays > 0) totalDuration.toDouble() / activeDays else 0.0,
            averageCharacters = if (activeDays > 0) totalCharacters.toDouble() / activeDays else 0.0,
        )
    }
}

fun speedTrendBucketForScale(scale: StatsDateScale): SpeedTrendBucket = when (scale) {
    StatsDateScale.Day, StatsDateScale.Week, StatsDateScale.Month -> SpeedTrendBucket.Day
    StatsDateScale.Year -> SpeedTrendBucket.Month
    StatsDateScale.AllTime -> SpeedTrendBucket.Year
}

fun computeReadingSpeedTrend(
    records: List<DailyStatRecord>,
    startDate: LocalDate,
    endDate: LocalDate,
    bucket: SpeedTrendBucket,
): List<ReadingSpeedTrendPoint> {
    if (endDate.isBefore(startDate)) return emptyList()
    val startKey = startDate.toString()
    val endKey = endDate.toString()
    val readingRecords = records.filter {
        it.mediaType != StatsMediaType.Anime && it.durationMs > 0L && it.characters > 0 && it.dateKey in startKey..endKey
    }
    if (readingRecords.isEmpty()) return emptyList()

    val dateCache = StatsDateKeyCache()
    val totalsByBucket = HashMap<Any, SpeedBucketTotals>()
    readingRecords.forEach { record ->
        val date = dateCache.parse(record.dateKey) ?: return@forEach
        val bucketKey: Any = when (bucket) {
            SpeedTrendBucket.Day -> date
            SpeedTrendBucket.Week -> date.with(DayOfWeek.MONDAY)
            SpeedTrendBucket.Month -> YearMonth.from(date)
            SpeedTrendBucket.Year -> date.year
        }
        val totals = totalsByBucket.getOrPut(bucketKey) { SpeedBucketTotals() }
        totals.durationMs += record.durationMs.coerceAtLeast(0L)
        totals.characters += record.characters.coerceAtLeast(0).toLong()
    }
    if (totalsByBucket.isEmpty()) return emptyList()

    val points = mutableListOf<ReadingSpeedTrendPoint>()
    fun addPoint(bucketStart: LocalDate, bucketEnd: LocalDate, bucketKey: Any) {
        val totals = totalsByBucket[bucketKey] ?: return
        val duration = totals.durationMs
        if (duration <= 0L) return
        val characters = totals.characters
        points += ReadingSpeedTrendPoint(
            bucketStart = bucketStart,
            bucketEnd = bucketEnd,
            durationMs = duration,
            characters = characters,
            charsPerHour = characters.toDouble() / (duration.toDouble() / 3_600_000.0),
        )
    }

    when (bucket) {
        SpeedTrendBucket.Day -> {
            var date = startDate
            while (!date.isAfter(endDate)) {
                addPoint(date, date, date)
                date = date.plusDays(1)
            }
        }
        SpeedTrendBucket.Week -> {
            var weekStart = startDate.with(DayOfWeek.MONDAY)
            while (!weekStart.isAfter(endDate)) {
                val weekEnd = weekStart.plusDays(6)
                addPoint(weekStart, weekEnd, weekStart)
                weekStart = weekStart.plusWeeks(1)
            }
        }
        SpeedTrendBucket.Month -> {
            var month = YearMonth.from(startDate)
            val endMonth = YearMonth.from(endDate)
            while (!month.isAfter(endMonth)) {
                val monthStart = month.atDay(1)
                addPoint(monthStart, month.atEndOfMonth(), month)
                month = month.plusMonths(1)
            }
        }
        SpeedTrendBucket.Year -> {
            var year = startDate.year
            while (year <= endDate.year) {
                addPoint(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), year)
                year++
            }
        }
    }

    return points
}

fun computeHighlights(
    periodRecords: List<DailyStatRecord>,
    allRecords: List<DailyStatRecord>,
    today: LocalDate,
    metric: StatsMetric,
    precomputedBestStreak: Int? = null,
): HighlightStats {
    val dateCache = StatsDateKeyCache()
    val busiestDay = periodRecords
        .mapNotNull { record ->
            val date = dateCache.parse(record.dateKey) ?: return@mapNotNull null
            record to date
        }
        .groupBy { it.second }
        .map { (date, rows) ->
            val duration = rows.sumOf { it.first.durationMs.coerceAtLeast(0L) }
            val characters = rows.sumOf { it.first.characters.coerceAtLeast(0).toLong() }
            HighlightDay(
                date = date,
                dateKey = date.toString(),
                durationMs = duration,
                characters = characters,
                value = dailyValue(duration, characters, metric),
            )
        }
        .filter { it.value > 0L }
        .maxWithOrNull(compareBy<HighlightDay> { it.value }.thenBy { it.date })

    val topTitle = periodRecords
        .groupBy { Triple(it.mediaType, it.titleId, it.titleName) }
        .map { (key, rows) ->
            val duration = rows.sumOf { it.durationMs.coerceAtLeast(0L) }
            val characters = rows.sumOf { it.characters.coerceAtLeast(0).toLong() }
            HighlightTitle(
                titleId = key.second,
                titleName = key.third,
                mediaType = key.first,
                durationMs = duration,
                characters = characters,
                value = dailyValue(duration, characters, metric),
                coverUrl = rows.firstNotNullOfOrNull { it.coverUrl },
            )
        }
        .filter { it.value > 0L }
        .maxWithOrNull(compareBy<HighlightTitle> { it.value }.thenByDescending { it.durationMs })

    val activeDays = activeDates(periodRecords, dateCache).size
    val longestStreak = precomputedBestStreak
        ?: computeStreaks(allRecords.ifEmpty { periodRecords }, today, dateCache).bestStreak

    return HighlightStats(
        busiestDay = busiestDay,
        longestStreak = longestStreak,
        topTitle = topTitle,
        activeDays = activeDays,
    )
}

fun buildWrappedSummary(
    records: List<DailyStatRecord>,
    ankiRecords: List<DailyAnkiRecord> = emptyList(),
    range: WrappedRange,
    anchorDate: LocalDate,
    metric: StatsMetric = StatsMetric.Time,
    topTitleCount: Int = 5,
): WrappedSummary {
    val dateCache = StatsDateKeyCache()
    val allRecordDates = records.mapNotNull { dateCache.parse(it.dateKey) } +
        ankiRecords.mapNotNull { dateCache.parse(it.dateKey) }
    val startDate = when (range) {
        WrappedRange.Month -> YearMonth.from(anchorDate).atDay(1)
        WrappedRange.Year -> LocalDate.of(anchorDate.year, 1, 1)
        WrappedRange.AllTime -> allRecordDates.minOrNull() ?: LocalDate.of(2000, 1, 1)
    }
    val endDate = when (range) {
        WrappedRange.Month -> YearMonth.from(anchorDate).atEndOfMonth()
        WrappedRange.Year -> LocalDate.of(anchorDate.year, 12, 31)
        WrappedRange.AllTime -> allRecordDates.maxOrNull() ?: anchorDate
    }
    val startKey = startDate.toString()
    val endKey = endDate.toString()
    val rangeRecords = if (range == WrappedRange.AllTime) {
        records
    } else {
        records.filter { it.dateKey in startKey..endKey }
    }
    val rangeAnki = if (range == WrappedRange.AllTime) {
        ankiRecords
    } else {
        ankiRecords.filter { it.dateKey in startKey..endKey }
    }

    val totalDuration = rangeRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
    val totalCharacters = rangeRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
    val activeDays = activeDates(rangeRecords, dateCache).size
    val highlights = computeHighlights(rangeRecords, rangeRecords, anchorDate, metric)
    val weekdayRhythm = computeWeekdayRhythm(rangeRecords)
    val favoriteWeekday = weekdayRhythm
        .filter { if (metric == StatsMetric.Time) it.totalDurationMs > 0 else it.totalCharacters > 0 }
        .maxWithOrNull(
            compareBy<WeekdayRhythmPoint> {
                if (metric == StatsMetric.Time) it.totalDurationMs else it.totalCharacters
            }.thenBy { it.dayOfWeek.value },
        )
        ?.dayOfWeek

    val topTitles = rangeRecords
        .groupBy { Triple(it.mediaType, it.titleId, it.titleName) }
        .map { (key, rows) ->
            val duration = rows.sumOf { it.durationMs.coerceAtLeast(0L) }
            val characters = rows.sumOf { it.characters.coerceAtLeast(0).toLong() }
            WrappedTopTitle(
                titleId = key.second,
                titleName = key.third,
                mediaType = key.first,
                durationMs = duration,
                characters = characters,
                value = dailyValue(duration, characters, metric),
                coverUrl = rows.firstNotNullOfOrNull { it.coverUrl },
            )
        }
        .sortedWith(
            compareByDescending<WrappedTopTitle> { it.value }
                .thenByDescending { it.durationMs }
                .thenBy { it.titleName },
        )
        .take(topTitleCount)

    val readingRecords = rangeRecords.filter {
        it.mediaType != StatsMediaType.Anime && it.durationMs > 0L && it.characters > 0
    }
    val readingDuration = readingRecords.sumOf { it.durationMs.coerceAtLeast(0L) }
    val readingCharacters = readingRecords.sumOf { it.characters.coerceAtLeast(0).toLong() }
    val averageSpeed = if (readingDuration > 0L && readingCharacters > 0L) {
        readingCharacters.toDouble() / (readingDuration.toDouble() / 3_600_000.0)
    } else {
        null
    }

    return WrappedSummary(
        range = range,
        startDate = startDate,
        endDate = endDate,
        totalDurationMs = totalDuration,
        totalCharacters = totalCharacters,
        activeDays = activeDays,
        bestStreak = highlights.longestStreak,
        busiestDay = highlights.busiestDay,
        favoriteWeekday = favoriteWeekday,
        activityMix = computeActivityMix(rangeRecords, metric),
        topTitles = topTitles,
        averageReadingSpeed = averageSpeed,
        ankiCardsAdded = if (rangeAnki.isNotEmpty()) rangeAnki.sumOf { it.cards.coerceAtLeast(0).toLong() } else null,
    )
}

fun aggregateStatsExportRows(records: List<DailyStatRecord>): List<StatsExportRow> = records
    .groupBy { Triple(it.dateKey, it.mediaType, it.titleId) }
    .map { (key, rows) ->
        StatsExportRow(
            dateKey = key.first,
            mediaType = when (key.second) {
                StatsMediaType.Manga -> "Manga"
                StatsMediaType.Novels -> "Novels"
                StatsMediaType.Anime -> "Anime"
            },
            title = rows.first().titleName,
            durationSeconds = rows.sumOf { it.durationMs.coerceAtLeast(0L) } / 1000L,
            characters = rows.sumOf { it.characters.coerceAtLeast(0).toLong() },
        )
    }
    .sortedWith(compareBy<StatsExportRow> { it.dateKey }.thenBy { it.mediaType }.thenBy { it.title })

private fun csvEscape(value: String): String {
    val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    val escaped = value.replace("\"", "\"\"")
    return if (needsQuotes) "\"$escaped\"" else escaped
}

fun formatStatsCsv(records: List<DailyStatRecord>): String {
    val builder = StringBuilder()
    builder.append("dateKey,mediaType,title,durationSeconds,characters\n")
    aggregateStatsExportRows(records).forEach { row ->
        builder.append(csvEscape(row.dateKey)).append(',')
        builder.append(csvEscape(row.mediaType)).append(',')
        builder.append(csvEscape(row.title)).append(',')
        builder.append(row.durationSeconds).append(',')
        builder.append(row.characters).append('\n')
    }
    return builder.toString()
}

private fun jsonEscape(value: String): String {
    val builder = StringBuilder(value.length + 8)
    for (ch in value) {
        when (ch) {
            '"' -> builder.append("\\\"")
            '\\' -> builder.append("\\\\")
            '\n' -> builder.append("\\n")
            '\r' -> builder.append("\\r")
            '\t' -> builder.append("\\t")
            else -> {
                if (ch.code < 0x20) {
                    builder.append(String.format(Locale.ROOT, "\\u%04x", ch.code))
                } else {
                    builder.append(ch)
                }
            }
        }
    }
    return builder.toString()
}

fun formatStatsJson(records: List<DailyStatRecord>): String {
    val rows = aggregateStatsExportRows(records)
    if (rows.isEmpty()) return "[]\n"
    return buildString {
        append("[\n")
        rows.forEachIndexed { index, row ->
            append("  {\n")
            append("    \"dateKey\": \"").append(jsonEscape(row.dateKey)).append("\",\n")
            append("    \"mediaType\": \"").append(jsonEscape(row.mediaType)).append("\",\n")
            append("    \"title\": \"").append(jsonEscape(row.title)).append("\",\n")
            append("    \"durationSeconds\": ").append(row.durationSeconds).append(",\n")
            append("    \"characters\": ").append(row.characters).append('\n')
            append("  }")
            if (index != rows.lastIndex) append(',')
            append('\n')
        }
        append("]\n")
    }
}
