package eu.kanade.tachiyomi.ui.stats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.stats.StatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.data.StatsType
import eu.kanade.presentation.more.stats.formatStatsCsv
import eu.kanade.presentation.more.stats.formatStatsJson
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.stringResource as contextStringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

class StatsScreen(
    private val titleId: String? = null,
    private val isNovel: Boolean = false,
    private val isAnime: Boolean = false,
    private val titleName: String? = null,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        val screenModel = rememberScreenModel {
            StatsScreenModel(titleId = titleId, isNovel = isNovel, isAnime = isAnime, titleName = titleName)
        }
        val state by screenModel.state.collectAsState()
        val allRead by screenModel.allRead.collectAsState()
        val latestState by rememberUpdatedState(state)
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        fun writeExport(uri: android.net.Uri?, format: () -> String) {
            if (uri == null) return
            scope.launch {
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        val content = format()
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                            writer.write(content)
                        } ?: error("Unable to open export stream")
                    }.isSuccess
                }
                context.toast(
                    if (success) {
                        context.contextStringResource(KMR.strings.stats_export_success)
                    } else {
                        context.contextStringResource(KMR.strings.stats_export_failed)
                    },
                )
            }
        }

        val csvExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            if (uri != null) {
                val records = (latestState as? StatsScreenState.Success)?.analytics?.dailyRecords.orEmpty()
                writeExport(uri) { formatStatsCsv(records) }
            }
        }
        val jsonExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                val records = (latestState as? StatsScreenState.Success)?.analytics?.dailyRecords.orEmpty()
                writeExport(uri) { formatStatsJson(records) }
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = titleName ?: stringResource(MR.strings.label_stats),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    // SY -->
                    actions = {
                        AppBarActions(
                            persistentListOf<AppBar.AppBarAction>().builder().apply {
                                if (titleId == null) {
                                    add(
                                        AppBar.OverflowAction(
                                            title = if (allRead) {
                                                stringResource(SYMR.strings.ignore_non_library_entries)
                                            } else {
                                                stringResource(SYMR.strings.include_all_read_entries)
                                            },
                                            onClick = screenModel::toggleReadManga,
                                        ),
                                    )
                                }
                                add(
                                    AppBar.OverflowAction(
                                        title = stringResource(KMR.strings.stats_export_csv),
                                        onClick = {
                                            val records = (latestState as? StatsScreenState.Success)
                                                ?.analytics?.dailyRecords.orEmpty()
                                            if (records.isEmpty()) {
                                                context.toast(KMR.strings.stats_export_empty)
                                            } else {
                                                csvExporter.launch(
                                                    context.contextStringResource(KMR.strings.stats_export_csv_filename),
                                                )
                                            }
                                        },
                                    ),
                                )
                                add(
                                    AppBar.OverflowAction(
                                        title = stringResource(KMR.strings.stats_export_json),
                                        onClick = {
                                            val records = (latestState as? StatsScreenState.Success)
                                                ?.analytics?.dailyRecords.orEmpty()
                                            if (records.isEmpty()) {
                                                context.toast(KMR.strings.stats_export_empty)
                                            } else {
                                                jsonExporter.launch(
                                                    context.contextStringResource(KMR.strings.stats_export_json_filename),
                                                )
                                            }
                                        },
                                    ),
                                )
                            }.build(),
                        )
                    },
                    // SY <--
                )
            },
        ) { paddingValues ->
            if (state is StatsScreenState.Loading) {
                LoadingScreen()
                return@Scaffold
            }

            StatsScreenContent(
                state = state as? StatsScreenState.Success ?: return@Scaffold,
                paddingValues = paddingValues,
                onDateScaleSelect = screenModel::setDateScale,
                onDateOffsetChange = screenModel::setDateOffset,
                onStatsTypeSelect = screenModel::setStatsType,
                onProfileSelect = screenModel::setProfileFilter,
                allRead = allRead,
                isSingleTitle = titleId != null,
                titleName = titleName,
                onLibraryCardClick = if (titleId == null) {
                    {
                        val successState = state as? StatsScreenState.Success ?: return@StatsScreenContent
                        navigator.push(
                            StatsTitlesScreen(
                                activeProfileId = successState.activeProfileId,
                                allRead = allRead,
                                statsType = successState.statsType
                            )
                        )
                    }
                } else null,
                onUpdateGoal = screenModel::updateGoal,
            )
        }
    }
}
