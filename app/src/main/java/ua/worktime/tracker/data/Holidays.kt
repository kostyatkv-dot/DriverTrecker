package ua.worktime.tracker.data

import java.time.LocalDate

enum class Holiday {
    NEW_YEAR, EPIPHANY, GOOD_FRIDAY, EASTER_MONDAY, LABOUR, ASCENSION,
    WHIT_MONDAY, CORPUS_CHRISTI, UNITY, ALL_SAINTS, CHRISTMAS_1, CHRISTMAS_2,
}

/** Державні свята землі Баден-Вюртемберг. */
object Holidays {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, Map<LocalDate, Holiday>>()

    fun of(d: LocalDate): Holiday? = cache.getOrPut(d.year) { year(d.year) }[d]

    private fun year(y: Int): Map<LocalDate, Holiday> {
        val e = easter(y)
        return mapOf(
            LocalDate.of(y, 1, 1) to Holiday.NEW_YEAR,
            LocalDate.of(y, 1, 6) to Holiday.EPIPHANY,
            e.minusDays(2) to Holiday.GOOD_FRIDAY,
            e.plusDays(1) to Holiday.EASTER_MONDAY,
            LocalDate.of(y, 5, 1) to Holiday.LABOUR,
            e.plusDays(39) to Holiday.ASCENSION,
            e.plusDays(50) to Holiday.WHIT_MONDAY,
            e.plusDays(60) to Holiday.CORPUS_CHRISTI,
            LocalDate.of(y, 10, 3) to Holiday.UNITY,
            LocalDate.of(y, 11, 1) to Holiday.ALL_SAINTS,
            LocalDate.of(y, 12, 25) to Holiday.CHRISTMAS_1,
            LocalDate.of(y, 12, 26) to Holiday.CHRISTMAS_2,
        )
    }

    /** Григоріанський Великдень (алгоритм Мееса). */
    fun easter(y: Int): LocalDate {
        val a = y % 19
        val b = y / 100
        val c = y % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(y, n / 31, n % 31 + 1)
    }
}
