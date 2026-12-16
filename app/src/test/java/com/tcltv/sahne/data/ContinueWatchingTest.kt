package com.tcltv.sahne.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueWatchingTest {

    private fun entry(positionMs: Long, durationMs: Long) = LastPlayed(
        packageName = "com.example.player",
        title = "Example",
        subtitle = null,
        artworkPath = null,
        artworkIsSquare = false,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = 1L,
    )

    @Test
    fun unfinishedItemHasProgressAndStaysResumable() {
        val item = entry(300_000, 1_800_000)
        assertEquals(300_000f / 1_800_000f, item.progress!!, 0.0001f)
        assertTrue(item.isResumable())
    }

    @Test
    fun itemWatchedToTheEndIsNotResumable() {
        assertFalse(entry(1_800_000, 1_800_000).isResumable())
        assertFalse(entry(1_795_000, 1_800_000).isResumable())
        assertTrue(entry(1_700_000, 1_800_000).isResumable())
    }

    @Test
    fun itemWithoutKnownLengthHasNoProgressAndStaysResumable() {
        val unknownDuration = entry(120_000, -1)
        assertNull(unknownDuration.progress)
        assertTrue(unknownDuration.isResumable())

        val nextEpisode = entry(-1, -1)
        assertNull(nextEpisode.progress)
        assertTrue(nextEpisode.isResumable())
    }
}
