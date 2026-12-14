package com.mercury.yktwx.platform

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

val ShanghaiTimeZone: TimeZone = TimeZone.of("Asia/Shanghai")

fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun currentInstant(): Instant = Clock.System.now()

expect fun monotonicMillis(): Long

fun currentLocalDate(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
    Clock.System.now().toLocalDateTime(zone).date

fun currentLocalDateTime(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
    Clock.System.now().toLocalDateTime(zone)

fun LocalDateTime.formatCompactTimestamp(): String = buildString(14) {
    append(year.toString().padStart(4, '0'))
    append(month.number.toString().padStart(2, '0'))
    append(day.toString().padStart(2, '0'))
    append(hour.toString().padStart(2, '0'))
    append(minute.toString().padStart(2, '0'))
    append(second.toString().padStart(2, '0'))
}

fun parseStrictDateTime(value: String): LocalDateTime {
    val trimmed = value.trim()
    if (trimmed.length != 19 || trimmed[4] != '-' || trimmed[7] != '-' || trimmed[10] != ' ' ||
        trimmed[13] != ':' || trimmed[16] != ':'
    ) {
        throw IllegalArgumentException("Invalid datetime: $value")
    }
    val iso = trimmed.substring(0, 10) + "T" + trimmed.substring(11)
    return LocalDateTime.parse(iso)
}

fun parseShanghaiDateTimeMillis(value: String): Long? =
    runCatching { parseStrictDateTime(value).toInstant(ShanghaiTimeZone).toEpochMilliseconds() }.getOrNull()

fun nextDay3AmShanghaiMillis(epochMillis: Long): Long {
    val date = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(ShanghaiTimeZone).date
    return date.plus(DatePeriod(days = 1)).atTime(3, 0).toInstant(ShanghaiTimeZone).toEpochMilliseconds()
}

data class YearMonthValue(val year: Int, val month: Int) : Comparable<YearMonthValue> {
    init {
        require(month in 1..12) { "Invalid month: $month" }
    }

    fun atDay(day: Int): LocalDate = LocalDate(year, month, day)

    fun lengthOfMonth(): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        else -> 30
    }

    fun atEndOfMonth(): LocalDate = LocalDate(year, month, lengthOfMonth())

    fun plusMonths(delta: Long): YearMonthValue {
        val total = year.toLong() * 12L + (month - 1) + delta
        val nextYear = total.floorDiv(12L).toInt()
        val nextMonth = (total.mod(12L)).toInt() + 1
        return YearMonthValue(nextYear, nextMonth)
    }

    fun minusMonths(delta: Long): YearMonthValue = plusMonths(-delta)

    override fun compareTo(other: YearMonthValue): Int =
        if (year != other.year) year.compareTo(other.year) else month.compareTo(other.month)

    override fun toString(): String = "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}"

    companion object {
        fun from(date: LocalDate): YearMonthValue = YearMonthValue(date.year, date.month.number)

        fun now(zone: TimeZone = TimeZone.currentSystemDefault()): YearMonthValue = from(currentLocalDate(zone))

        fun parse(text: String): YearMonthValue {
            val parts = text.trim().split('-')
            require(parts.size == 2 && parts[0].length == 4 && parts[1].length == 2) { "Invalid YearMonth: $text" }
            return YearMonthValue(parts[0].toInt(), parts[1].toInt())
        }
    }
}
