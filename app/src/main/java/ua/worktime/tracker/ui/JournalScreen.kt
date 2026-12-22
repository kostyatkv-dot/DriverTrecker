package ua.worktime.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.worktime.tracker.data.AppData
import ua.worktime.tracker.data.Calc
import ua.worktime.tracker.data.DayMark
import ua.worktime.tracker.data.DayResult
import ua.worktime.tracker.data.Fmt
import ua.worktime.tracker.data.Holidays
import ua.worktime.tracker.data.Shift
import java.time.LocalDate

@Composable
fun JournalScreen(data: AppData, onDay: (LocalDate) -> Unit) {
    val L = LocalStr.current
    var month by rememberSaveable { mutableStateOf(Calc.monthStart(LocalDate.now())) }
    val sum = remember(data, month) { Calc.range(data, month, Calc.monthEnd(month)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PeriodSwitcher(
            L.month(month),
            "${L.hours(sum.worked)} · ${L.days}: ${sum.daysWorked}",
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        Panel {
            Calendar(data, month, sum.days.associateBy { it.date }, onDay)
            Spacer(Modifier.height(12.dp))
            Legend()
        }
        if (sum.days.isEmpty()) {
            Text(
                L.noEntries,
                Modifier.fillMaxWidth().padding(top = 16.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Panel {
                sum.days.reversed().forEachIndexed { i, day ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DayRow(day, onClick = { onDay(day.date) })
                }
            }
        }
    }
}

@Composable
private fun DayRow(day: DayResult, onClick: () -> Unit) {
    val L = LocalStr.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(L.dayTitle(day.date), style = MaterialTheme.typography.titleMedium)
            Text(
                day.shifts.joinToString(", ") { "${Fmt.time(it.shift.start)} – ${Fmt.time(it.shift.end)}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(L.hours(day.worked), fontWeight = FontWeight.Bold)
            if (day.overtime > 0) {
                Text("+${Fmt.hm(day.overtime)} ${L.overtimeShort}", style = MaterialTheme.typography.bodySmall, color = OvertimeColor)
            }
        }
    }
}

@Composable
private fun Calendar(data: AppData, month: LocalDate, days: Map<LocalDate, DayResult>, onDay: (LocalDate) -> Unit) {
    val L = LocalStr.current
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            L.dowShort.forEach {
                Text(
                    it,
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        var d = Calc.weekStart(month)
        val end = Calc.monthEnd(month)
        while (!d.isAfter(end)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) {
                    val date = d
                    if (date.month == month.month) {
                        DayCell(data, date, days[date], date == today, { onDay(date) }, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    d = d.plusDays(1)
                }
            }
        }
    }
}

@Composable
private fun DayCell(data: AppData, date: LocalDate, r: DayResult?, isToday: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val L = LocalStr.current
    val mark = data.marks[date]
    val holiday = if (data.settings.holidays) Holidays.of(date) else null
    val worked = r != null && r.worked > 0
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = when {
        mark != null -> markColor(mark)
        holiday != null -> HolidayColor
        else -> null
    }
    val bg = when {
        worked -> Yellow
        accent != null -> accent.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(12.dp)
    val desc = listOfNotNull(
        L.dayLong(date),
        r?.let { L.hmLong(it.worked) },
        mark?.let { L.mark(it) },
        holiday?.let { L.holiday(it) },
    ).joinToString(", ")
    Column(
        modifier
            .height(52.dp)
            .clip(shape)
            .background(bg)
            .then(if (isToday) Modifier.border(2.dp, onSurface, shape) else Modifier)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = desc
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (worked || isToday) FontWeight.Bold else FontWeight.Normal,
            color = when {
                worked -> Ink
                accent != null -> accent
                date.dayOfWeek.value >= 6 -> muted
                else -> onSurface
            },
        )
        if (worked) {
            Text(
                Fmt.hm(r!!.worked),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (r.overtime > 0) Color(0xFF9A2E00) else Ink,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    val L = LocalStr.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendItem(Yellow, L.worked)
        DayMark.entries.forEach { LegendItem(markColor(it), L.mark(it)) }
        LegendItem(HolidayColor, L.holidayLbl)
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Нижня панель дня: зміни, додавання та позначка відсутності. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DaySheet(
    data: AppData,
    day: LocalDate,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Shift) -> Unit,
    onMark: (DayMark?) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) { DaySheetContent(data, day, onAdd, onEdit, onMark) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaySheetContent(data: AppData, day: LocalDate, onAdd: () -> Unit, onEdit: (Shift) -> Unit, onMark: (DayMark?) -> Unit) {
    val L = LocalStr.current
    val r = Calc.day(day, data.shifts.filter { it.date == day }, data.rates, data.settings)
    val holiday = if (data.settings.holidays) Holidays.of(day) else null
    val mark = data.marks[day]
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text(L.dayLong(day), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (holiday != null) Text(L.holiday(holiday), color = HolidayColor, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        if (r.shifts.isEmpty()) {
            Text(L.noShifts, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            r.shifts.forEachIndexed { i, sh ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ShiftRow(sh, onClick = { onEdit(sh.shift) })
            }
        }
        Spacer(Modifier.height(12.dp))
        YellowButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(L.addShift, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text(L.markDay, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayMark.entries.forEach { m ->
                FilterChip(
                    selected = mark == m,
                    onClick = { onMark(if (mark == m) null else m) },
                    label = { Text(L.mark(m)) },
                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(markColor(m))) },
                )
            }
        }
    }
}
