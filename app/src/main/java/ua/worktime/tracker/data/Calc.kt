package ua.worktime.tracker.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class ShiftResult(
    val shift: Shift,
    val rate: Rate?,
    val worked: Int,
    val regular: Int,
    val overtime: Int,
    val regularPay: Double,
    val overtimePay: Double,
) {
    val pay: Double get() = regularPay + overtimePay
}

data class DayResult(val date: LocalDate, val shifts: List<ShiftResult>) {
    val worked: Int get() = shifts.sumOf { it.worked }
    val regular: Int get() = shifts.sumOf { it.regular }
    val overtime: Int get() = shifts.sumOf { it.overtime }
    val pay: Double get() = shifts.sumOf { it.pay }
}

data class RateTotal(
    val name: String,
    val hourly: Double,
    val regular: Int,
    val overtime: Int,
    val regularPay: Double,
    val overtimePay: Double,
) {
    val pay: Double get() = regularPay + overtimePay
}

data class Summary(val from: LocalDate, val to: LocalDate, val days: List<DayResult>) {
    val worked: Int get() = days.sumOf { it.worked }
    val regular: Int get() = days.sumOf { it.regular }
    val overtime: Int get() = days.sumOf { it.overtime }
    val regularPay: Double get() = days.sumOf { d -> d.shifts.sumOf { it.regularPay } }
    val overtimePay: Double get() = days.sumOf { d -> d.shifts.sumOf { it.overtimePay } }
    val pay: Double get() = regularPay + overtimePay
    val daysWorked: Int get() = days.count { it.worked > 0 }
    val hasPay: Boolean get() = days.any { d -> d.shifts.any { (it.rate?.hourly ?: 0.0) > 0.0 } }

    val byRate: List<RateTotal>
        get() = days.flatMap { it.shifts }
            .groupBy { it.rate?.id ?: "" }
            .map { (_, list) ->
                val r = list.first().rate
                RateTotal(
                    name = r?.name ?: "—",
                    hourly = r?.hourly ?: 0.0,
                    regular = list.sumOf { it.regular },
                    overtime = list.sumOf { it.overtime },
                    regularPay = list.sumOf { it.regularPay },
                    overtimePay = list.sumOf { it.overtimePay },
                )
            }
            .sortedByDescending { it.regular + it.overtime }
}

object Calc {
    /**
     * Розрахунок одного дня. Понаднормові — хвилини понад денний поріг.
     * Якщо змін декілька, понаднормовими стають найпізніші хвилини дня
     * і оплачуються за ставкою тієї зміни, на яку вони припали.
     * У понаднормовий день (субота, якщо увімкнено) всі години — понаднормові.
     */
    fun day(date: LocalDate, shifts: List<Shift>, rates: List<Rate>, s: AppSettings): DayResult {
        var acc = 0
        val factor = 1.0 + s.overtimePercent / 100.0
        val allOvertime = s.isOvertimeDay(date)
        val results = shifts.sortedBy { it.start }.map { sh ->
            val w = sh.workedMin
            val reg = if (allOvertime) 0
            else if (s.overtimeThresholdMin <= 0) w
            else (s.overtimeThresholdMin - acc).coerceIn(0, w)
            val ot = w - reg
            acc += w
            val rate = rates.firstOrNull { it.id == sh.rateId }
            val h = rate?.hourly ?: 0.0
            ShiftResult(
                shift = sh,
                rate = rate,
                worked = w,
                regular = reg,
                overtime = ot,
                regularPay = reg / 60.0 * h,
                overtimePay = ot / 60.0 * h * factor,
            )
        }
        return DayResult(date, results)
    }

    /** Підсумок за період [from; to] включно. Дні без змін не включаються. */
    fun range(data: AppData, from: LocalDate, to: LocalDate): Summary {
        val days = data.shifts
            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .groupBy { it.date }
            .toSortedMap()
            .map { (d, list) -> day(d, list, data.rates, data.settings) }
        return Summary(from, to, days)
    }

    /**
     * План годин за період, хвилини: будні без свят і без позначок відпустки,
     * лікарняного чи вихідного, помножені на денну норму.
     */
    fun plan(data: AppData, from: LocalDate, to: LocalDate): Int {
        val norm = data.settings.overtimeThresholdMin
        if (norm <= 0) return 0
        var days = 0
        var d = from
        while (!d.isAfter(to)) {
            val weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            val holiday = data.settings.holidays && Holidays.of(d) != null
            if (!weekend && !holiday && d !in data.marks) days++
            d = d.plusDays(1)
        }
        return days * norm
    }

    fun marks(data: AppData, from: LocalDate, to: LocalDate): Map<DayMark, Int> =
        data.marks.filterKeys { !it.isBefore(from) && !it.isAfter(to) }.values.groupingBy { it }.eachCount()

    /** Чи перетинається зміна з іншими (враховує перехід через північ). */
    fun overlaps(shift: Shift, all: List<Shift>): Boolean {
        val s = shift.date.atTime(shift.start)
        val e = s.plusMinutes(shift.totalMin.toLong())
        return all.any { o ->
            val os = o.date.atTime(o.start)
            val oe = os.plusMinutes(o.totalMin.toLong())
            o.id != shift.id && s < oe && os < e
        }
    }

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun weekEnd(d: LocalDate): LocalDate = weekStart(d).plusDays(6)
    fun monthStart(d: LocalDate): LocalDate = d.withDayOfMonth(1)
    fun monthEnd(d: LocalDate): LocalDate = d.withDayOfMonth(d.lengthOfMonth())
}
