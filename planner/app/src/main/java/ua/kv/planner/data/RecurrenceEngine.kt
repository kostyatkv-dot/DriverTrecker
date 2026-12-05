package ua.kv.planner.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object RecurrenceEngine {

    /** Усі дати повторень у межах [from, to] (включно), починаючи з [start]. */
    fun occurrences(
        start: LocalDate,
        r: Recurrence,
        from: LocalDate,
        to: LocalDate,
        limit: Int = 400,
    ): List<LocalDate> {
        if (!r.isRepeating) {
            return if (!start.isBefore(from) && !start.isAfter(to)) listOf(start) else emptyList()
        }
        val until = parseDate(r.until)
        val end = if (until != null && until.isBefore(to)) until else to
        if (end.isBefore(from) || end.isBefore(start)) return emptyList()
        val interval = r.interval.coerceAtLeast(1).toLong()
        val result = mutableListOf<LocalDate>()

        when (r.frequency) {
            Frequency.DAILY -> {
                var k = if (from.isAfter(start)) ceilDiv(ChronoUnit.DAYS.between(start, from), interval) else 0L
                while (result.size < limit) {
                    val d = start.plusDays(k * interval)
                    if (d.isAfter(end)) break
                    result += d
                    k++
                }
            }

            Frequency.WEEKLY -> {
                val days = r.daysOfWeek.filter { it in 1..7 }.ifEmpty { listOf(start.dayOfWeek.value) }.distinct().sorted()
                val startWeek = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val fromWeek = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                var w = if (fromWeek.isAfter(startWeek)) ChronoUnit.WEEKS.between(startWeek, fromWeek) / interval else 0L
                outer@ while (true) {
                    val weekStart = startWeek.plusWeeks(w * interval)
                    if (weekStart.isAfter(end)) break
                    for (dw in days) {
                        val d = weekStart.plusDays(dw - 1L)
                        if (d.isBefore(start) || d.isBefore(from)) continue
                        if (d.isAfter(end)) break@outer
                        result += d
                        if (result.size >= limit) break@outer
                    }
                    w++
                }
            }

            Frequency.MONTHLY -> {
                var k = if (from.isAfter(start)) (ChronoUnit.MONTHS.between(start, from) / interval - 1).coerceAtLeast(0) else 0L
                while (result.size < limit) {
                    val d = start.plusMonths(k * interval)
                    if (d.isAfter(end)) break
                    if (!d.isBefore(from)) result += d
                    k++
                }
            }

            Frequency.YEARLY -> {
                var k = if (from.isAfter(start)) (ChronoUnit.YEARS.between(start, from) / interval - 1).coerceAtLeast(0) else 0L
                while (result.size < limit) {
                    val d = start.plusYears(k * interval)
                    if (d.isAfter(end)) break
                    if (!d.isBefore(from)) result += d
                    k++
                }
            }

            Frequency.NONE -> Unit
        }
        return result
    }

    /** Перше повторення, яке >= [day]. */
    fun nextOnOrAfter(start: LocalDate, r: Recurrence, day: LocalDate): LocalDate? {
        val horizon = day.plusYears(2L + 2L * r.interval.coerceAtLeast(1))
        return occurrences(start, r, day, horizon, limit = 1).firstOrNull()
    }

    /** Перше повторення, яке строго після [day]. */
    fun nextAfter(start: LocalDate, r: Recurrence, day: LocalDate): LocalDate? =
        nextOnOrAfter(start, r, day.plusDays(1))

    private fun ceilDiv(a: Long, b: Long): Long = (a + b - 1) / b
}
