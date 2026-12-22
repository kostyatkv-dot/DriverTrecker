package ua.worktime.tracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.worktime.tracker.data.*
import java.time.LocalDate
import java.time.LocalTime

class DataTest {
    private val rate = Rate("a", "Normal", 20.0)
    private fun shift(date: String, from: String, to: String, brk: Int = 0) =
        Shift(date = LocalDate.parse(date), start = LocalTime.parse(from), end = LocalTime.parse(to), breakMin = brk, rateId = "a")

    @Test fun overtimeAfterSevenHoursAndOnSaturday() {
        val data = AppData(listOf(rate), listOf(shift("2026-11-20", "06:00", "14:30", 30), shift("2026-11-21", "06:00", "10:00")))
        val s = Calc.range(data, LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))
        assertEquals(420, s.regular)
        assertEquals(300, s.overtime)
        assertEquals(140.0, s.regularPay, 0.001)
        assertEquals(125.0, s.overtimePay, 0.001)
    }

    @Test fun holidaysOfBadenWuerttemberg2026() {
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easter(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easter(2027))
        assertEquals(Holiday.GOOD_FRIDAY, Holidays.of(LocalDate.of(2026, 4, 3)))
        assertEquals(Holiday.CORPUS_CHRISTI, Holidays.of(LocalDate.of(2026, 6, 4)))
        assertEquals(null, Holidays.of(LocalDate.of(2026, 12, 24)))
    }

    @Test fun planSkipsHolidaysAndMarks() {
        val from = LocalDate.of(2026, 12, 1)
        val to = LocalDate.of(2026, 12, 31)
        // 23 будні, 25.12 — п'ятниця
        assertEquals(22 * 420, Calc.plan(AppData(), from, to))
        val vac = AppData(marks = mapOf(LocalDate.of(2026, 12, 28) to DayMark.VACATION, LocalDate.of(2026, 12, 26) to DayMark.OFF))
        assertEquals(21 * 420, Calc.plan(vac, from, to))
        assertEquals(23 * 420, Calc.plan(AppData(settings = AppSettings(holidays = false)), from, to))
    }

    @Test fun overlapAcrossMidnight() {
        val night = shift("2026-11-20", "22:00", "06:00")
        assertTrue(Calc.overlaps(shift("2026-11-21", "05:00", "09:00"), listOf(night)))
        assertFalse(Calc.overlaps(shift("2026-11-21", "06:00", "09:00"), listOf(night)))
        assertFalse(Calc.overlaps(night, listOf(night)))
    }

    @Test fun timerPause() {
        val t = ActiveTimer(startMs = 0, rateId = "a", pausedMs = 1000, pauseStartMs = 5000)
        assertEquals(4000, t.workedMs(5000))
        assertEquals(4000, t.workedMs(9000))
    }

    @Test fun backupRoundTrip() {
        val d = AppData(
            listOf(rate), listOf(shift("2026-11-20", "06:00", "14:30", 30)),
            AppSettings(language = "de", theme = "dark", currency = "€", holidays = false),
            null, mapOf(LocalDate.of(2026, 12, 28) to DayMark.SICK),
        )
        assertEquals(d, Codec.restore(Codec.backup(d)))
        val timer = d.copy(timer = ActiveTimer(5, "a", 7, 9))
        assertEquals(timer, Codec.parse(Codec.toJson(timer)))
        assertThrows(Exception::class.java) { Codec.restore("""{"foo":1}""") }
        assertThrows(Exception::class.java) { Codec.restore("hello") }
    }

    /** Файл версії 1.0.4 має відкритися без змін у даних. */
    @Test fun readsOldFormat() {
        val old = """{"version":1,"rates":[{"id":"a","name":"Основна","hourly":20}],
            "shifts":[{"id":"x","date":"2026-11-20","start":"06:00","end":"14:30","break":30,"rate":"a","note":"n"}],
            "settings":{"otThreshold":420,"otPercent":25,"defBreak":30,"currency":"€","defStart":"06:00","defEnd":"14:30","satOt":true,"sunOt":false,"lang":"de"},
            "timer":{"start":100,"rate":"a"}}"""
        val d = Codec.parse(org.json.JSONObject(old))
        assertEquals("n", d.shifts.single().note)
        assertEquals("de", d.settings.language)
        assertEquals("system", d.settings.theme)
        assertEquals(ActiveTimer(100, "a"), d.timer)
        assertTrue(d.marks.isEmpty())
    }

    @Test fun textsExistForEveryValue() {
        for (L in Str.all) {
            Holiday.entries.forEach { assertTrue(L.holiday(it).isNotBlank()) }
            DayMark.entries.forEach { assertTrue(L.mark(it).isNotBlank()) }
        }
    }
}
