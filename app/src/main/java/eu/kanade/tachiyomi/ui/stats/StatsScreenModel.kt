package eu.kanade.tachiyomi.ui.stats

import android.app.Application
import androidx.compose.ui.util.fastDistinctBy
import androidx.compose.ui.util.fastFilter
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import chimahon.novel.data.Statistics
import chimahon.novel.interactor.GetLibraryNovels
import chimahon.novel.interactor.GetReadNovelNotInLibraryView
import chimahon.anki.AnkiProfile
import com.canopus.chimareader.data.AnimeStats
import com.canopus.chimareader.data.AnimeStatsStorage
import com.canopus.chimareader.data.AnkiStats
import com.canopus.chimareader.data.MangaStats
import eu.kanade.core.util.fastCountNot
import eu.kanade.presentation.more.stats.ActivityHeatmap
import eu.kanade.presentation.more.stats.DailyAnkiRecord
import eu.kanade.presentation.more.stats.DailyStatRecord
import eu.kanade.presentation.more.stats.StatsAnalyticsState
import eu.kanade.presentation.more.stats.StatsDateScale
import eu.kanade.presentation.more.stats.StatsMediaType
import eu.kanade.presentation.more.stats.StatsMetric
import eu.kanade.presentation.more.stats.StatsPreferencesSnapshot
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.buildActivityHeatmap
import eu.kanade.presentation.more.stats.computeActivityMix
import eu.kanade.presentation.more.stats.computeGoalProgress
import eu.kanade.presentation.more.stats.computeHighlights
import eu.kanade.presentation.more.stats.computePeriodDelta
import eu.kanade.presentation.more.stats.computeReadingSpeedTrend
import eu.kanade.presentation.more.stats.computeStreaks
import eu.kanade.presentation.more.stats.computeWeekdayRhythm
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.presentation.more.stats.data.StatsType
import eu.kanade.presentation.more.stats.logicalToday
import eu.kanade.presentation.more.stats.previousStatsDateRange
import eu.kanade.presentation.more.stats.resolveStatsDateRange
import eu.kanade.presentation.more.stats.speedTrendBucketForScale
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.dictionary.DictionaryPreferences
import tachiyomi.domain.source.service.SourceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import tachiyomi.domain.history.interactor.GetAllHistory
import tachiyomi.domain.history.interactor.GetTotalReadDuration
import tachiyomi.domain.history.model.History
import tachiyomi.domain.history.model.ReadingSession
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetReadMangaNotInLibraryView
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime as DomainAnime
import tachiyomi.domain.library.model.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.isLocal as isLocalAnime
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.model.Track
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

