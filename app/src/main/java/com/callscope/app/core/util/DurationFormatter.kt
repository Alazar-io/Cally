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
}
