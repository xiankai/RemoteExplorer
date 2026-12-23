package com.bespectacledcyborg.remoteexplorer.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.activity.result.ActivityResult
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExternalLaunchTest {
    private fun returned(code: Int, data: Intent?) = ActivityResult(code, data)

    @Test
    fun `reads where the player stopped`() {
        val data = Intent().putExtra("extra_position", 42_000L).putExtra("extra_duration", 100_000L)

        assertEquals(StoppedAt(42_000, 100_000), returned(Activity.RESULT_OK, data).stoppedAt())
    }

    @Test
    fun `reads a position sent as an int`() {
        val data = Intent().putExtra("extra_position", 42_000).putExtra("extra_duration", 100_000)

        assertEquals(StoppedAt(42_000, 100_000), returned(Activity.RESULT_OK, data).stoppedAt())
    }

    @Test
    fun `a player that reports nothing records nothing`() {
        assertNull(returned(Activity.RESULT_CANCELED, null).stoppedAt())
        assertNull(returned(Activity.RESULT_OK, null).stoppedAt())
        assertNull(returned(Activity.RESULT_OK, Intent().putExtra("extra_position", 5L)).stoppedAt())
    }

    @Test
    fun `a failed playback records nothing`() {
        val data = Intent().putExtra("extra_position", 0L).putExtra("extra_duration", 100_000L)

        assertNull(returned(3, data).stoppedAt())
    }

    @Test
    fun `asks the player to start where it should`() {
        assertFalse(Intent().startingAt(PlaybackStart.PlayerDecides).hasExtra("position"))
        assertFalse(Intent().startingAt(PlaybackStart.PlayerDecides).hasExtra("from_start"))
        assertTrue(Intent().startingAt(PlaybackStart.FromStart).getBooleanExtra("from_start", false))
        assertEquals(42_000L, Intent().startingAt(PlaybackStart.At(42_000)).getLongExtra("position", -1))
    }
}
