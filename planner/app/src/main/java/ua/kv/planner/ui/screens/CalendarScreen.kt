@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ua.kv.planner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.parseTime
import ua.kv.planner.sync.ExternalEvent
import ua.kv.planner.sync.ExternalEvents
import ua.kv.planner.data.Task
import ua.kv.planner.ui.agenda
import ua.kv.planner.ui.components.EmptyState
import ua.kv.planner.ui.components.TaskRow
import ua.kv.planner.ui.currentLocale
import ua.kv.planner.ui.dayShort
import ua.kv.planner.ui.fmt
import ua.kv.planner.ui.sphereColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private const val HOUR_HEIGHT = 56

@Composable
fun CalendarScreen(
    modifier: Modifier,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onOpen: (String) -> Unit,
) {
    val data by PlannerApp.repo.data.collectAsState()
    val external by ExternalEvents.events.collectAsState()
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 день, 1 тиждень, 2 місяць
    val locale = currentLocale()

    Column(modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            listOf(R.string.cal_day, R.string.cal_week, R.string.cal_month).forEachIndexed { i, res ->
                SegmentedButton(
                    selected = mode == i,
                    onClick = { mode = i },
                    shape = SegmentedButtonDefaults.itemShape(i, 3),
                ) { Text(stringResource(res)) }
            }
        }

        val weekStart = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val title = when (mode) {
            0 -> selected.fmt("EEE, d MMMM yyyy", locale)
            1 -> weekStart.fmt("d MMM", locale) + " – " + weekStart.plusDays(6).fmt("d MMM yyyy", locale)
            else -> selected.fmt("LLLL yyyy", locale)
        }.replaceFirstChar { it.titlecase(locale) }

        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                onSelect(
                    when (mode) {
                        0 -> selected.minusDays(1); 1 -> selected.minusWeeks(1); else -> selected.minusMonths(1)
                    }
                )
            }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null) }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onSelect(LocalDate.now()) }) { Text(stringResource(R.string.today)) }
            IconButton(onClick = {
                onSelect(
                    when (mode) {
                        0 -> selected.plusDays(1); 1 -> selected.plusWeeks(1); else -> selected.plusMonths(1)
                    }
                )
            }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
        }
        HorizontalDivider()

        when (mode) {
            0 -> DayView(data, external, selected, onOpen)
            1 -> WeekView(data, external, weekStart, onDayClick = { onSelect(it); mode = 0 }, onOpen = onOpen)
            else -> MonthView(data, external, selected, onSelect, onOpen)
        }
    }
}

// ───────────────────────── День ─────────────────────────

/** Елемент сітки: завдання або подія з іншого календаря. */
private data class CalItem(
    val key: String,
    val title: String,
    val time: String?,
    val duration: Int?,
    val color: Color?,
    val done: Boolean,
    val taskId: String?,
    val external: ExternalEvent?,
)

private fun itemsFor(data: PlannerData, tasks: List<Task>, external: List<ExternalEvent>, day: LocalDate): List<CalItem> =
    tasks.map { t ->
        CalItem("t${t.id}", t.title, t.time, t.durationMinutes, sphereColor(data, t), t.isDone, t.id, null)
    } + external.filter { it.occursOn(day) }.map { e ->
        CalItem("e${e.id}", e.title, e.startTime, e.durationMinutes, Color(e.color), false, null, e)
    }

