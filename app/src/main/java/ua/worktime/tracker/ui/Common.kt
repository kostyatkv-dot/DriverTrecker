package ua.worktime.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import ua.worktime.tracker.data.AppSettings
import ua.worktime.tracker.data.Fmt
import ua.worktime.tracker.data.Rate
import ua.worktime.tracker.data.Str
import ua.worktime.tracker.data.Summary
import ua.worktime.tracker.data.Uk

/** Поточна мова інтерфейсу. */
val LocalStr = staticCompositionLocalOf<Str> { Uk }

@Composable
fun ScreenTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (sub != null) {
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatRow(label: String, value: String, valueColor: Color = Color.Unspecified, bold: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

/** Картка-панель із заголовком. */
@Composable
fun Panel(
    title: String? = null,
    sub: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (sub != null) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

/** Звичайні, понаднормові та всього годин в один рядок. */
@Composable
fun HoursTiles(regular: Int, overtime: Int) {
    val L = LocalStr.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HoursTile(L.regularShort, regular, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        HoursTile(
            L.overtimeTile,
            overtime,
            if (overtime > 0) OvertimeColor else MaterialTheme.colorScheme.onSurface,
            Modifier.weight(1.3f),
        )
        HoursTile(L.totalShort, regular + overtime, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
    }
}

@Composable
private fun HoursTile(label: String, min: Int, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(
            Fmt.hm(min),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Рядки оплати: за звичайні, за понаднормові, всього. */
@Composable
fun PayRows(s: Summary, settings: AppSettings) {
    val L = LocalStr.current
    StatRow(L.payRegular, L.money(s.regularPay, settings.currency))
    StatRow(
        "${L.payOvertime} (+${Fmt.plain(settings.overtimePercent)}%)",
        L.money(s.overtimePay, settings.currency),
        if (s.overtimePay > 0) OvertimeColor else Color.Unspecified,
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(L.total, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            L.money(s.pay, settings.currency),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

data class Bar(val label: String, val regular: Int, val overtime: Int, val highlight: Boolean = false)

/** Стовпчиковий графік годин: жовтий — звичайні, помаранчевий — понаднормові. */
@Composable
fun BarChart(bars: List<Bar>, scaleMin: Int, showValues: Boolean, modifier: Modifier = Modifier) {
    val max = maxOf(scaleMin, bars.maxOfOrNull { it.regular + it.overtime } ?: 0, 1)
    Row(
        modifier.fillMaxWidth().height(148.dp),
        horizontalArrangement = Arrangement.spacedBy(if (bars.size > 12) 2.dp else 6.dp),
    ) {
        bars.forEach { b ->
            val total = b.regular + b.overtime
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showValues) {
                    ChartText(if (total > 0) Fmt.hm(total) else "", MaterialTheme.colorScheme.onSurface, false)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val shape = RoundedCornerShape(if (bars.size > 12) 2.dp else 6.dp)
                    if (total == 0) {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
                    } else {
                        Column(Modifier.fillMaxWidth().fillMaxHeight((total.toFloat() / max).coerceAtLeast(0.03f)).clip(shape)) {
                            if (b.overtime > 0) Box(Modifier.fillMaxWidth().weight(b.overtime.toFloat()).background(Hero.overtime))
                            if (b.regular > 0) Box(Modifier.fillMaxWidth().weight(b.regular.toFloat()).background(Yellow))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                ChartText(
                    b.label,
                    if (b.highlight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    b.highlight,
                )
            }
        }
    }
}

@Composable
private fun ChartText(text: String, color: Color, bold: Boolean) {
    Text(
        text,
        Modifier.wrapContentWidth(unbounded = true),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

/** Перемикач з кількох варіантів. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label, maxLines = 1) }
        }
    }
}

/** Головна кнопка дії: жовта з темним текстом. */
@Composable
fun YellowButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        content = content,
    )
}

/** Заголовок із перемиканням періоду ◀ ▶. */
@Composable
fun PeriodSwitcher(title: String, sub: String?, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val L = LocalStr.current
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, L.prev) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, L.next) }
    }
}

/** Вибір ставки з випадного списку (лише назви, без сум). */
@Composable
fun RatePicker(rates: List<Rate>, selectedId: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, textColor: Color = Color.Unspecified) {
    val L = LocalStr.current
    var open by remember { mutableStateOf(false) }
    val sel = rates.firstOrNull { it.id == selectedId }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (textColor == Color.Unspecified) MaterialTheme.colorScheme.primary else textColor,
            ),
        ) {
            Text(
                sel?.name ?: if (rates.isEmpty()) L.noRates else L.chooseRate,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            rates.forEach { r ->
                DropdownMenuItem(
                    text = { Text(r.name) },
                    onClick = { onSelect(r.id); open = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(title: String, initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val L = LocalStr.current
    val st = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = st) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(st.hour, st.minute)) }) { Text(L.ok) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.cancel) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val L = LocalStr.current
    val st = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = st.selectedDateMillis
                if (ms != null) onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text(L.ok) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.cancel) } },
    ) {
        DatePicker(state = st)
    }
}

/** Стовпчики тижня пн–нд. */
fun weekBars(week: Summary, today: LocalDate, L: Str): List<Bar> = (0L..6L).map { i ->
    val d = week.from.plusDays(i)
    val r = week.days.firstOrNull { it.date == d }
    Bar(L.dowShort[i.toInt()], r?.regular ?: 0, r?.overtime ?: 0, d == today)
}
