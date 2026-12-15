package com.example.spamblocker.domain

/**
 * Pure schedule window helper for automatic daytime or overnight filtering ranges.
 */
data class ScheduleWindow(
    val enabled: Boolean = false,
    val startHour: Int = DEFAULT_START_HOUR,
    val endHour: Int = DEFAULT_END_HOUR,
) {
    val safeStartHour: Int get() = clampHour(startHour)
    val safeEndHour: Int get() = clampHour(endHour)

    /**
     * Checks whether [hour24] (0..23) falls within [safeStartHour, safeEndHour).
     * Supports both daytime windows (e.g. 7..19) and overnight windows (e.g. 22..6).
     */
    fun isActiveAt(hour24: Int): Boolean {
        val h = clampHour(hour24)
        val s = safeStartHour
        val e = safeEndHour
        return when {
            s == e -> true
            s < e -> h in s until e
            else -> h >= s || h < e
        }
    }

    companion object {
        const val DEFAULT_START_HOUR = 7
        const val DEFAULT_END_HOUR = 19

        fun clampHour(hour: Int): Int = hour.coerceIn(0, 23)
    }
}
