package ua.worktime.tracker.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.worktime.tracker.R
import ua.worktime.tracker.data.AppData
import ua.worktime.tracker.data.Calc
import ua.worktime.tracker.data.DayResult
import ua.worktime.tracker.data.Fmt
import ua.worktime.tracker.data.Holidays
import ua.worktime.tracker.data.Shift
import ua.worktime.tracker.data.ShiftResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(
    data: AppData,
    onStart: (String) -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onAddStandard: () -> Unit,
    onAddManual: () -> Unit,
    onEdit: (Shift) -> Unit,
) {
    val L = LocalStr.current
    val today by produceState(LocalDate.now()) {
        while (true) {
            value = LocalDate.now()
            delay(20_000)
        }
    }
    val day = remember(data, today) { Calc.day(today, data.shifts.filter { it.date == today }, data.rates, data.settings) }
    val week = remember(data, today) { Calc.range(data, Calc.weekStart(today), Calc.weekEnd(today)) }
    val month = remember(data, today) { Calc.range(data, Calc.monthStart(today), Calc.monthEnd(today)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val note = data.marks[today]?.let { L.mark(it) }
            ?: if (data.settings.holidays) Holidays.of(today)?.let { L.holiday(it) } else null
        ScreenTitle(L.appTitle, L.dayLong(today) + if (note != null) " · $note" else "")

        TimerCard(data, today, day, onStart, onPause, onStop, onCancel)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val quick = day.shifts.isEmpty() && data.timer == null
            if (quick) HomeAction(L.addStandard, onAddStandard, Modifier.weight(1.5f))
            HomeAction(if (quick) L.manual else L.addShift, onAddManual, Modifier.weight(1f))
        }

        if (day.shifts.isNotEmpty()) {
            Panel(L.today) {
                HoursTiles(day.regular, day.overtime)
                Spacer(Modifier.height(8.dp))
                day.shifts.forEach { r ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShiftRow(r, onClick = { onEdit(r.shift) })
                }
            }
        }

        Panel(L.thisWeek, Fmt.period(week.from, week.to)) {
            HoursTiles(week.regular, week.overtime)
            Spacer(Modifier.height(16.dp))
            BarChart(weekBars(week, today, L), data.settings.overtimeThresholdMin, showValues = true)
        }

        Panel(L.thisMonth, L.month(today)) {
            HoursTiles(month.regular, month.overtime)
            val plan = remember(data, today) { Calc.plan(data, month.from, month.to) }
            if (plan > 0) {
                Spacer(Modifier.height(14.dp))
                PlanProgress(month.worked, plan)
            }
            if (month.hasPay) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                PayRows(month, data.settings)
            }
        }
    }
}

