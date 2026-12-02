package ua.kv.planner.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.RRule
import ua.kv.planner.data.Recurrence
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Перетворення завдання ⇄ подія Google Календаря. Без залежностей від Android. */
object EventMapper {
    const val TASK_ID_KEY = "plannerTaskId"
    const val DONE_PREFIX = "✅ "
    const val DEFAULT_DURATION = 30
    private val localFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    fun exportable(t: Task): Boolean = t.date != null && t.status != TaskStatus.CANCELLED

    fun toEvent(t: Task, data: PlannerData, zone: ZoneId): JsonObject = buildJsonObject {
        put("summary", (if (t.isDone) DONE_PREFIX else "") + t.title)
        val path = data.ancestors(t.id).joinToString(" › ") { it.title }
        val spheres = t.sphereIds.mapNotNull { data.sphere(it) }.joinToString(" ") { "${it.emoji} ${it.name}" }
        put("description", listOf(path, spheres, t.notes).filter { it.isNotBlank() }.joinToString("\n\n"))
        val date = t.localDate!!
        val time = t.localTime
        if (time == null) {
            putJsonObject("start") { put("date", date.toString()) }
            putJsonObject("end") { put("date", date.plusDays(1).toString()) }
        } else {
            val start = LocalDateTime.of(date, time)
            val end = start.plusMinutes((t.durationMinutes ?: DEFAULT_DURATION).toLong())
            putJsonObject("start") { put("dateTime", start.format(localFmt)); put("timeZone", zone.id) }
            putJsonObject("end") { put("dateTime", end.format(localFmt)); put("timeZone", zone.id) }
        }
        RRule.build(t.recurrence, timed = time != null)?.let { rule -> putJsonArray("recurrence") { add(kotlinx.serialization.json.JsonPrimitive(rule)) } }
        // Нагадування надсилає сам застосунок — вимикаємо стандартні нагадування Календаря, щоб не дублювати.
        putJsonObject("reminders") {
            put("useDefault", false)
            putJsonArray("overrides") { }
        }
        putJsonObject("extendedProperties") {
            putJsonObject("private") { put(TASK_ID_KEY, t.id) }
        }
    }

    fun taskIdOf(ev: JsonObject): String? = ev.obj("extendedProperties")?.obj("private")?.str(TASK_ID_KEY)

    fun updatedMs(ev: JsonObject): Long =
        ev.str("updated")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L

    data class When(val date: LocalDate, val time: String?, val durationMinutes: Int?, val endDate: LocalDate)

    fun parseWhen(ev: JsonObject, zone: ZoneId): When? {
        val start = ev.obj("start") ?: return null
        val end = ev.obj("end")
        start.str("date")?.let { d ->
            val sd = LocalDate.parse(d)
            val ed = end?.str("date")?.let { LocalDate.parse(it) } ?: sd.plusDays(1)
            return When(sd, null, null, ed)
        }
        val sdt = start.str("dateTime")?.let { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDateTime() } ?: return null
        val edt = end?.str("dateTime")?.let { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDateTime() } ?: sdt.plusMinutes(DEFAULT_DURATION.toLong())
        val minutes = Duration.between(sdt, edt).toMinutes().toInt().coerceAtLeast(0)
        return When(sdt.toLocalDate(), "%02d:%02d".format(sdt.hour, sdt.minute), minutes, edt.toLocalDate())
    }

    /** Переносить у завдання зміни, зроблені в Календарі: назву, дату, час, тривалість, повторення. */
    fun applyEvent(t: Task, ev: JsonObject, zone: ZoneId): Task {
        val w = parseWhen(ev, zone) ?: return t
        val title = ev.str("summary")?.removePrefix(DONE_PREFIX)?.trim().orEmpty().ifBlank { t.title }
        val duration = when {
            w.time == null -> t.durationMinutes
            w.durationMinutes == DEFAULT_DURATION && t.durationMinutes == null -> null
            else -> w.durationMinutes
        }
        return t.copy(
            title = title,
            date = w.date.toString(),
            time = w.time,
            durationMinutes = duration,
            recurrence = RRule.parse(ev.strings("recurrence")) ?: Recurrence(),
            updatedAt = updatedMs(ev),
        )
    }

    /** Нове завдання з події, яку створили прямо в календарі «Планувальник». */
    fun importEvent(ev: JsonObject, zone: ZoneId): Task? {
        val w = parseWhen(ev, zone) ?: return null
        val notes = ev.str("description").orEmpty()
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .trim()
        return Task(
            title = ev.str("summary")?.removePrefix(DONE_PREFIX)?.trim().orEmpty().ifBlank { "—" },
            notes = notes,
            date = w.date.toString(),
            time = w.time,
            durationMinutes = if (w.time != null) w.durationMinutes else null,
            recurrence = RRule.parse(ev.strings("recurrence")) ?: Recurrence(),
            updatedAt = updatedMs(ev),
        )
    }
}
