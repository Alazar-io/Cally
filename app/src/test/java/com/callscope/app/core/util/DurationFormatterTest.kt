package com.callscope.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun `formats zero and negative durations as 0s`() {
        assertEquals("0s", DurationFormatter.formatSeconds(0L))
        assertEquals("0s", DurationFormatter.formatSeconds(-5L))
    }

    @Test
    fun `formats seconds minutes and hours cleanly`() {
        assertEquals("42s", DurationFormatter.formatSeconds(42L))
        assertEquals("2m 5s", DurationFormatter.formatSeconds(125L))
        assertEquals("1h 1m 1s", DurationFormatter.formatSeconds(3661L))
    }
}
