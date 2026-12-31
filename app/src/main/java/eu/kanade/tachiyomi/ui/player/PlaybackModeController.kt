package eu.kanade.tachiyomi.ui.player

data class SubtitleCueKey(
    val text: String,
    val start: Double?,
    val end: Double?,
)

sealed interface PlaybackModeAction {
    data object None : PlaybackModeAction
    data object SkipToNextSubtitle : PlaybackModeAction
    data object PauseAtSubtitleEnd : PlaybackModeAction
}

/**
 * Pure state machine for jidoujisho-style subtitle playback modes.
 * Kept free of Android/MPV dependencies so transition rules are unit-testable.
 */
class PlaybackModeController(
    private val skipCooldownMs: Long = DEFAULT_SKIP_COOLDOWN_MS,
) {
    private var activeCue: SubtitleCueKey? = null
    private var lastAutoPausedCue: SubtitleCueKey? = null
    private var lastSkipAtMs: Long? = null

    fun onSubtitleCue(
        mode: PlaybackMode,
        hasPrimaryTrack: Boolean,
        paused: Boolean,
        seeking: Boolean,
        rawText: String,
        rawStart: Double?,
        rawEnd: Double?,
        nowMs: Long,
    ): PlaybackModeAction {
        val nextCue = toCueKey(rawText, rawStart, rawEnd)
        val prevCue = activeCue

        val canAct = hasPrimaryTrack && !paused && !seeking && mode != PlaybackMode.Normal
        if (!canAct) {
            activeCue = nextCue
            return PlaybackModeAction.None
        }

        if (prevCue == null) {
            activeCue = nextCue
            return PlaybackModeAction.None
        }

        // Active subtitle ended into a gap/silence.
        if (nextCue == null) {
            activeCue = null
            return when (mode) {
                PlaybackMode.Normal -> PlaybackModeAction.None
                PlaybackMode.Condensed -> emitCondensedSkip(nowMs)
                PlaybackMode.AutoPause -> emitAutoPause(prevCue)
            }
        }

        // Ignore metadata-only updates (e.g. MPV emitting sub-start before sub-end)
        // for the same subtitle cue unless both text changed or both start and end shifted.
        val textChanged = nextCue.text != prevCue.text
        val timingChanged = prevCue.start != null &&
            nextCue.start != null &&
            prevCue.end != null &&
            nextCue.end != null &&
            nextCue.start != prevCue.start &&
            nextCue.end != prevCue.end

        activeCue = nextCue

        if (!textChanged && !timingChanged) {
            return PlaybackModeAction.None
        }

        // Back-to-back subtitle transition with no gap:
        // Auto-Pause still pauses once at the cue boundary; Condensed plays straight through.
        return when (mode) {
            PlaybackMode.AutoPause -> emitAutoPause(prevCue)
            PlaybackMode.Normal,
            PlaybackMode.Condensed,
            -> PlaybackModeAction.None
        }
    }

    fun reset() {
        activeCue = null
        lastAutoPausedCue = null
        lastSkipAtMs = null
    }

    /**
     * Clears active and last auto-paused cue state on seek events while keeping
     * the Condensed skip cooldown intact so rapid seeks cannot double-skip.
     */
    fun resetOnSeek() {
        activeCue = null
        lastAutoPausedCue = null
    }

    private fun emitCondensedSkip(nowMs: Long): PlaybackModeAction {
        val lastSkip = lastSkipAtMs
        if (lastSkip != null && nowMs - lastSkip < skipCooldownMs) {
            return PlaybackModeAction.None
        }
        lastSkipAtMs = nowMs
        return PlaybackModeAction.SkipToNextSubtitle
    }

    private fun emitAutoPause(endedCue: SubtitleCueKey): PlaybackModeAction {
        if (endedCue == lastAutoPausedCue) {
            return PlaybackModeAction.None
        }
        lastAutoPausedCue = endedCue
        return PlaybackModeAction.PauseAtSubtitleEnd
    }

    private fun toCueKey(rawText: String, rawStart: Double?, rawEnd: Double?): SubtitleCueKey? {
        val normalizedText = rawText.trim()
        if (normalizedText.isEmpty()) return null
        return SubtitleCueKey(
            text = normalizedText,
            start = rawStart?.takeIf { it.isFinite() },
            end = rawEnd?.takeIf { it.isFinite() },
        )
    }

    companion object {
        const val DEFAULT_SKIP_COOLDOWN_MS = 300L
    }
}
