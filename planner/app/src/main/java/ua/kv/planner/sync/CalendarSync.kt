package ua.kv.planner.sync

import android.content.Context
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ua.kv.planner.R
import ua.kv.planner.data.PlannerRepository
import ua.kv.planner.data.Recurrence
import ua.kv.planner.data.Task
import java.time.LocalDate
import java.time.ZoneId

/**
 * Двостороння синхронізація з окремим календарем «Планувальник»
 * і читання подій з інших календарів для показу.
 */
class CalendarSync(
    private val context: Context,
    private val api: GoogleApi,
    private val repo: PlannerRepository,
) {
    private val zone: ZoneId = ZoneId.systemDefault()

    fun run(syncTasks: Boolean, showExternal: Boolean) {
        val calendars = api.json("GET", "$BASE/users/me/calendarList?fields=items(id,summary,description,backgroundColor,selected,hidden)")
            .objects("items")
        val ours = calendars.firstOrNull { it.str("description") == MARKER }?.str("id")

        if (syncTasks) {
            val calId = ours ?: createCalendar()
            syncTasks(calId)
        }
        if (showExternal) {
            fetchExternal(calendars.filter { it.str("id") != ours && it.str("description") != MARKER })
        } else {
            ExternalEvents.clear(context)
        }
    }

    private fun createCalendar(): String {
        val body = buildJsonObject {
            put("summary", context.getString(R.string.calendar_name))
            put("description", MARKER)
            put("timeZone", zone.id)
        }
        return api.json("POST", "$BASE/calendars", body).str("id") ?: error("calendar id")
    }

    private fun eventsUrl(calId: String) = "$BASE/calendars/${GoogleApi.enc(calId)}/events"

    private fun listAll(url: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        var page: String? = null
        do {
            val u = url + (if (page != null) "&pageToken=${GoogleApi.enc(page)}" else "")
            val res = api.json("GET", u)
            out += res.objects("items")
            page = res.str("nextPageToken")
        } while (page != null)
        return out
    }

    private fun insert(calId: String, t: Task, data: ua.kv.planner.data.PlannerData): Long =
        EventMapper.updatedMs(api.json("POST", eventsUrl(calId), EventMapper.toEvent(t, data, zone)))

    private fun replace(calId: String, eventId: String, t: Task, data: ua.kv.planner.data.PlannerData): Long =
        EventMapper.updatedMs(api.json("PUT", "${eventsUrl(calId)}/${GoogleApi.enc(eventId)}", EventMapper.toEvent(t, data, zone)))

    private fun delete(calId: String, eventId: String) {
        try {
            api.request("DELETE", "${eventsUrl(calId)}/${GoogleApi.enc(eventId)}")
        } catch (e: ApiException) {
            if (e.code != 404 && e.code != 410) throw e
        }
    }

    private fun syncTasks(calId: String) {
        val fields = "items(id,status,updated,summary,description,start,end,recurrence,recurringEventId,extendedProperties),nextPageToken"
        val events = listAll("${eventsUrl(calId)}?showDeleted=true&maxResults=2500&fields=${GoogleApi.enc(fields)}")
        val data = repo.current
        val updates = mutableListOf<Pair<Long?, Task>>()
        val linked = LinkedHashMap<String, JsonObject>()

        for (ev in events) {
            if (ev.str("recurringEventId") != null) continue // окремі змінені повторення не синхронізуємо
            val cancelled = ev.str("status") == "cancelled"
            val tid = EventMapper.taskIdOf(ev)
            val eventId = ev.str("id") ?: continue
            if (tid == null) {
                // Подію створили прямо в календарі «Планувальник» — робимо з неї завдання.
                if (cancelled) continue
                val t = EventMapper.importEvent(ev, zone) ?: continue
                val ms = replace(calId, eventId, t, data)
                updates += null to t.copy(updatedAt = ms)
                continue
            }
            val prev = linked[tid]
            when {
                prev == null -> linked[tid] = ev
                prev.str("status") == "cancelled" && !cancelled -> linked[tid] = ev
                !cancelled -> delete(calId, eventId) // дублікат
            }
        }

        for ((tid, ev) in linked) {
            val t = data.task(tid)
            val eventId = ev.str("id")!!
            val cancelled = ev.str("status") == "cancelled"
            val evMs = EventMapper.updatedMs(ev)
            if (t == null) {
                if (tid in data.deleted && !cancelled) delete(calId, eventId)
                continue
            }
            val exportable = EventMapper.exportable(t)
            when {
                cancelled -> if (exportable) {
                    if (t.updatedAt > evMs) updates += t.updatedAt to t.copy(updatedAt = insert(calId, t, data))
                    // Подію видалили в Календарі — прибираємо дату із завдання (саме завдання лишається).
                    else updates += t.updatedAt to t.copy(date = null, time = null, recurrence = Recurrence(), updatedAt = evMs)
                }
                !exportable -> if (t.updatedAt >= evMs) delete(calId, eventId)
                else updates += t.updatedAt to EventMapper.applyEvent(t, ev, zone)
                t.updatedAt > evMs + SLACK_MS -> updates += t.updatedAt to t.copy(updatedAt = replace(calId, eventId, t, data))
                evMs > t.updatedAt + SLACK_MS -> updates += t.updatedAt to EventMapper.applyEvent(t, ev, zone)
            }
        }

        for (t in data.tasks) {
            if (EventMapper.exportable(t) && t.id !in linked) {
                updates += t.updatedAt to t.copy(updatedAt = insert(calId, t, data))
            }
        }
        repo.applySyncUpdates(updates)
    }

    private fun fetchExternal(calendars: List<JsonObject>) {
        val today = LocalDate.now()
        val min = today.minusDays(45).atStartOfDay(zone).toOffsetDateTime().toString()
        val max = today.plusDays(120).atStartOfDay(zone).toOffsetDateTime().toString()
        val fields = "items(id,status,summary,start,end,htmlLink),nextPageToken"
        val result = mutableListOf<ExternalEvent>()
        for (cal in calendars) {
            if (cal.str("hidden") == "true" || cal.str("selected") == "false") continue
            val id = cal.str("id") ?: continue
            val color = parseColor(cal.str("backgroundColor"))
            val name = cal.str("summary").orEmpty()
            val url = "${eventsUrl(id)}?singleEvents=true&orderBy=startTime&maxResults=2500" +
                "&timeMin=${GoogleApi.enc(min)}&timeMax=${GoogleApi.enc(max)}&fields=${GoogleApi.enc(fields)}"
            val events = try { listAll(url) } catch (e: ApiException) { continue }
            for (ev in events) {
                if (ev.str("status") == "cancelled") continue
                val w = EventMapper.parseWhen(ev, zone) ?: continue
                result += ExternalEvent(
                    id = ev.str("id").orEmpty(),
                    calendar = name,
                    color = color,
                    title = ev.str("summary").orEmpty().ifBlank { "—" },
                    startDate = w.date.toString(),
                    startTime = w.time,
                    endDate = w.endDate.toString(),
                    durationMinutes = w.durationMinutes,
                    link = ev.str("htmlLink"),
                )
            }
        }
        ExternalEvents.save(context, result)
    }

    private fun parseColor(hex: String?): Long =
        hex?.removePrefix("#")?.toLongOrNull(16)?.let { 0xFF000000L or it } ?: 0xFF9E9E9EL

    companion object {
        const val MARKER = "planner:ua.kv.planner"
        private const val BASE = "https://www.googleapis.com/calendar/v3"
        private const val SLACK_MS = 1500L
    }
}
