package eu.kanade.presentation.more.stats

import eu.kanade.presentation.more.stats.data.StatsType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class StatsAnalyticsTest {

    private fun record(
        dateKey: String,
        durationMinutes: Long,
        characters: Int,
        mediaType: StatsMediaType = StatsMediaType.Manga,
        titleId: String = "1",
        titleName: String = "Title",
        coverUrl: String? = null,
    ) = DailyStatRecord(
        dateKey = dateKey,
        mediaType = mediaType,
        titleId = titleId,
        titleName = titleName,
        durationMs = durationMinutes * 60_000L,
        characters = characters,
        coverUrl = coverUrl,
    )

    @Test
    fun `streak counts through yesterday when today is inactive and records best run`() {
        val records = listOf(
            record("2026-12-20", 10, 100),
            record("2026-12-21", 10, 100),
            record("2026-12-22", 10, 100),
            record("2026-12-29", 10, 100),
            record("2026-12-30", 10, 100),
        )

        val stats = computeStreaks(records, LocalDate.of(2026, 12, 31))

        assertEquals(2, stats.currentStreak)
        assertEquals(3, stats.bestStreak)
    }

    @Test
    fun `streak starts at today when active`() {
        val records = listOf(
            record("2026-12-29", 10, 100),
            record("2026-12-30", 10, 100),
            record("2026-12-31", 10, 100),
        )

        val stats = computeStreaks(records, LocalDate.of(2026, 12, 31))

        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.bestStreak)
    }

    @Test
    fun `streak respects rollover hour without changing date keys`() {
        val records = listOf(
            record("2026-12-29", 10, 100),
            record("2026-12-30", 10, 100),
            record("2026-12-31", 10, 100),
        )

        val beforeRollover = computeStreaks(
            records = records,
            now = LocalDateTime.of(2026, 12, 31, 2, 30),
            rolloverHour = 4,
        )
        val afterRollover = computeStreaks(
            records = records,
            now = LocalDateTime.of(2026, 12, 31, 4, 0),
            rolloverHour = 4,
        )

        assertEquals(2, beforeRollover.currentStreak)
        assertEquals(3, beforeRollover.bestStreak)
        assertEquals(3, afterRollover.currentStreak)
        assertEquals(LocalDate.of(2026, 12, 30), logicalToday(LocalDateTime.of(2026, 12, 31, 2, 30), 4))
        assertEquals(LocalDate.of(2026, 12, 31), logicalToday(LocalDateTime.of(2026, 12, 31, 4, 0), 4))
    }

    @Test
    fun `goal progress tracks today value and goal met days`() {
        val records = listOf(
            record("2026-12-30", 30, 5000),
            record("2026-12-31", 20, 4000),
        )

        val timeProgress = computeGoalProgress(
            allRecords = records,
            periodRecords = records,
            now = LocalDateTime.of(2026, 12, 31, 12, 0),
            rolloverHour = 0,
            metric = StatsMetric.Time,
            target = 30,
        )
        val charsProgress = computeGoalProgress(
            allRecords = records,
            periodRecords = records,
            now = LocalDateTime.of(2026, 12, 31, 12, 0),
            rolloverHour = 0,
            metric = StatsMetric.Characters,
            target = 4000,
        )

        assertEquals(20L, timeProgress.todayValue)
        assertEquals(30, timeProgress.target)
        assertEquals(1, timeProgress.goalMetDays)
        assertFalse(timeProgress.goalMetToday)
        assertTrue(timeProgress.progress in 0.66f..0.67f)
        assertEquals(4000L, charsProgress.todayValue)
        assertTrue(charsProgress.goalMetToday)
        assertEquals(2, charsProgress.goalMetDays)
    }

    @Test
    fun `goal progress uses logical today after midnight before rollover`() {
        val records = listOf(
            record("2026-12-30", 45, 9000),
            record("2026-12-31", 5, 100),
        )

        val progress = computeGoalProgress(
            allRecords = records,
            periodRecords = records,
            now = LocalDateTime.of(2026, 12, 31, 2, 0),
            rolloverHour = 4,
            metric = StatsMetric.Time,
            target = 30,
        )

        assertEquals(45L, progress.todayValue)
        assertTrue(progress.goalMetToday)
    }

    @Test
    fun `period delta is visible only when previous period has data and not all time`() {
        val current = listOf(record("2026-12-31", 60, 6000))
        val previous = listOf(record("2026-12-30", 30, 3000))

        val delta = computePeriodDelta(current, previous, StatsDateScale.Day)
        val allTime = computePeriodDelta(current, previous, StatsDateScale.AllTime)
        val zeroPrevious = computePeriodDelta(current, emptyList(), StatsDateScale.Day)

        assertTrue(delta.visible)
        assertNotNull(delta.durationChangePercent)
        assertEquals(100.0, delta.durationChangePercent ?: 0.0, 0.0001)
        assertEquals(100.0, delta.charactersChangePercent ?: 0.0, 0.0001)
        assertFalse(allTime.visible)
        assertFalse(zeroPrevious.visible)
        assertNull(zeroPrevious.durationChangePercent)
        assertNull(zeroPrevious.charactersChangePercent)
    }

    @Test
    fun `heatmap builds 365 buckets with quartile intensity and per day title breakdown`() {
        val start = LocalDate.of(2026, 1, 1)
        val end = LocalDate.of(2026, 12, 31)
        val records = listOf(
            record("2026-01-02", 4, 400, titleId = "a", titleName = "Alpha", coverUrl = "https://example.com/a.jpg"),
            record("2026-01-02", 0, 50, titleId = "b", titleName = "Beta"),
            record("2026-01-03", 2, 100),
            record("2026-01-04", 1, 25),
        )

        val heatmap = buildActivityHeatmap(records, start, end, StatsMetric.Time)
        val day2 = heatmap.dayFor(LocalDate.of(2026, 1, 2))

        assertEquals(365, heatmap.days.size)
        assertEquals(start, heatmap.days.first().date)
        assertEquals(end, heatmap.days.last().date)
        assertEquals(4 * 60_000L, heatmap.maxValue)
        assertEquals(4, day2?.level)
        assertEquals(2, heatmap.dayFor(LocalDate.of(2026, 1, 3))?.level)
        assertEquals(1, heatmap.dayFor(LocalDate.of(2026, 1, 4))?.level)
        assertEquals(0, heatmap.dayFor(LocalDate.of(2026, 1, 1))?.level)
        assertEquals(2, day2?.titles?.size)
        assertEquals("Alpha", day2?.titles?.first()?.titleName)
        assertEquals("https://example.com/a.jpg", day2?.titles?.first()?.coverUrl)
        assertEquals(450L, day2?.characters)
        assertEquals(4 * 60_000L, day2?.durationMs)
    }

    @Test
    fun `activity mix computes totals and percentages`() {
        val records = listOf(
            record("2026-12-31", 60, 6000, mediaType = StatsMediaType.Manga),
            record("2026-12-31", 30, 3000, mediaType = StatsMediaType.Novels),
            record("2026-12-31", 10, 0, mediaType = StatsMediaType.Anime),
        )

        val mix = computeActivityMix(records, StatsMetric.Time)

        assertEquals(3, mix.size)
        assertEquals(60.0, mix.first { it.mediaType == StatsMediaType.Manga }.percent, 0.001)
        assertEquals(30.0, mix.first { it.mediaType == StatsMediaType.Novels }.percent, 0.001)
        assertEquals(10.0, mix.first { it.mediaType == StatsMediaType.Anime }.percent, 0.001)
        assertEquals(100.0, mix.sumOf { it.percent }, 0.001)
    }

    @Test
    fun `weekday rhythm averages over active days for monday to sunday`() {
        val records = listOf(
            record("2026-01-05", 60, 600, titleId = "a"), // Monday
            record("2026-01-12", 30, 300, titleId = "b"), // Monday
            record("2026-01-06", 20, 200, titleId = "c"), // Tuesday
        )

        val rhythm = computeWeekdayRhythm(records)

        assertEquals(7, rhythm.size)
        assertEquals(DayOfWeek.MONDAY, rhythm.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, rhythm.last().dayOfWeek)
        val monday = rhythm.first()
        assertEquals(2, monday.activeDays)
        assertEquals(90 * 60_000L, monday.totalDurationMs)
        assertEquals(45 * 60_000.0, monday.averageDurationMs, 0.001)
        val tuesday = rhythm.first { it.dayOfWeek == DayOfWeek.TUESDAY }
        assertEquals(1, tuesday.activeDays)
        assertEquals(20 * 60_000.0, tuesday.averageDurationMs, 0.001)
        assertEquals(0, rhythm.first { it.dayOfWeek == DayOfWeek.SUNDAY }.activeDays)
    }

    @Test
    fun `reading speed trend ignores rows with zero characters`() {
        val records = listOf(
            record("2026-01-01", 60, 6000, mediaType = StatsMediaType.Manga, titleId = "a"),
            record("2026-01-01", 30, 0, mediaType = StatsMediaType.Manga, titleId = "b"),
        )

        val trend = computeReadingSpeedTrend(
            records = records,
            startDate = LocalDate.of(2026, 1, 1),
            endDate = LocalDate.of(2026, 1, 1),
            bucket = SpeedTrendBucket.Day,
        )

        assertEquals(1, trend.size)
        val point = trend.first()
        assertEquals(60 * 60_000L, point.durationMs)
        assertEquals(6000L, point.characters)
        assertEquals(6000.0, point.charsPerHour, 0.001)
    }

    @Test
    fun `reading speed trend combines reading records and ignores zero time buckets and anime`() {
        val records = listOf(
            record("2026-01-01", 60, 2000, mediaType = StatsMediaType.Manga, titleId = "m"),
            record("2026-01-01", 60, 1000, mediaType = StatsMediaType.Novels, titleId = "n"),
            record("2026-01-01", 0, 5000, mediaType = StatsMediaType.Manga, titleId = "z"),
            record("2026-01-02", 90, 9000, mediaType = StatsMediaType.Anime, titleId = "a"),
        )

        val trend = computeReadingSpeedTrend(
            records = records,
            startDate = LocalDate.of(2026, 1, 1),
            endDate = LocalDate.of(2026, 1, 3),
            bucket = SpeedTrendBucket.Day,
        )

        assertEquals(1, trend.size)
        val point = trend.first()
        assertEquals(LocalDate.of(2026, 1, 1), point.bucketStart)
        assertEquals(120 * 60_000L, point.durationMs)
        assertEquals(3000L, point.characters)
        assertEquals(1500.0, point.charsPerHour, 0.001)
    }

    @Test
    fun `wrapped summary aggregates month and all time`() {
        val records = listOf(
            record("2025-12-15", 20, 2000, mediaType = StatsMediaType.Manga, titleId = "old", titleName = "Old"),
            record("2026-01-05", 60, 6000, mediaType = StatsMediaType.Manga, titleId = "a", titleName = "Alpha"),
            record("2026-01-05", 30, 3000, mediaType = StatsMediaType.Novels, titleId = "b", titleName = "Beta"),
            record("2026-01-06", 60, 9000, mediaType = StatsMediaType.Anime, titleId = "c", titleName = "Gamma"),
            record("2026-01-07", 30, 3000, mediaType = StatsMediaType.Manga, titleId = "a", titleName = "Alpha"),
        )
        val anki = listOf(
            DailyAnkiRecord("2026-01-05", 10),
            DailyAnkiRecord("2026-01-06", 5),
            DailyAnkiRecord("2025-12-15", 100),
        )

        val month = buildWrappedSummary(
            records = records,
            ankiRecords = anki,
            range = WrappedRange.Month,
            anchorDate = LocalDate.of(2026, 1, 15),
            metric = StatsMetric.Time,
            topTitleCount = 2,
        )
        val allTime = buildWrappedSummary(
            records = records,
            ankiRecords = anki,
            range = WrappedRange.AllTime,
            anchorDate = LocalDate.of(2026, 1, 15),
            metric = StatsMetric.Time,
            topTitleCount = 4,
        )

        assertEquals(LocalDate.of(2026, 1, 1), month.startDate)
        assertEquals(LocalDate.of(2026, 1, 31), month.endDate)
        assertEquals(180 * 60_000L, month.totalDurationMs)
        assertEquals(21_000L, month.totalCharacters)
        assertEquals(3, month.activeDays)
        assertEquals(3, month.bestStreak)
        assertEquals(LocalDate.of(2026, 1, 5), month.busiestDay?.date)
        assertEquals(DayOfWeek.MONDAY, month.favoriteWeekday)
        assertEquals(2, month.topTitles.size)
        assertEquals("Alpha", month.topTitles.first().titleName)
        assertEquals(3, month.activityMix.size)
        assertEquals(90 * 60_000L, month.activityMix.first { it.mediaType == StatsMediaType.Manga }.durationMs)
        assertEquals(15L, month.ankiCardsAdded)
        assertNotNull(month.averageReadingSpeed)

        assertEquals(LocalDate.of(2025, 12, 15), allTime.startDate)
        assertEquals(4, allTime.activeDays)
        assertEquals("Old", allTime.topTitles.last().titleName)
        assertEquals(115L, allTime.ankiCardsAdded)
    }

    @Test
    fun `wrapped all time ignores anchor cutoff and includes all records and anki`() {
        val records = listOf(
            record("2025-12-15", 20, 2000, titleId = "old", titleName = "Old"),
            record("2026-01-05", 60, 6000, titleId = "a", titleName = "Alpha"),
            record("2026-01-07", 30, 3000, titleId = "b", titleName = "Beta"),
        )
        val anki = listOf(
            DailyAnkiRecord("2025-12-15", 100),
            DailyAnkiRecord("2026-01-06", 5),
        )

        val summary = buildWrappedSummary(
            records = records,
            ankiRecords = anki,
            range = WrappedRange.AllTime,
            anchorDate = LocalDate.of(2020, 1, 1),
            metric = StatsMetric.Time,
        )

        assertEquals(LocalDate.of(2025, 12, 15), summary.startDate)
        assertEquals(LocalDate.of(2026, 1, 7), summary.endDate)
        assertEquals(110 * 60_000L, summary.totalDurationMs)
        assertEquals(11_000L, summary.totalCharacters)
        assertEquals(3, summary.activeDays)
        assertEquals(105L, summary.ankiCardsAdded)
    }

    @Test
    fun `wrapped average reading speed ignores zero character rows`() {
        val records = listOf(
            record("2026-01-05", 60, 6000, mediaType = StatsMediaType.Manga, titleId = "a"),
            record("2026-01-05", 60, 0, mediaType = StatsMediaType.Manga, titleId = "b"),
            record("2026-01-05", 30, 3000, mediaType = StatsMediaType.Novels, titleId = "c"),
            record("2026-01-05", 30, 0, mediaType = StatsMediaType.Anime, titleId = "d"),
        )

        val summary = buildWrappedSummary(
            records = records,
            range = WrappedRange.Month,
            anchorDate = LocalDate.of(2026, 1, 15),
            metric = StatsMetric.Time,
        )

        assertEquals(6000.0, summary.averageReadingSpeed!!, 0.001)
    }

    @Test
    fun `export rows keep same title names with different title ids separate`() {
        val records = listOf(
            record("2026-01-02", 10, 100, titleId = "a", titleName = "Same"),
            record("2026-01-02", 20, 200, titleId = "b", titleName = "Same"),
        )

        val rows = aggregateStatsExportRows(records)

        assertEquals(2, rows.size)
        assertTrue(rows.all { it.title == "Same" })
        assertEquals(setOf(600L, 1200L), rows.map { it.durationSeconds }.toSet())
        assertEquals(setOf(100L, 200L), rows.map { it.characters }.toSet())
    }

    @Test
    fun `csv export escapes commas quotes and newlines and aggregates rows`() {
        val records = listOf(
            record("2026-01-02", 30, 1500, titleId = "a", titleName = "Hello, \"World\"\nLine"),
            record("2026-01-02", 15, 500, titleId = "a", titleName = "Hello, \"World\"\nLine"),
        )

        val csv = formatStatsCsv(records)

        assertTrue(csv.startsWith("dateKey,mediaType,title,durationSeconds,characters\n"))
        assertTrue(csv.contains("\"Hello, \"\"World\"\"\nLine\""))
        assertTrue(csv.contains(",2700,2000\n"))
    }

    @Test
    fun `json export escapes special characters`() {
        val records = listOf(
            record("2026-01-02", 30, 1500, titleId = "a", titleName = "Back\\slash \"quote\"\nline"),
        )

        val json = formatStatsJson(records)

        assertTrue(json.contains("\"title\": \"Back\\\\slash \\\"quote\\\"\\nline\""))
        assertTrue(json.contains("\"durationSeconds\": 1800"))
        assertTrue(json.contains("\"characters\": 1500"))
    }

    @Test
    fun `date ranges resolve according to scale and offset`() {
        val today = LocalDate.of(2026, 12, 31)

        assertEquals(today to today, resolveStatsDateRange(StatsDateScale.Day, 0, today))
        assertEquals(
            LocalDate.of(2026, 12, 28) to LocalDate.of(2027, 1, 3),
            resolveStatsDateRange(StatsDateScale.Week, 0, today),
        )
        assertEquals(
            LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 31),
            resolveStatsDateRange(StatsDateScale.Month, 0, today),
        )
        assertEquals(
            LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31),
            resolveStatsDateRange(StatsDateScale.Year, 0, today),
        )
        assertNull(previousStatsDateRange(StatsDateScale.AllTime, 0, today))
        assertEquals(
            LocalDate.of(2026, 11, 1) to LocalDate.of(2026, 11, 30),
            previousStatsDateRange(StatsDateScale.Month, 0, today),
        )
    }
}
