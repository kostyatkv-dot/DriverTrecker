package ua.kv.planner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import ua.kv.planner.R
import ua.kv.planner.data.Execution
import ua.kv.planner.data.Frequency
import ua.kv.planner.data.Horizon
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.Priority
import ua.kv.planner.data.Recurrence
import ua.kv.planner.data.RecurrenceEngine
import ua.kv.planner.data.Reminder
import ua.kv.planner.data.ReminderType
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

fun LocalDate.fmt(pattern: String, locale: Locale): String =
    format(DateTimeFormatter.ofPattern(pattern, locale))

fun dayShort(dow: Int, locale: Locale): String =
    DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, locale).replaceFirstChar { it.titlecase(locale) }

@Composable
fun durationText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> stringResource(R.string.duration_h_m, h, m)
        h > 0 -> stringResource(R.string.duration_h, h)
        else -> stringResource(R.string.duration_m, m)
    }
}

@Composable
fun priorityLabel(p: Priority): String = stringResource(
    when (p) {
        Priority.LOW -> R.string.priority_low
        Priority.MEDIUM -> R.string.priority_medium
        Priority.HIGH -> R.string.priority_high
        Priority.URGENT -> R.string.priority_urgent
    }
)

fun priorityColor(p: Priority): Color = when (p) {
    Priority.LOW -> Color(0xFF78909C)
    Priority.MEDIUM -> Color(0xFF42A5F5)
    Priority.HIGH -> Color(0xFFFFA726)
    Priority.URGENT -> Color(0xFFE53935)
}

@Composable
fun statusLabel(s: TaskStatus): String = stringResource(
    when (s) {
        TaskStatus.TODO -> R.string.status_todo
        TaskStatus.IN_PROGRESS -> R.string.status_in_progress
        TaskStatus.WAITING -> R.string.status_waiting
        TaskStatus.DONE -> R.string.status_done
        TaskStatus.CANCELLED -> R.string.status_cancelled
    }
)

@Composable
fun executionLabel(e: Execution): String = stringResource(
    when (e) {
        Execution.SELF -> R.string.exec_self
        Execution.WITH_OTHERS -> R.string.exec_with_others
        Execution.DELEGATED -> R.string.exec_delegated
    }
)

@Composable
fun frequencyLabel(f: Frequency): String = stringResource(
    when (f) {
        Frequency.NONE -> R.string.repeat_none
        Frequency.DAILY -> R.string.repeat_daily
        Frequency.WEEKLY -> R.string.repeat_weekly
        Frequency.MONTHLY -> R.string.repeat_monthly
        Frequency.YEARLY -> R.string.repeat_yearly
    }
)

@Composable
fun horizonLabel(h: Horizon): String = stringResource(
    when (h) {
        Horizon.NONE -> R.string.horizon_none
        Horizon.QUARTER -> R.string.horizon_quarter
        Horizon.YEAR -> R.string.horizon_year
    }
)

@Composable
fun recurrenceText(r: Recurrence): String {
    if (!r.isRepeating) return stringResource(R.string.repeat_none)
    val locale = currentLocale()
    val base = if (r.interval <= 1) frequencyLabel(r.frequency) else stringResource(
        when (r.frequency) {
            Frequency.DAILY -> R.string.every_n_days
            Frequency.WEEKLY -> R.string.every_n_weeks
            Frequency.MONTHLY -> R.string.every_n_months
            else -> R.string.every_n_years
        },
        r.interval,
    )
    val days = if (r.frequency == Frequency.WEEKLY && r.daysOfWeek.isNotEmpty())
        ": " + r.daysOfWeek.sorted().joinToString(", ") { dayShort(it, locale) } else ""
    val until = r.until?.let { ua.kv.planner.data.parseDate(it) }?.let {
        " · " + stringResource(R.string.until_date, it.fmt("d MMM yyyy", locale))
    } ?: ""
    return base + days + until
}

@Composable
fun reminderText(rem: Reminder): String {
    val locale = currentLocale()
    return when (rem.type) {
        ReminderType.BEFORE_START -> {
            val m = rem.minutesBefore
            when {
                m == 0 -> stringResource(R.string.rem_at_start)
                m % (24 * 60) == 0 -> stringResource(R.string.rem_days_before, m / (24 * 60))
                m % 60 == 0 -> stringResource(R.string.rem_hours_before, m / 60)
                else -> stringResource(R.string.rem_minutes_before, m)
            }
        }
        ReminderType.AT_DATE_TIME -> {
            val dt = rem.dateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            val text = dt?.let { it.toLocalDate().fmt("d MMM yyyy", locale) + ", " + it.toLocalTime().toString() } ?: "—"
            if (rem.repeat.isRepeating) "$text · ${recurrenceText(rem.repeat)}" else text
        }
    }
}

/** Повторення завдань (будь-якого рівня) у межах дат: дата → завдання, відсортовані. */
fun agenda(data: PlannerData, from: LocalDate, to: LocalDate, includeClosed: Boolean = true): Map<LocalDate, List<Task>> {
    val map = sortedMapOf<LocalDate, MutableList<Task>>()
    for (t in data.tasks) {
        if (t.status == TaskStatus.CANCELLED) continue
        if (!includeClosed && t.isDone) continue
        val start = t.localDate ?: continue
        val dates = if (t.isDone) {
            if (!start.isBefore(from) && !start.isAfter(to)) listOf(start) else emptyList()
        } else RecurrenceEngine.occurrences(start, t.recurrence, from, to)
        for (d in dates) map.getOrPut(d) { mutableListOf() }.add(t)
    }
    return map.mapValues { (_, list) ->
        list.sortedWith(compareBy<Task> { it.isDone }.thenBy { it.time ?: "" }.thenByDescending { it.priority.ordinal })
    }
}

/** Прострочені: незакриті завдання з датою раніше за сьогодні. */
fun overdue(data: PlannerData, today: LocalDate): List<Task> =
    data.tasks.filter { !it.isClosed && it.localDate?.isBefore(today) == true }
        .sortedWith(compareBy<Task> { it.date }.thenBy { it.time ?: "" })

fun sphereColor(data: PlannerData, task: Task): Color? =
    task.sphereIds.firstNotNullOfOrNull { data.sphere(it) }?.let { Color(it.color) }
