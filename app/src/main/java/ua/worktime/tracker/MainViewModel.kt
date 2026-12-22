package ua.worktime.tracker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.worktime.tracker.data.ActiveTimer
import ua.worktime.tracker.data.AppData
import ua.worktime.tracker.data.AppSettings
import ua.worktime.tracker.data.Codec
import ua.worktime.tracker.data.DayMark
import ua.worktime.tracker.data.Rate
import ua.worktime.tracker.data.Shift
import ua.worktime.tracker.data.Storage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface StopResult {
    data class Saved(val shift: Shift) : StopResult
    /** Таймер, схоже, забули зупинити: зміну треба перевірити вручну. */
    data class Review(val shift: Shift) : StopResult
    data object TooShort : StopResult
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)
    private val _data = MutableStateFlow(storage.load())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private fun update(f: (AppData) -> AppData) {
        _data.value = f(_data.value)
        saveScope.launch { saveLock.withLock { storage.save(_data.value) } }
    }

    fun startTimer(rateId: String) = update { it.copy(timer = ActiveTimer(System.currentTimeMillis(), rateId)) }

    fun cancelTimer() = update { it.copy(timer = null) }

    fun togglePause() = update { d ->
        val t = d.timer ?: return@update d
        val now = System.currentTimeMillis()
        d.copy(
            timer = if (t.isPaused) t.copy(pausedMs = t.totalPausedMs(now), pauseStartMs = null)
            else t.copy(pauseStartMs = now),
        )
    }

    /** Зупиняє таймер і зберігає зміну. */
    fun stopTimer(): StopResult {
        val d = _data.value
        val t = d.timer ?: return StopResult.TooShort
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val start = Instant.ofEpochMilli(t.startMs).atZone(zone)
        val end = Instant.ofEpochMilli(now).atZone(zone)
        val s = Shift(
            date = start.toLocalDate(),
            start = start.toLocalTime().withSecond(0).withNano(0),
            end = end.toLocalTime().withSecond(0).withNano(0),
            rateId = t.rateId,
        )
        if (now - t.startMs > MAX_SHIFT_MS) {
            return StopResult.Review(s.copy(end = d.settings.defaultEnd, breakMin = d.settings.defaultBreakMin))
        }
        // Виміряна пауза важливіша за стандартну перерву
        val measured = ((t.totalPausedMs(now) + 30_000) / 60_000).toInt()
        val standard = d.settings.defaultBreakMin
        val shift = s.copy(
            breakMin = when {
                measured > 0 -> measured
                s.totalMin > standard -> standard
                else -> 0
            },
        )
        if (shift.workedMin <= 0) {
            update { it.copy(timer = null) }
            return StopResult.TooShort
        }
        update { it.copy(timer = null, shifts = it.shifts + shift) }
        return StopResult.Saved(shift)
    }

    fun saveShift(s: Shift) = update { d ->
        val exists = d.shifts.any { it.id == s.id }
        d.copy(shifts = if (exists) d.shifts.map { if (it.id == s.id) s else it } else d.shifts + s)
    }

    fun deleteShift(id: String) = update { d -> d.copy(shifts = d.shifts.filterNot { it.id == id }) }

    fun setMark(date: LocalDate, mark: DayMark?) = update { d ->
        d.copy(marks = if (mark == null) d.marks - date else d.marks + (date to mark))
    }

    fun saveRate(r: Rate) = update { d ->
        val exists = d.rates.any { it.id == r.id }
        d.copy(rates = if (exists) d.rates.map { if (it.id == r.id) r else it } else d.rates + r)
    }

    /** Повертає кількість змін, що використовують ставку. Видаляє лише невикористану. */
    fun deleteRate(id: String): Int {
        val used = _data.value.shifts.count { it.rateId == id } + if (_data.value.timer?.rateId == id) 1 else 0
        if (used == 0) update { d -> d.copy(rates = d.rates.filterNot { it.id == id }) }
        return used
    }

    fun saveSettings(s: AppSettings) = update { it.copy(settings = s) }

    fun backup(): String = Codec.backup(_data.value)

    /** Замінює всі дані; запущений таймер лишається. */
    fun restore(d: AppData) = update { cur -> d.copy(timer = cur.timer) }

    private companion object {
        const val MAX_SHIFT_MS = 16 * 3_600_000L
        // Живе довше за екран, щоб запис не перервався при закритті додатку
        val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val saveLock = Mutex()
    }
}