@Composable
private fun HomeAction(text: String, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 10.dp),
    ) {
        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
fun PlanProgress(worked: Int, plan: Int) {
    val L = LocalStr.current
    LinearProgressIndicator(
        progress = { (worked.toFloat() / plan).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(10.dp),
        color = Yellow,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(
            "${L.plan}: ${L.hours(plan)}",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (worked <= plan) "${L.planLeft}: ${L.hours(plan - worked)}" else "${L.planOver}: ${L.hours(worked - plan)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Темна картка з кільцем: прогрес до денної норми, понаднормові — помаранчевим. */
@Composable
private fun TimerCard(
    data: AppData,
    today: LocalDate,
    day: DayResult,
    onStart: (String) -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    val L = LocalStr.current
    val t = data.timer
    val s = data.settings
    val now by produceState(System.currentTimeMillis(), t) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    var picked by rememberSaveable { mutableStateOf("") }
    val rateId = data.rate(picked)?.id ?: data.rates.firstOrNull()?.id ?: ""
    var confirmCancel by remember { mutableStateOf(false) }

    // Зміна таймера належить до дати початку
    val zone = ZoneId.systemDefault()
    val started = t?.let { Instant.ofEpochMilli(it.startMs).atZone(zone) }
    val shiftDay = started?.toLocalDate() ?: today
    val earlier = if (shiftDay == today) day.worked else data.shifts.filter { it.date == shiftDay }.sumOf { it.workedMin }
    val normSec = s.overtimeThresholdMin * 60L
    val liveSec = (t?.workedMs(now) ?: 0L) / 1000
    val totalSec = earlier * 60L + liveSec
    val allOvertime = s.isOvertimeDay(shiftDay)

    Surface(color = Hero.background, contentColor = Hero.text, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Ring(totalSec, if (normSec > 0) normSec else 8 * 3600L, hasNorm = normSec > 0, allOvertime = allOvertime)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            t == null -> L.today
                            t.isPaused -> L.onPause
                            else -> L.shiftRunning
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (t != null) Yellow else Hero.muted,
                    )
                    Text(
                        if (t == null) Fmt.hm(day.worked)
                        else "%d:%02d:%02d".format(liveSec / 3600, (liveSec % 3600) / 60, liveSec % 60),
                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                    )
                    if (normSec > 0 && !allOvertime) {
                        Text(
                            if (t != null && earlier > 0) "${L.totalShort} ${Fmt.hm((totalSec / 60).toInt())} / ${Fmt.hm(s.overtimeThresholdMin)}"
                            else "${L.ofNorm} ${L.hours(s.overtimeThresholdMin)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Hero.muted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            if (t == null) {
                if (data.rates.size > 1) {
                    RatePicker(data.rates, rateId, { picked = it }, Modifier.fillMaxWidth(), Hero.text)
                    Spacer(Modifier.height(10.dp))
                }
                YellowButton(onClick = { onStart(rateId) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(L.startShift, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            } else {
                TimerFacts(data, started!!, now, totalSec, normSec, allOvertime, earlier)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Hero.text),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        if (t.isPaused) Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                        else Icon(painterResource(R.drawable.ic_pause), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (t.isPaused) L.resume else L.pause, maxLines = 1)
                    }
                    YellowButton(onClick = onStop, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Icon(painterResource(R.drawable.ic_stop), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L.finish, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                TextButton(
                    onClick = { confirmCancel = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = Hero.muted),
                ) { Text(L.cancelTimer) }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(L.cancelTimerQ) },
            text = { Text(L.cancelTimerText) },
            confirmButton = { TextButton(onClick = { confirmCancel = false; onCancel() }) { Text(L.yesCancel) } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(L.no) } },
        )
    }
}

/** Початок, пауза, коли буде виконано норму або скільки вже понаднормово. */
@Composable
private fun TimerFacts(
    data: AppData,
    started: java.time.ZonedDateTime,
    now: Long,
    totalSec: Long,
    normSec: Long,
    allOvertime: Boolean,
    earlier: Int,
) {
    val L = LocalStr.current
    val t = data.timer ?: return
    val parts = mutableListOf("${L.startedAt} ${Fmt.time(started.toLocalTime())}")
    if (started.toLocalDate() != LocalDate.now()) parts[0] += " (${Fmt.date(started.toLocalDate())})"
    val pausedMin = (t.totalPausedMs(now) / 60_000).toInt()
    if (pausedMin > 0) parts += L.breakN(pausedMin)
    if (data.rates.size > 1) data.rate(t.rateId)?.let { parts += it.name }
    Text(parts.joinToString(" · "), color = Hero.muted, textAlign = TextAlign.Center)

    // Без вимірюваної паузи при збереженні віднімається стандартна перерва
    val pendingBreak = if (t.totalPausedMs(now) < 30_000) data.settings.defaultBreakMin * 60L else 0L
    val over = if (allOvertime) totalSec else totalSec - normSec - pendingBreak
    when {
        allOvertime -> Text(L.overtimeHours, color = Hero.overtime, fontWeight = FontWeight.Bold)
        normSec <= 0 -> Unit
        over >= 60 -> Text(
            "${L.overtimeHours}: ${Fmt.hm((over / 60).toInt())}",
            color = Hero.overtime,
            fontWeight = FontWeight.Bold,
        )
        over >= 0 || earlier * 60L >= normSec -> Text(L.normDone, color = Yellow, fontWeight = FontWeight.Bold)
        else -> {
            val at = Instant.ofEpochMilli(now - over * 1000).atZone(ZoneId.systemDefault()).toLocalTime()
            Text("${L.normAt} ${Fmt.time(at)}", color = Yellow, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Ring(totalSec: Long, normSec: Long, hasNorm: Boolean, allOvertime: Boolean) {
    val base by animateFloatAsState((totalSec.toFloat() / normSec).coerceIn(0f, 1f), label = "ring")
    val extra by animateFloatAsState(
        if (hasNorm && !allOvertime) ((totalSec - normSec).toFloat() / normSec).coerceIn(0f, 1f) else 0f,
        label = "overtime",
    )
    Canvas(Modifier.size(212.dp)) {
        val w = 16.dp.toPx()
        val tl = Offset(w / 2, w / 2)
        val sz = Size(size.width - w, size.height - w)
        drawArc(Hero.track, 0f, 360f, false, tl, sz, style = Stroke(w))
        if (base > 0f) {
            drawArc(
                if (allOvertime) Hero.overtime else Yellow,
                -90f, 360f * base, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        if (extra > 0f) drawArc(Hero.overtime, -90f, 360f * extra, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Рядок зміни в списку (без ставки та оплати). */
@Composable
fun ShiftRow(r: ShiftResult, onClick: () -> Unit) {
    val L = LocalStr.current
    val sh = r.shift
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${Fmt.time(sh.start)} – ${Fmt.time(sh.end)}",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            )
            val parts = mutableListOf<String>()
            if (sh.breakMin > 0) parts += L.breakN(sh.breakMin)
            if (sh.note.isNotBlank()) parts += sh.note
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(L.hours(r.worked), fontWeight = FontWeight.Bold)
            if (r.overtime > 0) {
                Text("+${Fmt.hm(r.overtime)} ${L.overtimeShort}", style = MaterialTheme.typography.bodySmall, color = OvertimeColor)
            }
        }
    }
}
