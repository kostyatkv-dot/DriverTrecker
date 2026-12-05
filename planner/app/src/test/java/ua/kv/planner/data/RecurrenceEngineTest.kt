package ua.kv.planner.data

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class RecurrenceEngineTest {
    fun d(s: String): LocalDate = LocalDate.parse(s)
    @Test fun daily() {
        val r = Recurrence(Frequency.DAILY, 3)
        assertEquals(listOf("2026-01-10","2026-01-13"), RecurrenceEngine.occurrences(d("2026-01-01"), r, d("2026-01-08"), d("2026-01-14")).map { it.toString() })
    }
    @Test fun weekly() {
        val r = Recurrence(Frequency.WEEKLY, 2, listOf(1,3)) // Mon, Wed every 2 weeks; start Wed 2026-01-07
        val res = RecurrenceEngine.occurrences(d("2026-01-07"), r, d("2026-01-01"), d("2026-02-01")).map { it.toString() }
        assertEquals(listOf("2026-01-07","2026-01-19","2026-01-21"), res)
        val res2 = RecurrenceEngine.occurrences(d("2026-01-07"), r, d("2026-01-20"), d("2026-02-05")).map { it.toString() }
        assertEquals(listOf("2026-01-21","2026-02-02","2026-02-04"), res2)
    }
    @Test fun monthly() {
        val r = Recurrence(Frequency.MONTHLY)
        assertEquals(listOf("2026-02-28","2026-03-31","2026-04-30"), RecurrenceEngine.occurrences(d("2026-01-31"), r, d("2026-02-01"), d("2026-04-30")).map { it.toString() })
        assertEquals(d("2027-06-15"), RecurrenceEngine.nextAfter(d("2026-06-15"), Recurrence(Frequency.YEARLY), d("2026-06-15")))
    }
    @Test fun until() {
        val r = Recurrence(Frequency.DAILY, until = "2026-01-03")
        assertEquals(3, RecurrenceEngine.occurrences(d("2026-01-01"), r, d("2026-01-01"), d("2026-12-31")).size)
        assertNull(RecurrenceEngine.nextAfter(d("2026-01-03"), r, d("2026-01-03")))
    }
    @Test fun none() {
        assertEquals(1, RecurrenceEngine.occurrences(d("2026-01-05"), Recurrence(), d("2026-01-01"), d("2026-01-31")).size)
        assertEquals(0, RecurrenceEngine.occurrences(d("2026-02-05"), Recurrence(), d("2026-01-01"), d("2026-01-31")).size)
    }
    @Test fun tree() {
        val a = Task(id="a", title="A"); val b = Task(id="b", parentId="a", title="B", status=TaskStatus.DONE)
        val c = Task(id="c", parentId="b", title="C"); val e = Task(id="e", parentId="a", title="E", status=TaskStatus.CANCELLED)
        val data = PlannerData(tasks = listOf(a,b,c,e))
        assertEquals(setOf("b","c","e"), data.descendantIds("a"))
        assertEquals(1 to 1, data.progress("a"))
        assertEquals(listOf("a","b"), data.ancestors("c").map { it.id })
        assertTrue(data.allChildrenDone("a"))
    }
}
