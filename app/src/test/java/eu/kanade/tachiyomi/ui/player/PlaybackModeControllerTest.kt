package eu.kanade.tachiyomi.ui.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaybackModeControllerTest {

    @Test
    fun `normal mode never skips or pauses`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(
                mode = PlaybackMode.Normal,
                hasPrimaryTrack = true,
                paused = false,
                seeking = false,
                rawText = "Hello",
                rawStart = 1.0,
                rawEnd = 3.0,
                nowMs = 1_000L,
            ),
        )
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(
                mode = PlaybackMode.Normal,
                hasPrimaryTrack = true,
                paused = false,
                seeking = false,
                rawText = "",
                rawStart = null,
                rawEnd = null,
                nowMs = 3_000L,
            ),
        )
    }

    @Test
    fun `condensed skips on subtitle to gap and respects cooldown`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        // Cue 1 starts -> no action
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 1", 1.0, 2.0, 1_000L),
        )
        // Cue 1 ends into gap -> skip
        assertEquals(
            PlaybackModeAction.SkipToNextSubtitle,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 2_000L),
        )
        // Cue 2 starts and ends within cooldown -> suppressed
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 2", 2.1, 2.2, 2_100L),
        )
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 2_250L),
        )
        // Cue 3 starts and ends after cooldown -> skip again
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 3", 3.0, 4.0, 2_400L),
        )
        assertEquals(
            PlaybackModeAction.SkipToNextSubtitle,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 2_500L),
        )
    }

    @Test
    fun `condensed does not skip on back to back subtitles`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 1", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 2", 2.0, 3.5, 2_000L),
        )
    }

    @Test
    fun `condensed is suppressed when paused seeking or without primary track`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        // Paused
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 1", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, true, false, "", null, null, 2_000L),
        )

        // Seeking
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 2", 3.0, 4.0, 3_000L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, true, "", null, null, 4_000L),
        )

        // No primary track
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 3", 5.0, 6.0, 5_000L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, false, false, false, "", null, null, 6_000L),
        )
    }

    @Test
    fun `auto pause triggers on subtitle to gap and back to back transitions`() {
        val controller = PlaybackModeController()

        // Subtitle -> gap
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 1", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 2_000L),
        )

        // Subtitle A -> Subtitle B (0ms gap)
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 2", 3.0, 4.0, 3_000L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 3", 4.0, 5.0, 4_000L),
        )
    }

    @Test
    fun `auto pause does not re-pause on same cue after resume or metadata only updates`() {
        val controller = PlaybackModeController()

        // Cue A starts and transitions to Cue B (MPV sends sub-text first, then sub-start, then sub-end)
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line A", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line B", 1.0, 2.0, 2_000L),
        )
        // Resume playback while sub-start / sub-end catch up for Line B
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line B", 2.0, 2.0, 2_500L),
        )
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line B", 2.0, 3.5, 2_510L),
        )

        // Duplicate gap event for already paused Cue A must not re-pause
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line A", 1.0, 2.0, 3_000L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 3_100L),
        )
    }

    @Test
    fun `reset clears active cue cooldown and last auto paused cue`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        // Auto-pause on Line 1
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 1", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 2_000L),
        )

        // Reset allows Line 1 to auto-pause again after seek/track change
        controller.reset()
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 1", 1.0, 2.0, 2_100L),
        )
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 2_200L),
        )

        // Reset also clears Condensed cooldown
        controller.reset()
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 2", 3.0, 4.0, 3_000L)
        assertEquals(
            PlaybackModeAction.SkipToNextSubtitle,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 3_050L),
        )
        controller.reset()
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 3", 5.0, 6.0, 3_100L)
        assertEquals(
            PlaybackModeAction.SkipToNextSubtitle,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 3_150L),
        )
    }

    @Test
    fun `resetOnSeek clears cue state while preserving condensed cooldown`() {
        val controller = PlaybackModeController(skipCooldownMs = 300L)

        // Condensed skip starts cooldown
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 1", 1.0, 2.0, 1_000L)
        assertEquals(
            PlaybackModeAction.SkipToNextSubtitle,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 2_000L),
        )

        // External seek clears active cue without clearing skip cooldown
        controller.resetOnSeek()
        controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "Line 2", 2.1, 2.2, 2_100L)
        assertEquals(
            PlaybackModeAction.None,
            controller.onSubtitleCue(PlaybackMode.Condensed, true, false, false, "", null, null, 2_200L),
        )

        // Auto-Pause cue identity IS cleared by resetOnSeek so replayed line pauses again
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 3", 3.0, 4.0, 3_000L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 4_000L),
        )
        controller.resetOnSeek()
        controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "Line 3", 3.0, 4.0, 4_100L)
        assertEquals(
            PlaybackModeAction.PauseAtSubtitleEnd,
            controller.onSubtitleCue(PlaybackMode.AutoPause, true, false, false, "", null, null, 4_200L),
        )
    }
}
