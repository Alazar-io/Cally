package com.callscope.app.core.util

import kotlin.math.ceil

data class DurationAxisScale(
    val maxValueSeconds: Long,
    val upperLabel: String,
    val midLabel: String,
    val lowerLabel: String,
)

/**
 * Formats call durations (in whole seconds) into concise human-readable text
 * and builds explicit unit-labeled Y-axis scales (hours / minutes / seconds) for charts.
 */
object DurationFormatter {

    fun formatSeconds(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0s"
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    /**
     * Clean editorial duration format matching Samsung Wellbeing style (e.g. "9 h 35 m", "42 m").
     */
    fun formatSpacedHoursMinutes(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0 m"
        if (totalSeconds < 60L) return "${totalSeconds} s"
        val roundedMinutes = (totalSeconds + 30L) / 60L
        val hours = roundedMinutes / 60L
        val minutes = roundedMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "$hours h $minutes m"
            hours > 0L -> "$hours h"
            else -> "$minutes m"
        }
    }

    fun computeDurationAxisScale(maxSeconds: Long): DurationAxisScale {
        if (maxSeconds <= 60L) {
            val step = when {
                maxSeconds <= 15L -> 5L
                maxSeconds <= 30L -> 10L
                else -> 20L
            }
            val top = step * 3L
            return DurationAxisScale(
                maxValueSeconds = top,
                upperLabel = "${top} s",
                midLabel = "${step * 2} s",
                lowerLabel = "$step s",
            )
        }

        if (maxSeconds < 3600L) {
            val maxMins = ceil(maxSeconds / 60.0).toLong().coerceAtLeast(3L)
            val stepMins = when {
                maxMins <= 3L -> 1L
                maxMins <= 6L -> 2L
                maxMins <= 15L -> 5L
                maxMins <= 30L -> 10L
                maxMins <= 45L -> 15L
                else -> 20L
            }
            val topMins = stepMins * 3L
            return DurationAxisScale(
                maxValueSeconds = topMins * 60L,
                upperLabel = "$topMins m",
                midLabel = "${stepMins * 2} m",
                lowerLabel = "$stepMins m",
            )
        }

        val maxHours = ceil(maxSeconds / 3600.0).toLong().coerceAtLeast(3L)
        val stepHours = when {
            maxHours <= 3L -> 1L
            maxHours <= 6L -> 2L
            maxHours <= 15L -> 5L
            else -> ceil(maxHours / 3.0).toLong()
        }
        val topHours = stepHours * 3L
        return DurationAxisScale(
            maxValueSeconds = topHours * 3600L,
            upperLabel = "$topHours h",
            midLabel = "${stepHours * 2} h",
            lowerLabel = "$stepHours h",
        )
    }

    /** Formats 0..23 as readable 12-hour AM/PM clock hour (e.g., 0 -> "12 AM", 15 -> "3 PM"). */
    fun formatHourAmPm(hour: Int): String {
        val normalized = ((hour % 24) + 24) % 24
        val period = if (normalized < 12) "AM" else "PM"
        val display = when (val h12 = normalized % 12) {
            0 -> 12
            else -> h12
        }
        return "$display $period"
    }

    /** Compact axis tick for dense 24h charts (e.g., "12a", "6a", "12p", "6p", "11p"). */
    fun formatHourAxisCompact(hour: Int): String {
        val normalized = ((hour % 24) + 24) % 24
        val suffix = if (normalized < 12) "a" else "p"
        val display = when (val h12 = normalized % 12) {
            0 -> 12
            else -> h12
        }
        return "$display$suffix"
    }

    /** Human-friendly 1-hour slot label (e.g., "3 AM – 4 AM", "11 PM – 12 AM"). */
    fun formatHourWindowAmPm(hour: Int): String {
        val start = formatHourAmPm(hour)
        val end = formatHourAmPm((hour + 1) % 24)
        return "$start – $end"
    }
}