@Composable
private fun rememberItemClick(onOpen: (String) -> Unit): (CalItem) -> Unit {
    val context = LocalContext.current
    return { item ->
        val taskId = item.taskId
        val link = item.external?.link
        if (taskId != null) onOpen(taskId)
        else if (link != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
    }
}

@Composable
private fun DayView(data: PlannerData, external: List<ExternalEvent>, day: LocalDate, onOpen: (String) -> Unit) {
    val items = itemsFor(data, agenda(data, day, day)[day].orEmpty(), external, day)
    val allDay = items.filter { it.time == null }
    val timed = items.filter { it.time != null }.sortedBy { it.time }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val click = rememberItemClick(onOpen)
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(day) {
        val firstHour = timed.firstOrNull()?.time?.take(2)?.toIntOrNull() ?: 8
        val px = with(density) { ((firstHour - 1).coerceAtLeast(0) * HOUR_HEIGHT).dp.roundToPx() }
        scroll.scrollTo(px)
    }

    Column(Modifier.fillMaxSize()) {
        if (allDay.isNotEmpty()) {
            Text(
                stringResource(R.string.all_day),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp),
            )
            FlowRow(Modifier.padding(horizontal = 8.dp)) {
                allDay.forEach { item ->
                    AssistChip(
                        onClick = { click(item) },
                        label = {
                            Text(
                                (if (item.external != null) "📅 " else "") + item.title,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            )
                        },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            HorizontalDivider()
        }

        // Розкладка перекриттів: жадібний розподіл по смугах.
        val laneEnds = mutableListOf<Int>()
        val lanes = timed.map { item ->
            val t = parseTime(item.time)!!
            val start = t.toSecondOfDay() / 60
            val end = start + (item.duration ?: 30).coerceAtLeast(20)
            var lane = laneEnds.indexOfFirst { it <= start }
            if (lane == -1) { laneEnds += end; lane = laneEnds.lastIndex } else laneEnds[lane] = end
            Triple(item, start, lane)
        }
        val laneCount = laneEnds.size.coerceAtLeast(1)

        BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll)) {
            val labelWidth = 48.dp
            val areaWidth = maxWidth - labelWidth - 8.dp
            Box(Modifier.fillMaxWidth().height((24 * HOUR_HEIGHT).dp)) {
                for (h in 0 until 24) {
                    Row(Modifier.offset(y = (h * HOUR_HEIGHT).dp).fillMaxWidth()) {
                        Text(
                            "%02d:00".format(h),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(labelWidth).padding(start = 6.dp),
                        )
                        HorizontalDivider(Modifier.padding(top = 7.dp))
                    }
                }
                if (day == LocalDate.now()) {
                    val now = java.time.LocalTime.now()
                    Box(
                        Modifier
                            .offset(x = labelWidth, y = ((now.toSecondOfDay() / 60f) * HOUR_HEIGHT / 60f).dp)
                            .width(areaWidth)
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.error)
                    )
                }
                for ((item, start, lane) in lanes) {
                    val duration = (item.duration ?: 30).coerceAtLeast(20)
                    val w = areaWidth / laneCount
                    val color = item.color ?: primary
                    val shape = RoundedCornerShape(6.dp)
                    Box(
                        Modifier
                            .offset(x = labelWidth + w * lane, y = (start * HOUR_HEIGHT / 60f).dp + 8.dp)
                            .width(w - 2.dp)
                            .height((duration * HOUR_HEIGHT / 60f).dp - 2.dp)
                            .clip(shape)
                            .background(color.copy(alpha = if (item.external != null) 0.12f else 0.22f))
                            .border(if (item.external != null) 0.dp else 1.dp, color, shape)
                            .clickable { click(item) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            (if (item.external != null) "📅 " else "") + "${item.time} ${item.title}",
                            style = MaterialTheme.typography.labelMedium,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── Тиждень ─────────────────────────

@Composable
private fun WeekView(data: PlannerData, external: List<ExternalEvent>, weekStart: LocalDate, onDayClick: (LocalDate) -> Unit, onOpen: (String) -> Unit) {
    val locale = currentLocale()
    val days = (0L..6L).map { weekStart.plusDays(it) }
    val ag = agenda(data, days.first(), days.last())
    val today = LocalDate.now()
    val click = rememberItemClick(onOpen)

    Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(4.dp)) {
        days.forEach { d ->
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 400.dp)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (d == today) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
            ) {
                Column(
                    Modifier.fillMaxWidth().clickable { onDayClick(d) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(dayShort(d.dayOfWeek.value, locale), style = MaterialTheme.typography.labelSmall)
                    Text(
                        d.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                    )
                }
                ag[d].orEmpty().forEach { t -> WeekChip(data, t, onOpen) }
                external.filter { it.occursOn(d) }.sortedBy { it.startTime ?: "" }.forEach { e -> ExternalChip(e, click) }
            }
        }
    }
}

@Composable
private fun WeekChip(data: PlannerData, t: Task, onOpen: (String) -> Unit) {
    val color = sphereColor(data, t) ?: MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .padding(2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.25f))
            .clickable { onOpen(t.id) }
            .padding(3.dp)
    ) {
        t.time?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
        Text(
            t.title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (t.isDone) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun ExternalChip(e: ExternalEvent, click: (CalItem) -> Unit) {
    val color = Color(e.color)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(2.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .clickable { click(CalItem("e${e.id}", e.title, e.startTime, e.durationMinutes, color, false, null, e)) }
            .padding(3.dp)
    ) {
        e.startTime?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
        Text(e.title, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Місяць ─────────────────────────

@Composable
private fun MonthView(data: PlannerData, external: List<ExternalEvent>, selected: LocalDate, onSelect: (LocalDate) -> Unit, onOpen: (String) -> Unit) {
    val locale = currentLocale()
    val first = selected.withDayOfMonth(1)
    val gridStart = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val gridEnd = gridStart.plusDays(41)
    val ag = agenda(data, gridStart, gridEnd)
    val today = LocalDate.now()
    val primary = MaterialTheme.colorScheme.primary
    val click = rememberItemClick(onOpen)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            for (dow in 1..7) {
                Text(
                    dayShort(dow, locale),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                for (dow in 0 until 7) {
                    val d = gridStart.plusDays((week * 7 + dow).toLong())
                    val tasks = ag[d].orEmpty()
                    val ext = external.filter { it.occursOn(d) }
                    val colors = tasks.map { t -> (sphereColor(data, t) ?: primary).let { if (t.isDone) it.copy(alpha = 0.35f) else it } } +
                        ext.map { Color(it.color).copy(alpha = 0.5f) }
                    val inMonth = d.month == selected.month
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.8f)
                            .padding(1.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    d == selected -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (inMonth) 0.4f else 0.12f)
                                }
                            )
                            .clickable { onSelect(d) }
                            .padding(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (d == today) MaterialTheme.colorScheme.primary else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                d.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    d == today -> MaterialTheme.colorScheme.onPrimary
                                    inMonth -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        colors.take(3).forEach { c ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(c)
                            )
                        }
                        if (colors.size > 3) {
                            Text("+${colors.size - 3}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        Text(
            selected.fmt("EEEE, d MMMM", locale).replaceFirstChar { it.titlecase(locale) },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(16.dp, 8.dp),
        )
        val dayTasks = ag[selected].orEmpty()
        val dayExternal = external.filter { it.occursOn(selected) }.sortedBy { it.startTime ?: "" }
        if (dayTasks.isEmpty() && dayExternal.isEmpty()) EmptyState(stringResource(R.string.empty_day))
        dayExternal.forEach { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { click(CalItem("e${e.id}", e.title, e.startTime, e.durationMinutes, Color(e.color), false, null, e)) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(e.color)))
                Text(
                    listOfNotNull(e.startTime, e.title).joinToString("  "),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                Text(e.calendar, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        dayTasks.forEach { t ->
            TaskRow(
                task = t, data = data, depth = 0, expanded = false,
                onToggleExpand = { onOpen(t.id) }, onOpen = { onOpen(t.id) }, showPath = true,
            )
        }
        Spacer(Modifier.height(96.dp))
    }
}
