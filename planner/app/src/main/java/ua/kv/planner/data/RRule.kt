package ua.kv.planner.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Перетворення Recurrence ⇄ RRULE (RFC 5545), як у Google Календарі. */
object RRule {
    private val days = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val dateFmt = DateTimeFormatter.BASIC_ISO_DATE // yyyyMMdd

    fun build(r: Recurrence, timed: Boolean): String? {
        val freq = when (r.frequency) {
            Frequency.NONE -> return null
            Frequency.DAILY -> "DAILY"
            Frequency.WEEKLY -> "WEEKLY"
            Frequency.MONTHLY -> "MONTHLY"
            Frequency.YEARLY -> "YEARLY"
        }
        val parts = mutableListOf("FREQ=$freq")
        if (r.interval > 1) parts += "INTERVAL=${r.interval}"
        if (r.frequency == Frequency.WEEKLY && r.daysOfWeek.isNotEmpty()) {
            parts += "BYDAY=" + r.daysOfWeek.filter { it in 1..7 }.sorted().joinToString(",") { days[it - 1] }
        }
        parseDate(r.until)?.let { u ->
            parts += "UNTIL=" + u.format(dateFmt) + if (timed) "T235959Z" else ""
        }
        return "RRULE:" + parts.joinToString(";")
    }

    /** Розбирає перший рядок RRULE зі списку recurrence події. null — якщо повторення немає або воно не підтримується. */
    fun parse(lines: List<String>): Recurrence? {
        val line = lines.firstOrNull { it.startsWith("RRULE:") } ?: return null
        val map = line.removePrefix("RRULE:").split(';').mapNotNull {
            val i = it.indexOf('=')
            if (i > 0) it.substring(0, i).uppercase() to it.substring(i + 1) else null
        }.toMap()
        val freq = when (map["FREQ"]?.uppercase()) {
            "DAILY" -> Frequency.DAILY
            "WEEKLY" -> Frequency.WEEKLY
            "MONTHLY" -> Frequency.MONTHLY
            "YEARLY" -> Frequency.YEARLY
            else -> return null
        }
        val interval = map["INTERVAL"]?.toIntOrNull()?.coerceIn(1, 99) ?: 1
        val byDay = if (freq == Frequency.WEEKLY) {
            map["BYDAY"].orEmpty().split(',').mapNotNull { d ->
                val code = d.trim().takeLast(2).uppercase()
                days.indexOf(code).takeIf { it >= 0 }?.plus(1)
            }.distinct().sorted()
        } else emptyList()
        val until = map["UNTIL"]?.take(8)?.let { runCatching { LocalDate.parse(it, dateFmt) }.getOrNull() }
        return Recurrence(freq, interval, byDay, until?.toString())
    }
}
