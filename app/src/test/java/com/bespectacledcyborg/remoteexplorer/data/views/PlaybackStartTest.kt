package com.bespectacledcyborg.remoteexplorer.data.views

import com.bespectacledcyborg.remoteexplorer.data.db.FileView
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackStartTest {
    private fun stoppedAt(position: Long?, duration: Long?) =
        FileView(1, "clips", "a.mp4", resumePositionMillis = position, resumeDurationMillis = duration)

    @Test
    fun `a file never played lets the player decide`() {
        assertEquals(PlaybackStart.PlayerDecides, PlaybackStart.of(null))
        assertEquals(PlaybackStart.PlayerDecides, PlaybackStart.of(stoppedAt(null, null)))
    }

    @Test
    fun `a play stopped midway resumes there`() {
        assertEquals(PlaybackStart.At(42_000), PlaybackStart.of(stoppedAt(42_000, 100_000)))
    }

    @Test
    fun `a play that reached the end starts over`() {
        assertEquals(PlaybackStart.FromStart, PlaybackStart.of(stoppedAt(100_000, 100_000)))
        assertEquals(PlaybackStart.FromStart, PlaybackStart.of(stoppedAt(95_000, 100_000)))
    }

    @Test
    fun `a play stopped at zero starts over`() {
        assertEquals(PlaybackStart.FromStart, PlaybackStart.of(stoppedAt(0, 100_000)))
    }

    @Test
    fun `an unknown duration lets the player decide`() {
        assertEquals(PlaybackStart.PlayerDecides, PlaybackStart.of(stoppedAt(5_000, 0)))
        assertEquals(PlaybackStart.PlayerDecides, PlaybackStart.of(stoppedAt(5_000, -1)))
    }
}