class StatsScreenModel(
    val titleId: String? = null,
    val isNovel: Boolean = false,
    val isAnime: Boolean = false,
    val titleName: String? = null,
    private val downloadManager: DownloadManager = Injekt.get(),
    private val getLibraryManga: GetLibraryManga = Injekt.get(),
    private val getLibraryAnime: GetLibraryAnime = Injekt.get(),
    private val getTotalReadDuration: GetTotalReadDuration = Injekt.get(),
    private val getAllHistory: GetAllHistory = Injekt.get(),
    private val historyRepository: HistoryRepository = Injekt.get(),
    private val getTracks: GetTracks = Injekt.get(),
    private val preferences: LibraryPreferences = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val getReadMangaNotInLibraryView: GetReadMangaNotInLibraryView = Injekt.get(),
    private val context: Application = Injekt.get(),
    private val dictionaryPreferences: DictionaryPreferences = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val animeSourceManager: AnimeSourceManager = Injekt.get(),
    private val novelRepository: tachiyomi.domain.novel.repository.NovelRepository = Injekt.get(),
    private val novelReadingStatsRepository: tachiyomi.domain.novel.repository.NovelReadingStatsRepository = Injekt.get(),
    private val getLibraryNovels: GetLibraryNovels = Injekt.get(),
    private val getReadNovelNotInLibraryView: GetReadNovelNotInLibraryView = Injekt.get(),
    private val statsPreferences: StatsPreferences = Injekt.get(),
) : StateScreenModel<StatsScreenState>(StatsScreenState.Loading) {

    private val loggedInTrackers by lazy { trackerManager.loggedInTrackers() }

    private val _allRead = MutableStateFlow(true)
    val allRead = _allRead.asStateFlow()

    private val _dateScale = MutableStateFlow(StatsDateScale.Day)
    val dateScale = _dateScale.asStateFlow()

    private val _dateOffset = MutableStateFlow(0)
    val dateOffset = _dateOffset.asStateFlow()

    private val _statsType = MutableStateFlow(StatsType.All)
    val statsType = _statsType.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId = _activeProfileId.asStateFlow()

    private val _profiles = MutableStateFlow<List<AnkiProfile>>(emptyList())
    val profiles = _profiles.asStateFlow()

    fun setProfileFilter(profileId: String?) {
        _activeProfileId.value = profileId
    }

    private data class CombinedFilters(
        val allRead: Boolean,
        val dateScale: StatsDateScale,
        val dateOffset: Int,
        val statsType: StatsType,
        val activeProfileId: String?,
    )

    private data class HeatmapCacheKey(
        val statsType: StatsType,
        val activeProfileId: String?,
        val allRead: Boolean,
        val startDate: LocalDate,
        val endDate: LocalDate,
        val records: List<DailyStatRecord>,
    )

    private data class HeatmapCacheValue(
        val time: ActivityHeatmap,
        val characters: ActivityHeatmap,
    )

    private val heatmapCacheLock = Any()
    private var heatmapCacheKey: HeatmapCacheKey? = null
    private var heatmapCacheValue: HeatmapCacheValue? = null

    init {
        val unknownTitle = context.stringResource(KMR.strings.stats_unknown_title)
        val combinedFlow = combine(
            _allRead,
            _dateScale,
            _dateOffset,
            _statsType,
            _activeProfileId
        ) { allRead, dateScale, dateOffset, statsType, activeProfileId ->
            CombinedFilters(allRead, dateScale, dateOffset, statsType, activeProfileId)
        }

        val statsPreferencesFlow = combine(
            statsPreferences.goalMetric().changes(),
            statsPreferences.goalMinutes().changes(),
            statsPreferences.goalCharacters().changes(),
            statsPreferences.rolloverHour().changes(),
        ) { metric, minutes, characters, rolloverHour ->
            StatsPreferencesSnapshot(
                goalMetric = metric,
                goalMinutes = minutes,
                goalCharacters = characters,
                rolloverHour = rolloverHour,
            )
        }

        combine(
            combinedFlow,
            dictionaryPreferences.rawProfiles().changes(),
            statsPreferencesFlow,
        ) { tuple, rawProfilesJson, statsPrefs ->
            val allRead = tuple.allRead
            val dateScale = tuple.dateScale
            val dateOffset = tuple.dateOffset
            val statsType = tuple.statsType
            val activeProfileId = tuple.activeProfileId
            // rawProfilesJson triggers recomposition when profiles change.

            val libraryManga = if (titleId != null) {
                if (!isNovel && !isAnime) {
                    val lm = getLibraryManga.await().find { it.id.toString() == titleId }
                        ?: getReadMangaNotInLibraryView.await().find { it.id.toString() == titleId }
                    if (lm != null) listOf(lm) else emptyList()
                } else {
                    emptyList()
                }
            } else {
                getLibraryManga.await() + if (allRead) {
                    getReadMangaNotInLibraryView.await()
                } else {
                    emptyList()
                }
            }

            val distinctLibraryManga = libraryManga.fastDistinctBy { it.id }
            val distinctLibraryMangaById = distinctLibraryManga.associateBy { it.id }

            val libraryAnimeList = if (titleId != null) {
                if (isAnime) {
                    getLibraryAnime.await().filter { it.id.toString() == titleId }
                } else {
                    emptyList()
                }
            } else if (statsType == StatsType.All || statsType == StatsType.Anime) {
                getLibraryAnime.await().fastDistinctBy { it.id }
            } else {
                emptyList()
            }
            
            val profilesList = dictionaryPreferences.profileStore.getProfiles()
            _profiles.value = profilesList

            val resolver = dictionaryPreferences.profileResolver

            // Build full resolver map for all distinct library manga
            val libraryMangaProfileMap = distinctLibraryManga.associate { lm ->
                val dbManga = lm.manga
                val source = dbManga.source.let { sourceManager.getOrStub(it) }
                lm.id to resolver.resolve(
                    mangaId = lm.id,
                    sourceId = dbManga.source,
                    sourceLang = source.lang,
                ).id
            }

            // Filter library manga by active profile
            val profileFilteredLibraryManga = if (activeProfileId != null) {
                distinctLibraryManga.filter { libraryMangaProfileMap[it.id] == activeProfileId }
            } else {
                distinctLibraryManga
            }
            
            val filteredLibraryManga = when (statsType) {
                StatsType.All -> profileFilteredLibraryManga
                StatsType.Manga -> profileFilteredLibraryManga
                StatsType.Novels, StatsType.Anime -> emptyList()
            }

            val animeProfileMap = libraryAnimeList.associate { la ->
                val dbAnime = la.anime
                val source = animeSourceManager.getOrStub(dbAnime.source)
                la.id to resolver.resolve(
                    animeId = la.id,
                    sourceId = dbAnime.source,
                    sourceLang = source.lang,
                ).id
            }
            val profileFilteredLibraryAnime = if (activeProfileId != null) {
                libraryAnimeList.filter { animeProfileMap[it.id] == activeProfileId }
            } else {
                libraryAnimeList
            }
            val filteredLibraryAnime = when (statsType) {
                StatsType.All, StatsType.Anime -> profileFilteredLibraryAnime
                StatsType.Manga, StatsType.Novels -> emptyList()
            }

            // Build dynamic resolver map for manga
            val allMangaStats = if (titleId != null) {
                if (!isNovel && !isAnime) {
                    com.canopus.chimareader.data.MangaStatsStorage.loadAll(context).filter { it.mangaId.toString() == titleId }
                } else {
                    emptyList()
                }
            } else {
                com.canopus.chimareader.data.MangaStatsStorage.loadAll(context)
            }
            val uniqueMangaIds = allMangaStats.map { it.mangaId }.distinct()
            val mangaProfileMap = uniqueMangaIds.associateWith { mangaId ->
                if (mangaId == 0L) {
                    ""
                } else {
                    val dbManga = distinctLibraryMangaById[mangaId]?.manga
                    val source = dbManga?.source?.let { sourceManager.getOrStub(it) }
                    resolver.resolve(
                        mangaId = mangaId,
                        sourceId = dbManga?.source ?: 0L,
                        sourceLang = source?.lang ?: "",
                    ).id
                }
            }

            // Filter manga stats by profile
            val profileFilteredMangaStats = if (activeProfileId != null) {
                allMangaStats.filter { mangaProfileMap[it.mangaId] == activeProfileId }
            } else {
                allMangaStats
            }

            val libraryMangaIds = profileFilteredLibraryManga.map { it.id }.toSet()
            val libraryFilteredMangaStats = if (allRead) profileFilteredMangaStats else profileFilteredMangaStats.filter { it.mangaId in libraryMangaIds || it.mangaId == 0L }
            val filteredMangaStats = filterMangaStatsByScale(libraryFilteredMangaStats, dateScale, dateOffset)

            // Load and filter novels: rows carry identity, reading_stats
            // carry the numbers. Profile keys stay folder-based so existing
            // dictionary overrides keep working.
            val allDbNovels = if (titleId != null) {
                if (isNovel) {
                    runCatching { novelRepository.getAll() }.getOrNull().orEmpty()
                        .filter { it.localFolder == titleId || it.id.toString() == titleId }
                } else {
                    emptyList()
                }
            } else if (statsType == StatsType.All || statsType == StatsType.Novels) {
                // Through novel_libraryView, mirroring the manga branch above:
                // the library, plus read-but-removed entries only for "all read".
                // Reading the whole novels table listed every row that library
                // deletion left behind, since removing a novel only clears
                // favorite.
                runCatching {
                    val libraryNovels = getLibraryNovels.await()
                    if (allRead) {
                        libraryNovels + getReadNovelNotInLibraryView.await()
                    } else {
                        libraryNovels
                    }
                }.getOrNull().orEmpty()
            } else {
                emptyList()
            }

            // Build dynamic resolver map for novels
            val novelProfileMap = allDbNovels.associate { novel ->
                val key = novel.localFolder ?: novel.id.toString()
                key to resolver.resolve(novelId = key).id
            }

            val profileFilteredNovels = if (activeProfileId != null) {
                allDbNovels.filter { novel ->
                    novelProfileMap[novel.localFolder ?: novel.id.toString()] == activeProfileId
                }
            } else {
                allDbNovels
            }

            val novelStats = profileFilteredNovels.associate { novel ->
                val key = novel.localFolder ?: novel.id.toString()
                key to runCatching { novelReadingStatsRepository.getByNovelId(novel.id) }
                    .getOrNull().orEmpty().map {
                        Statistics(
                            title = novel.title,
                            dateKey = it.dateKey,
                            charactersRead = it.charactersRead,
                            readingTime = it.readingTime,
                            minReadingSpeed = it.minReadingSpeed,
                            altMinReadingSpeed = it.altMinReadingSpeed,
                            lastReadingSpeed = it.lastReadingSpeed,
                            maxReadingSpeed = it.maxReadingSpeed,
                            lastStatisticModified = 0L,
                            completedBook = it.completedBook,
                        )
                    }
            }

            // Filter novel stats by profile (keys are already filtered)
            val profileFilteredNovelStatsMap = novelStats
            
            val allNovelStatsList = profileFilteredNovelStatsMap.values.flatten()
            val filteredNovelStats = filterNovelStatsByScale(allNovelStatsList, dateScale, dateOffset)

            val allAnimeStats = if (titleId != null) {
                if (isAnime) {
                    AnimeStatsStorage.loadAll(context).filter { it.animeId.toString() == titleId }
                } else {
                    emptyList()
                }
            } else {
                AnimeStatsStorage.loadAll(context)
            }
            val profileFilteredAnimeStats = if (activeProfileId != null) {
                allAnimeStats.filter { stat ->
                    val mapped = animeProfileMap[stat.animeId]
                    mapped == activeProfileId || (mapped == null && stat.animeId > 0L && resolver.resolve(animeId = stat.animeId).id == activeProfileId)
                }
            } else {
                allAnimeStats
            }
            val libraryAnimeIds = profileFilteredLibraryAnime.map { it.id }.toSet()
            val libraryFilteredAnimeStats = if (allRead || titleId != null) {
                profileFilteredAnimeStats
            } else {
                profileFilteredAnimeStats.filter { it.animeId in libraryAnimeIds }
            }
            val filteredAnimeStats = filterAnimeStatsByScale(libraryFilteredAnimeStats, dateScale, dateOffset)

            val mangaReadDuration = filteredMangaStats.sumOf { it.readingTime }
            val novelReadDurationSeconds = filteredNovelStats.sumOf { it.readingTime }
            val novelReadDurationMs = (novelReadDurationSeconds * 1000).toLong()
            val animeWatchDurationMs = filteredAnimeStats.sumOf { it.watchTime }

            val currentStatsType = if (titleId != null) {
                when {
                    isAnime -> StatsType.Anime
                    isNovel -> StatsType.Novels
                    else -> StatsType.Manga
                }
            } else {
                statsType
            }

            val totalReadDuration = when (currentStatsType) {
                StatsType.All -> mangaReadDuration + novelReadDurationMs + animeWatchDurationMs
                StatsType.Manga -> mangaReadDuration
                StatsType.Novels -> novelReadDurationMs
                StatsType.Anime -> animeWatchDurationMs
            }

            val mangaChars = filteredMangaStats.sumOf { it.charactersRead }
            val mangaTimeMs = filteredMangaStats.sumOf { it.readingTime }

            val novelChars = filteredNovelStats.sumOf { it.charactersRead }
            val novelTimeMs = novelReadDurationMs

            val totalChars = when (currentStatsType) {
                StatsType.All -> mangaChars + novelChars
                StatsType.Manga -> mangaChars
                StatsType.Novels -> novelChars
                StatsType.Anime -> 0
            }

            val totalTimeMs = when (currentStatsType) {
                StatsType.All -> mangaTimeMs + novelTimeMs
                StatsType.Manga -> mangaTimeMs
                StatsType.Novels -> novelTimeMs
                StatsType.Anime -> 0L
            }

            val charactersPerHour = if (totalTimeMs > 0) {
                (totalChars.toDouble() / (totalTimeMs / 3600000.0)).toInt()
            } else null

            val streakMangaStats = if (currentStatsType == StatsType.All || currentStatsType == StatsType.Manga) libraryFilteredMangaStats else emptyList()
            val streakNovelStats = if (currentStatsType == StatsType.All || currentStatsType == StatsType.Novels) allNovelStatsList else emptyList()
            val streakAnimeStats = if (currentStatsType == StatsType.All || currentStatsType == StatsType.Anime) libraryFilteredAnimeStats else emptyList()
            val streak = calculateStreak(streakMangaStats, streakNovelStats, streakAnimeStats)
            val historyPoints = calculateHistoryPoints(streakMangaStats, streakNovelStats, streakAnimeStats, dateScale, dateOffset)
            
            // Calculate avg per day
            val avgDurationPerDay = if (dateScale != StatsDateScale.Day && dateScale != StatsDateScale.AllTime) {
                val (start, end) = getDateRange(dateScale, dateOffset)
                val days = ChronoUnit.DAYS.between(start, end).coerceAtLeast(1) + 1
                totalReadDuration / days
            } else null

            val ankiStats = com.canopus.chimareader.data.AnkiStatsStorage.loadAll(context)
            val titleFilteredAnkiStats = if (titleId != null) {
                ankiStats.filter { it.titleId == titleId }
            } else {
                ankiStats
            }
            val firstProfileId = profilesList.firstOrNull()?.id
            val profileFilteredAnkiStatsAll = if (activeProfileId != null) {
                titleFilteredAnkiStats.filter {
                    it.profileId == activeProfileId || (it.profileId.isEmpty() && activeProfileId == firstProfileId)
                }
            } else {
                titleFilteredAnkiStats
            }
            val filteredAnkiStats = filterAnkiStatsByScale(profileFilteredAnkiStatsAll, dateScale, dateOffset)
            val profileFilteredAnkiStats = filteredAnkiStats
            val totalAnkiCards = when (currentStatsType) {
                StatsType.All -> profileFilteredAnkiStats.sumOf { it.mangaCards + it.novelCards + it.animeCards }
                StatsType.Manga -> profileFilteredAnkiStats.sumOf { it.mangaCards }
                StatsType.Novels -> profileFilteredAnkiStats.sumOf { it.novelCards }
                StatsType.Anime -> profileFilteredAnkiStats.sumOf { it.animeCards }
            }

            val analytics = buildStatsAnalyticsState(
                currentStatsType = currentStatsType,
                activeProfileId = activeProfileId,
                allRead = allRead,
                dateScale = dateScale,
                dateOffset = dateOffset,
                preferences = statsPrefs,
                unknownTitle = unknownTitle,
                mangaStats = libraryFilteredMangaStats,
                mangaTitles = distinctLibraryManga.associate {
                    it.id to (it.manga.title to it.manga.thumbnailUrl)
                },
                novelStatsByKey = novelStats,
                novelCovers = profileFilteredNovels.associate {
                    (it.localFolder ?: it.id.toString()) to it.thumbnailUrl
                },
                animeStats = libraryFilteredAnimeStats,
                animeTitles = libraryAnimeList.associate {
                    it.id to (it.anime.title to it.anime.thumbnailUrl)
                },
                ankiStats = profileFilteredAnkiStatsAll,
            )

            val overviewStatData = StatsData.Overview(
                libraryMangaCount = when (currentStatsType) {
                    StatsType.All -> filteredLibraryManga.size + profileFilteredNovels.size + filteredLibraryAnime.size
                    StatsType.Manga -> filteredLibraryManga.size
                    StatsType.Novels -> profileFilteredNovels.size
                    StatsType.Anime -> filteredLibraryAnime.size
                },
                completedMangaCount = calculateCompletedCount(filteredLibraryManga, profileFilteredNovels, filteredLibraryAnime, currentStatsType),
                totalReadDuration = totalReadDuration,
                readingStreak = streak,
                historyPoints = historyPoints,
                avgDurationPerDay = avgDurationPerDay,
                ankiCardsAdded = totalAnkiCards,
                charactersRead = totalChars,
                charactersPerHour = charactersPerHour,
            )

            val titlesStatData = StatsData.Titles(
                startedMangaCount = calculateStartedCount(filteredLibraryManga, allNovelStatsList, filteredLibraryAnime, currentStatsType),
                localMangaCount = when (currentStatsType) {
                    StatsType.All -> filteredLibraryManga.count { it.manga.isLocal() } + profileFilteredNovels.size + filteredLibraryAnime.count { it.anime.isLocalAnime() }
                    StatsType.Manga -> filteredLibraryManga.count { it.manga.isLocal() }
                    StatsType.Novels -> profileFilteredNovels.size
                    StatsType.Anime -> filteredLibraryAnime.count { it.anime.isLocalAnime() }
                },
            )

            // Chapter calculations for novels (DB rows).
            var novelTotalChapters = 0
            var novelReadChapters = 0
            if (currentStatsType == StatsType.All || currentStatsType == StatsType.Novels) {
                val chapterRepo = Injekt.get<tachiyomi.domain.novel.repository.NovelChapterRepository>()
                profileFilteredNovels.forEach { novel ->
                    val chapters = runCatching { chapterRepo.getChaptersByNovelId(novel.id) }
                        .getOrNull().orEmpty()
                    novelTotalChapters += chapters.size
                    novelReadChapters += chapters.count { it.read }
                }
            }

            val animeTotalEpisodes = filteredLibraryAnime.sumOf { it.totalEpisodes }.toInt()
            val animeSeenEpisodes = filteredLibraryAnime.sumOf { it.seenCount }.toInt()

            val chapterStatData = StatsData.Chapters(
                totalChapterCount = when (currentStatsType) {
                    StatsType.All -> filteredLibraryManga.sumOf { it.totalChapters }.toInt() + novelTotalChapters + animeTotalEpisodes
                    StatsType.Manga -> filteredLibraryManga.sumOf { it.totalChapters }.toInt()
                    StatsType.Novels -> novelTotalChapters
                    StatsType.Anime -> animeTotalEpisodes
                },
                readChapterCount = when (currentStatsType) {
                    StatsType.All -> filteredLibraryManga.sumOf { it.readCount }.toInt() + novelReadChapters + animeSeenEpisodes
                    StatsType.Manga -> filteredLibraryManga.sumOf { it.readCount }.toInt()
                    StatsType.Novels -> novelReadChapters
                    StatsType.Anime -> animeSeenEpisodes
                },
                downloadCount = when (currentStatsType) {
                    StatsType.All -> filteredLibraryManga.sumOf { downloadManager.getDownloadCount(it.manga) }
                    StatsType.Manga -> filteredLibraryManga.sumOf { downloadManager.getDownloadCount(it.manga) }
                    StatsType.Novels, StatsType.Anime -> 0
                },
            )

            val trackers = if (titleId != null) emptyMap() else getMangaTrackMap(filteredLibraryManga)
            val scoredTrackers = getScoredMangaTrackMap(trackers)
            val trackerStatData = StatsData.Trackers(
                trackedTitleCount = trackers.size,
                meanScore = getTrackMeanScore(scoredTrackers),
                trackerCount = if (titleId != null) 0 else loggedInTrackers.size,
            )

            mutableState.update {
                StatsScreenState.Success(
                    overview = overviewStatData,
                    titles = titlesStatData,
                    chapters = chapterStatData,
                    trackers = trackerStatData,
                    dateScale = dateScale,
                    dateOffset = dateOffset,
                    statsType = currentStatsType,
                    activeProfileId = if (titleId != null) null else activeProfileId,
                    profiles = if (titleId != null) emptyList() else profilesList,
                    analytics = analytics,
                )
            }
        }.flowOn(Dispatchers.Default)
            .onEach { }
            .launchIn(screenModelScope)
    }

    private fun buildStatsAnalyticsState(
        currentStatsType: StatsType,
        activeProfileId: String?,
        allRead: Boolean,
        dateScale: StatsDateScale,
        dateOffset: Int,
        preferences: StatsPreferencesSnapshot,
        unknownTitle: String,
        mangaStats: List<MangaStats>,
        mangaTitles: Map<Long, Pair<String, String?>>,
        novelStatsByKey: Map<String, List<Statistics>>,
        novelCovers: Map<String, String?>,
        animeStats: List<AnimeStats>,
        animeTitles: Map<Long, Pair<String, String?>>,
        ankiStats: List<AnkiStats>,
    ): StatsAnalyticsState {
        val includeManga = currentStatsType == StatsType.All || currentStatsType == StatsType.Manga
        val includeNovels = currentStatsType == StatsType.All || currentStatsType == StatsType.Novels
        val includeAnime = currentStatsType == StatsType.All || currentStatsType == StatsType.Anime

        val dailyRecords = buildList {
            if (includeManga) {
                mangaStats.forEach { stat ->
                    val durationMs = stat.readingTime.coerceAtLeast(0L)
                    val characters = stat.charactersRead.coerceAtLeast(0)
                    if (durationMs == 0L && characters == 0) return@forEach
                    val meta = mangaTitles[stat.mangaId]
                    add(
                        DailyStatRecord(
                            dateKey = stat.dateKey,
                            mediaType = StatsMediaType.Manga,
                            titleId = stat.mangaId.toString(),
                            titleName = meta?.first?.takeIf { it.isNotBlank() } ?: unknownTitle,
                            durationMs = durationMs,
                            characters = characters,
                            coverUrl = meta?.second,
                        ),
                    )
                }
            }
            if (includeNovels) {
                novelStatsByKey.forEach { (novelKey, stats) ->
                    val coverUrl = novelCovers[novelKey]
                    stats.forEach { stat ->
                        val durationMs = (stat.readingTime * 1000.0).toLong().coerceAtLeast(0L)
                        val characters = stat.charactersRead.coerceAtLeast(0)
                        if (durationMs == 0L && characters == 0) return@forEach
                        add(
                            DailyStatRecord(
                                dateKey = stat.dateKey,
                                mediaType = StatsMediaType.Novels,
                                titleId = novelKey,
                                titleName = stat.title.ifBlank { unknownTitle },
                                durationMs = durationMs,
                                characters = characters,
                                coverUrl = coverUrl,
                            ),
                        )
                    }
                }
            }
            if (includeAnime) {
                animeStats.forEach { stat ->
                    val durationMs = stat.watchTime.coerceAtLeast(0L)
                    if (durationMs == 0L) return@forEach
                    val meta = animeTitles[stat.animeId]
                    add(
                        DailyStatRecord(
                            dateKey = stat.dateKey,
                            mediaType = StatsMediaType.Anime,
                            titleId = stat.animeId.toString(),
                            titleName = meta?.first?.takeIf { it.isNotBlank() } ?: unknownTitle,
                            durationMs = durationMs,
                            characters = 0,
                            coverUrl = meta?.second,
                        ),
                    )
                }
            }
        }

        val ankiRecords = ankiStats
            .groupBy { it.dateKey }
            .mapNotNull { (dateKey, rows) ->
                val cards = rows.sumOf { stat ->
                    when (currentStatsType) {
                        StatsType.All -> stat.mangaCards + stat.novelCards + stat.animeCards
                        StatsType.Manga -> stat.mangaCards
                        StatsType.Novels -> stat.novelCards
                        StatsType.Anime -> stat.animeCards
                    }
                }
                if (cards > 0) DailyAnkiRecord(dateKey, cards) else null
            }

        val now = LocalDateTime.now()
        val rolloverHour = preferences.rolloverHour.coerceIn(
            StatsPreferences.MIN_ROLLOVER_HOUR,
            StatsPreferences.MAX_ROLLOVER_HOUR,
        )
        val today = logicalToday(now, rolloverHour)
        val metric = preferences.goalMetric
        val target = when (metric) {
            StatsMetric.Time -> StatsPreferences.normalizeMinutes(preferences.goalMinutes)
            StatsMetric.Characters -> StatsPreferences.normalizeCharacters(preferences.goalCharacters)
        }

        val calendarToday = LocalDate.now()
        val (periodStart, periodEnd) = resolveStatsDateRange(dateScale, dateOffset, calendarToday)
        val periodKeyRange = periodStart.toString()..periodEnd.toString()
        val periodRecords = if (dateScale == StatsDateScale.AllTime) {
            dailyRecords
        } else {
            dailyRecords.filter { it.dateKey in periodKeyRange }
        }
        val previousRange = previousStatsDateRange(dateScale, dateOffset, calendarToday)
        val previousRecords = if (previousRange != null) {
            val previousKeyRange = previousRange.first.toString()..previousRange.second.toString()
            dailyRecords.filter { it.dateKey in previousKeyRange }
        } else {
            emptyList()
        }

        val goalProgress = computeGoalProgress(
            allRecords = dailyRecords,
            periodRecords = periodRecords,
            now = now,
            rolloverHour = rolloverHour,
            metric = metric,
            target = target,
        )
        val streaks = computeStreaks(dailyRecords, now, rolloverHour)
        val periodDelta = computePeriodDelta(periodRecords, previousRecords, dateScale)

        val heatmapRange = if (dateScale == StatsDateScale.Year) {
            val (yearStart, yearEnd) = resolveStatsDateRange(StatsDateScale.Year, dateOffset, calendarToday)
            yearStart to minOf(yearEnd, today)
        } else {
            today.minusDays(364) to today
        }
        val heatmapCacheKey = HeatmapCacheKey(
            statsType = currentStatsType,
            activeProfileId = activeProfileId,
            allRead = allRead,
            startDate = heatmapRange.first,
            endDate = heatmapRange.second,
            records = dailyRecords,
        )
        val heatmaps = synchronized(heatmapCacheLock) {
            if (this.heatmapCacheKey == heatmapCacheKey) heatmapCacheValue else null
        } ?: HeatmapCacheValue(
            time = buildActivityHeatmap(
                records = dailyRecords,
                startDate = heatmapRange.first,
                endDate = heatmapRange.second,
                metric = StatsMetric.Time,
            ),
            characters = buildActivityHeatmap(
                records = dailyRecords,
                startDate = heatmapRange.first,
                endDate = heatmapRange.second,
                metric = StatsMetric.Characters,
            ),
        ).also { computed ->
            synchronized(heatmapCacheLock) {
                this.heatmapCacheKey = heatmapCacheKey
                heatmapCacheValue = computed
            }
        }
        val heatmapTime = heatmaps.time
        val heatmapCharacters = heatmaps.characters

        val trendStart = if (dateScale == StatsDateScale.AllTime) {
            dailyRecords.mapNotNull { eu.kanade.presentation.more.stats.parseStatsDateKey(it.dateKey) }.minOrNull()
                ?: today
        } else {
            periodStart
        }
        val trendEnd = if (dateScale == StatsDateScale.AllTime) today else periodEnd
        val speedTrend = computeReadingSpeedTrend(
            records = dailyRecords,
            startDate = trendStart,
            endDate = trendEnd,
            bucket = speedTrendBucketForScale(dateScale),
        )

        return StatsAnalyticsState(
            dailyRecords = dailyRecords,
            ankiRecords = ankiRecords,
            preferences = preferences,
            metric = metric,
            streaks = streaks,
            goalProgress = goalProgress,
            periodDelta = periodDelta,
            heatmapTime = heatmapTime,
            heatmapCharacters = heatmapCharacters,
            activityMix = computeActivityMix(periodRecords, metric),
            weekdayRhythm = computeWeekdayRhythm(periodRecords),
            readingSpeedTrend = speedTrend,
            highlights = computeHighlights(
                periodRecords = periodRecords,
                allRecords = dailyRecords,
                today = today,
                metric = metric,
                precomputedBestStreak = streaks.bestStreak,
            ),
        )
    }

    fun updateGoal(metric: StatsMetric, target: Int, rolloverHour: Int) {
        statsPreferences.updateGoal(metric, target, rolloverHour)
    }

    private fun getDateRange(scale: StatsDateScale, offset: Int): Pair<LocalDate, LocalDate> {
        val now = LocalDate.now()
        return when (scale) {
            StatsDateScale.Day -> {
                val date = now.plusDays(offset.toLong())
                date to date
            }
            StatsDateScale.Week -> {
                val weekOffset = offset.toLong()
                val start = now.plusWeeks(weekOffset).with(DayOfWeek.MONDAY)
                val end = start.plusDays(6)
                start to end
            }
            StatsDateScale.Month -> {
                val monthOffset = offset.toLong()
                val start = now.plusMonths(monthOffset).withDayOfMonth(1)
                val end = start.plusMonths(1).minusDays(1)
                start to end
            }
            StatsDateScale.Year -> {
                val yearOffset = offset.toLong()
                val start = now.plusYears(yearOffset).withDayOfYear(1)
                val end = start.plusYears(1).minusDays(1)
                start to end
            }
            StatsDateScale.AllTime -> {
                LocalDate.of(2000, 1, 1) to now
            }
        }
    }

    private fun filterSessionsByScale(sessions: List<ReadingSession>, scale: StatsDateScale, offset: Int): List<ReadingSession> {
        if (scale == StatsDateScale.AllTime) return sessions
        val (start, end) = getDateRange(scale, offset)
        val startMillis = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endMillis = end.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

        return sessions.filter {
            it.readAt.time in startMillis until endMillis
        }
    }

    private fun filterNovelStatsByScale(stats: List<Statistics>, scale: StatsDateScale, offset: Int): List<Statistics> {
        if (scale == StatsDateScale.AllTime) return stats
        val (start, end) = getDateRange(scale, offset)
        val startStr = start.toString()
        val endStr = end.toString()
        return stats.filter { it.dateKey in startStr..endStr }
    }

    private fun filterAnkiStatsByScale(stats: List<com.canopus.chimareader.data.AnkiStats>, scale: StatsDateScale, offset: Int): List<com.canopus.chimareader.data.AnkiStats> {
        if (scale == StatsDateScale.AllTime) return stats
        val (start, end) = getDateRange(scale, offset)
        val startStr = start.toString()
        val endStr = end.toString()
        return stats.filter { it.dateKey in startStr..endStr }
    }

    private fun filterMangaStatsByScale(stats: List<com.canopus.chimareader.data.MangaStats>, scale: StatsDateScale, offset: Int): List<com.canopus.chimareader.data.MangaStats> {
        if (scale == StatsDateScale.AllTime) return stats
        val (start, end) = getDateRange(scale, offset)
        val startStr = start.toString()
        val endStr = end.toString()
        return stats.filter { it.dateKey in startStr..endStr }
    }

    private fun filterAnimeStatsByScale(stats: List<AnimeStats>, scale: StatsDateScale, offset: Int): List<AnimeStats> {
        if (scale == StatsDateScale.AllTime) return stats
        val (start, end) = getDateRange(scale, offset)
        val startStr = start.toString()
        val endStr = end.toString()
        return stats.filter { it.dateKey in startStr..endStr }
    }

    private fun calculateStreak(
        mangaStats: List<com.canopus.chimareader.data.MangaStats>,
        novelStats: List<Statistics>,
        animeStats: List<AnimeStats> = emptyList(),
    ): Int {
        val mangaDays = mangaStats.mapNotNull {
            try { LocalDate.parse(it.dateKey) } catch (e: Exception) { null }
        }.toSet()
        val novelDays = novelStats.mapNotNull {
            try { LocalDate.parse(it.dateKey) } catch (e: Exception) { null }
        }.toSet()
        val animeDays = animeStats.mapNotNull {
            try { LocalDate.parse(it.dateKey) } catch (e: Exception) { null }
        }.toSet()

        val allDays = (mangaDays + novelDays + animeDays).sortedDescending()
        if (allDays.isEmpty()) return 0
        
        var streak = 0
        var current = LocalDate.now()
        
        if (!allDays.contains(current)) {
            current = current.minusDays(1)
        }
        
        for (day in allDays) {
            if (day == current) {
                streak++
                current = current.minusDays(1)
            } else if (day.isBefore(current)) {
                break
            }
        }
        return streak
    }

    private fun calculateCompletedCount(
        libraryManga: List<LibraryManga>,
        novels: List<tachiyomi.domain.novel.model.Novel>,
        libraryAnime: List<LibraryAnime>,
        type: StatsType,
    ): Int {
        val mangaCompleted = libraryManga.count {
            it.manga.status.toInt() == SManga.COMPLETED && it.unreadCount == 0L
        }
        val novelCompleted = 0
        val animeCompleted = libraryAnime.count {
            it.anime.status.toInt() == SManga.COMPLETED && it.unseenCount == 0L
        }

        return when (type) {
            StatsType.All -> mangaCompleted + novelCompleted + animeCompleted
            StatsType.Manga -> mangaCompleted
            StatsType.Novels -> novelCompleted
            StatsType.Anime -> animeCompleted
        }
    }

    private fun calculateStartedCount(
        libraryManga: List<LibraryManga>,
        novelStats: List<Statistics>,
        libraryAnime: List<LibraryAnime>,
        type: StatsType,
    ): Int {
        val mangaStarted = libraryManga.count { it.hasStarted }
        val novelStarted = novelStats.map { it.title }.distinct().size
        val animeStarted = libraryAnime.count { it.hasStarted }

        return when (type) {
            StatsType.All -> (libraryManga.filter { it.hasStarted }.map { it.manga.title } + novelStats.map { it.title } + libraryAnime.filter { it.hasStarted }.map { it.anime.title }).distinct().size
            StatsType.Manga -> mangaStarted
            StatsType.Novels -> novelStarted
            StatsType.Anime -> animeStarted
        }
    }

    private suspend fun getMangaTrackMap(libraryManga: List<LibraryManga>): Map<Long, List<Track>> {
        val loggedInTrackerIds = loggedInTrackers.map { it.id }.toHashSet()
        return libraryManga.mapNotNull { manga ->
            val tracks = getTracks.await(manga.id)
                .fastFilter { it.trackerId in loggedInTrackerIds }

            if (tracks.isEmpty()) null else manga.id to tracks
        }.toMap()
    }

    private fun getScoredMangaTrackMap(mangaTrackMap: Map<Long, List<Track>>): Map<Long, List<Track>> {
        return mangaTrackMap.mapNotNull { (mangaId, tracks) ->
            val trackList = tracks.mapNotNull { track ->
                track.takeIf { it.score > 0.0 }
            }
            if (trackList.isEmpty()) return@mapNotNull null
            mangaId to trackList
        }.toMap()
    }

    private fun getTrackMeanScore(scoredMangaTrackMap: Map<Long, List<Track>>): Double {
        return scoredMangaTrackMap
            .map { (_, tracks) ->
                tracks.map(::get10PointScore).average()
            }
            .fastFilter { !it.isNaN() }
            .average()
    }

    private fun get10PointScore(track: Track): Double {
        val service = trackerManager.get(track.trackerId)!!
        return service.get10PointScore(track)
    }

    fun toggleReadManga() {
        _allRead.update { !it }
    }

    fun setDateScale(scale: StatsDateScale) {
        _dateScale.value = scale
        _dateOffset.value = 0
    }

    fun setDateOffset(offset: Int) {
        _dateOffset.value = offset
    }

    fun setStatsType(type: StatsType) {
        _statsType.value = type
    }

    private fun calculateHistoryPoints(
        mangaStats: List<com.canopus.chimareader.data.MangaStats>,
        novelStats: List<Statistics>,
        animeStats: List<AnimeStats>,
        scale: StatsDateScale,
        offset: Int,
    ): List<StatsData.HistoryPoint> {
        val now = LocalDate.now()
        val (start, _) = getDateRange(scale, offset)

        return when (scale) {
            StatsDateScale.Day -> {
                val weekStart = start.with(DayOfWeek.MONDAY)
                (0..6).map { daysIntoWeek ->
                    val date = weekStart.plusDays(daysIntoWeek.toLong())
                    val label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    val value = aggregateForDate(date, mangaStats, novelStats, animeStats)
                    val pOffset = ChronoUnit.DAYS.between(now, date).toInt()
                    StatsData.HistoryPoint(label, value, pOffset)
                }
            }
            StatsDateScale.Week -> {
                val monthStart = start.plusDays(3).withDayOfMonth(1)
                val monthEnd = monthStart.plusMonths(1).minusDays(1)
                val firstMonday = monthStart.with(DayOfWeek.MONDAY)
                val lastMonday = monthEnd.with(DayOfWeek.MONDAY)
                val weeksInMonth = (ChronoUnit.WEEKS.between(firstMonday, lastMonday).toInt() + 1).coerceAtLeast(4)

                (0 until weeksInMonth).map { weeksIntoMonth ->
                    val wStart = firstMonday.plusWeeks(weeksIntoMonth.toLong())
                    val wEnd = wStart.plusDays(6)
                    val label = "W${wStart.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
                    val value = aggregateForRange(wStart, wEnd, mangaStats, novelStats, animeStats)
                    val pOffset = ChronoUnit.WEEKS.between(
                        now.with(DayOfWeek.MONDAY),
                        wStart
                    ).toInt()
                    StatsData.HistoryPoint(label, value, pOffset)
                }
            }
            StatsDateScale.Month -> {
                val yearStart = start.withDayOfYear(1)
                (0..11).map { monthsIntoYear ->
                    val mDate = yearStart.plusMonths(monthsIntoYear.toLong())
                    val label = mDate.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    val value = aggregateForMonth(mDate, mangaStats, novelStats, animeStats)
                    val pOffset = ChronoUnit.MONTHS.between(
                        now.withDayOfMonth(1),
                        mDate.withDayOfMonth(1)
                    ).toInt()
                    StatsData.HistoryPoint(label, value, pOffset)
                }
            }
            StatsDateScale.Year, StatsDateScale.AllTime -> {
                (0..4).reversed().map { yearsAgo ->
                    val yDate = now.minusYears(yearsAgo.toLong())
                    val label = yDate.year.toString()
                    val yStart = yDate.withDayOfYear(1)
                    val yEnd = yDate.withDayOfYear(yDate.lengthOfYear())
                    val value = aggregateForRange(yStart, yEnd, mangaStats, novelStats, animeStats)
                    val pOffset = -yearsAgo
                    StatsData.HistoryPoint(label, value, pOffset)
                }
            }
        }
    }

    private fun aggregateForDate(
        date: LocalDate,
        mangaStats: List<com.canopus.chimareader.data.MangaStats>,
        novelStats: List<Statistics>,
        animeStats: List<AnimeStats>,
    ): Long {
        val dateKey = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        val mangaValue = mangaStats
            .filter { it.dateKey == dateKey }
            .sumOf { it.readingTime }

        val novelValue = novelStats
            .filter { it.dateKey == dateKey }
            .sumOf { (it.readingTime * 1000).toLong() }

        val animeValue = animeStats
            .filter { it.dateKey == dateKey }
            .sumOf { it.watchTime }

        return mangaValue + novelValue + animeValue
    }

    private fun aggregateForRange(
        start: LocalDate,
        end: LocalDate,
        mangaStats: List<com.canopus.chimareader.data.MangaStats>,
        novelStats: List<Statistics>,
        animeStats: List<AnimeStats>,
    ): Long {
        val startStr = start.toString()
        val endStr = end.toString()

        val mangaValue = mangaStats
            .filter { it.dateKey in startStr..endStr }
            .sumOf { it.readingTime }

        val novelValue = novelStats
            .filter { it.dateKey in startStr..endStr }
            .sumOf { (it.readingTime * 1000).toLong() }

        val animeValue = animeStats
            .filter { it.dateKey in startStr..endStr }
            .sumOf { it.watchTime }

        return mangaValue + novelValue + animeValue
    }

    private fun aggregateForMonth(
        monthDate: LocalDate,
        mangaStats: List<com.canopus.chimareader.data.MangaStats>,
        novelStats: List<Statistics>,
        animeStats: List<AnimeStats>,
    ): Long {
        val yearMonth = YearMonth.from(monthDate)

        val mangaValue = mangaStats
            .filter { s ->
                try {
                    val entryDate = LocalDate.parse(s.dateKey)
                    YearMonth.from(entryDate) == yearMonth
                } catch (e: Exception) {
                    false
                }
            }
            .sumOf { it.readingTime }

        val novelValue = novelStats
            .filter { s ->
                try {
                    val entryDate = LocalDate.parse(s.dateKey)
                    YearMonth.from(entryDate) == yearMonth
                } catch (e: Exception) {
                    false
                }
            }
            .sumOf { (it.readingTime * 1000).toLong() }

        val animeValue = animeStats
            .filter { s ->
                try {
                    val entryDate = LocalDate.parse(s.dateKey)
                    YearMonth.from(entryDate) == yearMonth
                } catch (e: Exception) {
                    false
                }
            }
            .sumOf { it.watchTime }

        return mangaValue + novelValue + animeValue
    }
}
