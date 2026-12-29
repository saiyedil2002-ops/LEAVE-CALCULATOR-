package com.example.domain

import java.util.Calendar
import java.util.Locale

enum class Weekday(val shortLabel: String, val fullName: String) {
    MONDAY("Mon", "Monday"),
    TUESDAY("Tue", "Tuesday"),
    WEDNESDAY("Wed", "Wednesday"),
    THURSDAY("Thu", "Thursday"),
    FRIDAY("Fri", "Friday"),
    SATURDAY("Sat", "Saturday"),
    SUNDAY("Sun", "Sunday");
}

/**
 * Immutable proleptic Gregorian calendar date safe across Android API 24–37 and JVM unit tests
 * without requiring core library desugaring or timezone conversion quirks.
 */
data class LeaveDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..daysInMonth(year, month)
) : Comparable<LeaveDate> {

    init {
        require(year in 1900..2200) { "Year out of supported range: $year" }
        require(month in 1..12) { "Invalid month: $month" }
        require(day in 1..daysInMonth(year, month)) { "Invalid day $day for $year-$month" }
    }

    val dayOfWeek: Weekday
        get() {
            // Howard Hinnant civil-from-days epoch offset: 1970-01-01 was Thursday (index 3)
            val days = toEpochDay()
            val idx = ((days + 3) % 7 + 7) % 7
            return Weekday.entries[idx.toInt()]
        }

    val isSunday: Boolean get() = dayOfWeek == Weekday.SUNDAY
    val isSaturday: Boolean get() = dayOfWeek == Weekday.SATURDAY

    fun plusDays(days: Long): LeaveDate = fromEpochDay(toEpochDay() + days)

    fun plusDays(days: Int): LeaveDate = plusDays(days.toLong())

    fun minusDays(days: Long): LeaveDate = plusDays(-days)

    fun daysUntil(other: LeaveDate): Long = other.toEpochDay() - this.toEpochDay()

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toDisplayString(): String =
        String.format(Locale.US, "%02d %s %04d", day, monthShortName(month), year)

    fun toShortDisplay(): String =
        String.format(Locale.US, "%02d %s", day, monthShortName(month))

    fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    override fun compareTo(other: LeaveDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    companion object {
        private val MONTH_SHORT = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        private val MONTH_FULL = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> throw IllegalArgumentException("Invalid month: $month")
        }

        fun monthShortName(month: Int): String = MONTH_SHORT[(month - 1).coerceIn(0, 11)]

        fun monthFullName(month: Int): String = MONTH_FULL[(month - 1).coerceIn(0, 11)]

        fun fromEpochDay(zInput: Long): LeaveDate {
            val z = zInput + 719468L
            val era = (if (z >= 0) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            var y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + if (mp < 10L) 3L else -9L
            if (m <= 2L) y += 1L
            return LeaveDate(y.toInt(), m.toInt(), d.toInt())
        }

        fun parseIso(iso: String): LeaveDate? {
            val parts = iso.trim().split("-")
            if (parts.size != 3) return null
            return runCatching {
                LeaveDate(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
            }.getOrNull()
        }

        fun today(): LeaveDate {
            val cal = Calendar.getInstance()
            return LeaveDate(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}
