package com.mehdi.precisionclicker

import java.util.Calendar

object ClockMath {

    /**
     * Parses HH:mm:ss.SSS into milliseconds since midnight.
     */
    fun parseTargetTimeOfDayMillis(text: String): Long {
        val trimmed = text.trim()
        require(trimmed.matches(Regex("""\d{2}:\d{2}:\d{2}\.\d{3}"""))) {
            "Expected format HH:mm:ss.SSS (e.g. 14:30:00.500)"
        }

        val parts = trimmed.split(":", ".")
        val hours = parts[0].toLong()
        val minutes = parts[1].toLong()
        val seconds = parts[2].toLong()
        val millis = parts[3].toLong()

        require(hours in 0..23) { "Hours must be 00..23" }
        require(minutes in 0..59) { "Minutes must be 00..59" }
        require(seconds in 0..59) { "Seconds must be 00..59" }
        require(millis in 0..999) { "Millis must be 000..999" }

        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + millis
    }

    /**
     * Finds the next timestamp matching target milliseconds-since-midnight.
     * If the time already passed today, schedules for tomorrow.
     */
    fun computeTargetEpochMillis(
        targetTimeOfDayMillis: Long,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowEpochMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        var candidate = cal.timeInMillis + targetTimeOfDayMillis
        if (candidate <= nowEpochMillis) {
            candidate += 24L * 60L * 60L * 1000L
        }
        return candidate
    }

    /**
     * Maps target epoch time to system monotonic nano timeline.
     */
    fun targetEpochToElapsedRealtimeNanos(
        targetEpochMillis: Long,
        nowEpochMillis: Long = System.currentTimeMillis(),
        nowElapsedNanos: Long = System.nanoTime()
    ): Long {
        val deltaMillis = targetEpochMillis - nowEpochMillis
        return nowElapsedNanos + deltaMillis * 1_000_000L
    }
}
