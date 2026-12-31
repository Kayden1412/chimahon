package eu.kanade.tachiyomi.ui.stats

import eu.kanade.presentation.more.stats.StatsMetric
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import kotlin.math.roundToInt

class StatsPreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun goalMetric() = preferenceStore.getEnum("pref_stats_goal_metric", StatsMetric.Time)

    fun goalMinutes() = preferenceStore.getInt("pref_stats_goal_minutes", DEFAULT_GOAL_MINUTES)

    fun goalCharacters() = preferenceStore.getInt("pref_stats_goal_characters", DEFAULT_GOAL_CHARACTERS)

    fun rolloverHour() = preferenceStore.getInt("pref_stats_rollover_hour", DEFAULT_ROLLOVER_HOUR)

    fun updateGoal(metric: StatsMetric, target: Int, rolloverHour: Int) {
        goalMetric().set(metric)
        when (metric) {
            StatsMetric.Time -> goalMinutes().set(normalizeMinutes(target))
            StatsMetric.Characters -> goalCharacters().set(normalizeCharacters(target))
        }
        this.rolloverHour().set(normalizeRolloverHour(rolloverHour))
    }

    companion object {
        const val MIN_GOAL_MINUTES = 5
        const val MAX_GOAL_MINUTES = 720
        const val GOAL_MINUTES_STEP = 5
        const val DEFAULT_GOAL_MINUTES = 30

        const val MIN_GOAL_CHARACTERS = 500
        const val MAX_GOAL_CHARACTERS = 200_000
        const val GOAL_CHARACTERS_STEP = 500
        const val DEFAULT_GOAL_CHARACTERS = 10_000

        const val MIN_ROLLOVER_HOUR = 0
        const val MAX_ROLLOVER_HOUR = 5
        const val DEFAULT_ROLLOVER_HOUR = 0

        fun normalizeMinutes(value: Int): Int = snapToStep(
            value = value,
            min = MIN_GOAL_MINUTES,
            max = MAX_GOAL_MINUTES,
            step = GOAL_MINUTES_STEP,
        )

        fun normalizeCharacters(value: Int): Int = snapToStep(
            value = value,
            min = MIN_GOAL_CHARACTERS,
            max = MAX_GOAL_CHARACTERS,
            step = GOAL_CHARACTERS_STEP,
        )

        fun normalizeRolloverHour(value: Int): Int = value.coerceIn(MIN_ROLLOVER_HOUR, MAX_ROLLOVER_HOUR)

        private fun snapToStep(value: Int, min: Int, max: Int, step: Int): Int {
            val clamped = value.coerceIn(min, max)
            val snapped = ((clamped - min).toDouble() / step).roundToInt() * step + min
            return snapped.coerceIn(min, max)
        }
    }
}
