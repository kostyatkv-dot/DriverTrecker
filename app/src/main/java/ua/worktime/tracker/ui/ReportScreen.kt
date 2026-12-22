package ua.worktime.tracker.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.worktime.tracker.R
import ua.worktime.tracker.data.AppData
import ua.worktime.tracker.data.Calc
import ua.worktime.tracker.data.DayMark
import ua.worktime.tracker.data.Export
import ua.worktime.tracker.data.Fmt
import ua.worktime.tracker.data.Str
import ua.worktime.tracker.data.Summary
import java.time.LocalDate

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

private enum class Period { WEEK, MONTH, YEAR }

@Composable
fun ReportScreen(data: AppData, toast: (String) -> Unit) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val from = when (period) {
        Period.WEEK -> Calc.weekStart(anchor)
        Period.MONTH -> Calc.monthStart(anchor)
        Period.YEAR -> anchor.withDayOfYear(1)
    }
    val to = when (period) {
        Period.WEEK -> Calc.weekEnd(anchor)
        Period.MONTH -> Calc.monthEnd(anchor)
        Period.YEAR -> LocalDate.of(anchor.year, 12, 31)
    }
    val sum = remember(data, from, to) { Calc.range(data, from, to) }
    val marks = remember(data, from, to) { Calc.marks(data, from, to) }
    val s = data.settings
    val L = LocalStr.current
    val heading = when (period) {
        Period.WEEK -> L.week
        Period.MONTH -> L.month(from)
        Period.YEAR -> from.year.toString()
    }
    val title = if (period == Period.WEEK) "${L.week} ${Fmt.period(from, to)}" else heading
    val fileTitle = when (period) {
        Period.WEEK -> "${L.week}_$from"
        Period.MONTH -> "%04d-%02d".format(from.year, from.monthValue)
        Period.YEAR -> from.year.toString()
    }

    val ctx = LocalContext.current
    val write by rememberUpdatedState { out: java.io.OutputStream -> Export.write(out, sum, title, s, L, marks) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        if (uri != null) {
            try {
                val out = ctx.contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
                out.use { write(it) }
                toast(L.excelSaved)
            } catch (e: Exception) {
                toast("${L.saveError}: ${e.message ?: ""}")
            }
        }
    }

    fun shift(n: Long) {
        anchor = when (period) {
            Period.WEEK -> anchor.plusWeeks(n)
            Period.MONTH -> anchor.plusMonths(n)
            Period.YEAR -> anchor.plusYears(n)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(L.report)
        Segmented(
            listOf(Period.WEEK to L.week, Period.MONTH to L.monthLbl, Period.YEAR to L.year),
            period,
            { period = it },
        )
        PeriodSwitcher(heading, Fmt.period(from, to), onPrev = { shift(-1) }, onNext = { shift(1) })

        Panel(L.hoursTitle) {
            HoursTiles(sum.regular, sum.overtime)
            if (L.overtimeRule(s).isNotEmpty()) {
                Text(
                    "${L.overtimeHours}: ${L.overtimeRule(s)}",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            BarChart(
                bars(period, sum, L),
                if (period == Period.YEAR) 0 else s.overtimeThresholdMin,
                showValues = period == Period.WEEK,
            )
            Spacer(Modifier.height(12.dp))
            StatRow(L.workDays, sum.daysWorked.toString())
            if (marks.isNotEmpty()) {
                StatRow(L.absences, DayMark.entries.sumOf { marks[it] ?: 0 }.toString())
                DayMark.entries.forEach { m -> marks[m]?.let { StatRow("   ${L.mark(m)}", it.toString(), markColor(m)) } }
            }
            val plan = remember(data, from, to) { Calc.plan(data, from, to) }
            if (period == Period.MONTH && plan > 0) {
                Spacer(Modifier.height(10.dp))
                PlanProgress(sum.worked, plan)
            }
        }

        Panel(L.salary) {
            if (!sum.hasPay) {
                Text(
                    if (sum.days.isEmpty()) L.emptyPeriod else L.setRateHint,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                PayRows(sum, s)
                val rates = sum.byRate
                if (rates.size > 1) {
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Text(L.byRates, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    rates.forEach { r ->
                        StatRow("${r.name} (${L.hours(r.regular + r.overtime)})", L.money(r.pay, s.currency))
                    }
                }
            }
        }

        if (sum.days.isNotEmpty()) {
            if (period == Period.YEAR) {
                Panel(L.byMonths) {
                    sum.days.groupBy { it.date.monthValue }.forEach { (m, days) ->
                        PeriodRow(L.months[m - 1], days.sumOf { it.worked }, days.sumOf { it.overtime })
                    }
                }
            } else {
                Panel(L.byDays) {
                    sum.days.forEach { d -> PeriodRow(L.dayTitle(d.date), d.worked, d.overtime) }
                }
            }
        }

        YellowButton(
            onClick = { launcher.launch(Export.fileName(L, fileTitle)) },
            enabled = sum.days.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.ic_download), null)
            Spacer(Modifier.width(8.dp))
            Text(L.exportExcel, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PeriodRow(label: String, worked: Int, overtime: Int) {
    val L = LocalStr.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        if (overtime > 0) {
            Text("+${Fmt.hm(overtime)}", color = OvertimeColor, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(12.dp))
        }
        Text(L.hours(worked), fontWeight = FontWeight.Medium)
    }
}

private fun bars(period: Period, sum: Summary, L: Str): List<Bar> {
    val today = LocalDate.now()
    return when (period) {
        Period.WEEK -> weekBars(sum, today, L)
        Period.MONTH -> {
            val byDate = sum.days.associateBy { it.date }
            (1..sum.to.dayOfMonth).map { n ->
                val d = sum.from.withDayOfMonth(n)
                val label = if (n == 1 || n % 5 == 0) n.toString() else ""
                Bar(label, byDate[d]?.regular ?: 0, byDate[d]?.overtime ?: 0, d == today)
            }
        }
        Period.YEAR -> (1..12).map { m ->
            val days = sum.days.filter { it.date.monthValue == m }
            Bar(
                m.toString(),
                days.sumOf { it.regular },
                days.sumOf { it.overtime },
                sum.from.year == today.year && m == today.monthValue,
            )
        }
    }
}
