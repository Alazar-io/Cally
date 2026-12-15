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

    @Test
    fun `formats wellbeing spaced duration and explicit unit axis scale`() {
        assertEquals("0 m", DurationFormatter.formatSpacedHoursMinutes(0L))
        assertEquals("45 s", DurationFormatter.formatSpacedHoursMinutes(45L))
        assertEquals("37 m", DurationFormatter.formatSpacedHoursMinutes(2_220L))
        assertEquals("9 h 35 m", DurationFormatter.formatSpacedHoursMinutes(9 * 3600L + 35 * 60L))

        val minsScale = DurationFormatter.computeDurationAxisScale(1_800L) // 30m
        assertEquals("30 m", minsScale.upperLabel)
        assertEquals("10 m", minsScale.lowerLabel)

        val hoursScale = DurationFormatter.computeDurationAxisScale(43_200L) // 12h
        assertEquals("15 h", hoursScale.upperLabel)
        assertEquals("10 h", hoursScale.midLabel)
        assertEquals("5 h", hoursScale.lowerLabel)
    }

    @Test
    fun `formats hours into readable AM PM clock labels`() {
        assertEquals("12 AM", DurationFormatter.formatHourAmPm(0))
        assertEquals("6 AM", DurationFormatter.formatHourAmPm(6))
        assertEquals("12 PM", DurationFormatter.formatHourAmPm(12))
        assertEquals("9 PM", DurationFormatter.formatHourAmPm(21))

        assertEquals("12a", DurationFormatter.formatHourAxisCompact(0))
        assertEquals("3p", DurationFormatter.formatHourAxisCompact(15))

        assertEquals("12 AM – 1 AM", DurationFormatter.formatHourWindowAmPm(0))
        assertEquals("11 PM – 12 AM", DurationFormatter.formatHourWindowAmPm(23))
    }
}
