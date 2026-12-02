package ua.kv.planner.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kv.planner.data.Frequency
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.RRule
import ua.kv.planner.data.Recurrence
import ua.kv.planner.data.Sphere
import ua.kv.planner.data.SyncMerge
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import java.time.ZoneId

class SyncLogicTest {
    private val now = 1_800_000_000_000L

    @Test fun mergeNewestWins() {
        val local = PlannerData(tasks = listOf(Task(id = "a", title = "local", updatedAt = 10), Task(id = "b", title = "b", updatedAt = 5)))
        val remote = PlannerData(tasks = listOf(Task(id = "a", title = "remote", updatedAt = 20), Task(id = "c", title = "c", updatedAt = 7)))
        val m = SyncMerge.merge(local, remote, now)
        assertEquals(listOf("remote", "b", "c"), m.tasks.map { it.title })
    }

    @Test fun mergeDeletions() {
        val local = PlannerData(tasks = emptyList(), deleted = mapOf("a" to now - 100))
        val remote = PlannerData(tasks = listOf(Task(id = "a", title = "old", updatedAt = now - 1000), Task(id = "b", title = "new", updatedAt = now - 10)), deleted = mapOf("b" to now - 50))
        val m = SyncMerge.merge(local, remote, now)
        // a видалено пізніше за зміну; b змінено пізніше за видалення — відновлюється
        assertEquals(listOf("b"), m.tasks.map { it.id })
        assertEquals(setOf("a", "b"), m.deleted.keys)
    }

    @Test fun mergeIdempotentReturnsSame() {
        val d = PlannerData(spheres = listOf(Sphere(id = "s", name = "S", updatedAt = 1)), tasks = listOf(Task(id = "a", updatedAt = 1)))
        assertTrue(SyncMerge.merge(d, d, now) === d)
    }

    @Test fun rruleRoundTrip() {
        val r = Recurrence(Frequency.WEEKLY, 2, listOf(1, 3, 5), "2027-03-01")
        val rule = RRule.build(r, timed = true)!!
        assertEquals("RRULE:FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE,FR;UNTIL=20270301T235959Z", rule)
        assertEquals(r, RRule.parse(listOf(rule)))
        assertEquals(Recurrence(Frequency.MONTHLY), RRule.parse(listOf("EXDATE:20260101", "RRULE:FREQ=MONTHLY")))
        assertNull(RRule.parse(listOf("RRULE:FREQ=HOURLY")))
        assertNull(RRule.build(Recurrence(), timed = false))
    }

    @Test fun eventRoundTrip() {
        val zone = ZoneId.of("Europe/Berlin")
        val parent = Task(id = "p", title = "Проєкт")
        val t = Task(id = "t", parentId = "p", title = "Зустріч", date = "2026-12-05", time = "10:30", durationMinutes = 90,
            recurrence = Recurrence(Frequency.DAILY), status = TaskStatus.DONE, updatedAt = 5)
        val data = PlannerData(tasks = listOf(parent, t))
        val ev = EventMapper.toEvent(t, data, zone)
        assertEquals("✅ Зустріч", ev.str("summary"))
        assertEquals("2026-12-05T10:30:00", ev.obj("start")!!.str("dateTime"))
        assertEquals("2026-12-05T12:00:00", ev.obj("end")!!.str("dateTime"))
        assertEquals("t", EventMapper.taskIdOf(ev))

        // Як повертає Google: dateTime зі зсувом, поле updated
        val fromGoogle = Json.parseToJsonElement("""
            {"id":"e1","updated":"2026-12-02T10:00:00.000Z","summary":"✅ Зустріч (перенесено)",
             "start":{"dateTime":"2026-12-06T09:00:00+01:00"},"end":{"dateTime":"2026-12-06T09:30:00+01:00"},
             "recurrence":["RRULE:FREQ=WEEKLY;BYDAY=SA"]}
        """) as JsonObject
        val upd = EventMapper.applyEvent(t, fromGoogle, zone)
        assertEquals("Зустріч (перенесено)", upd.title)
        assertEquals("2026-12-06", upd.date)
        assertEquals("09:00", upd.time)
        assertEquals(30, upd.durationMinutes)
        assertEquals(Recurrence(Frequency.WEEKLY, 1, listOf(6)), upd.recurrence)
        assertEquals(java.time.Instant.parse("2026-12-02T10:00:00Z").toEpochMilli(), upd.updatedAt)

        val allDay = Json.parseToJsonElement("""{"id":"e2","summary":"Свято","description":"a<br>b","start":{"date":"2026-12-24"},"end":{"date":"2026-12-26"}}""") as JsonObject
        val imp = EventMapper.importEvent(allDay, zone)!!
        assertEquals("2026-12-24", imp.date)
        assertNull(imp.time)
        assertEquals("a\nb", imp.notes)
        assertEquals("2026-12-26", EventMapper.parseWhen(allDay, zone)!!.endDate.toString())
    }
}
