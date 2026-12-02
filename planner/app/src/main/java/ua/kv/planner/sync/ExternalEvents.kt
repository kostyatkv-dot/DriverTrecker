package ua.kv.planner.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import ua.kv.planner.data.PlannerRepository
import ua.kv.planner.data.parseDate
import java.io.File
import java.time.LocalDate

/** Подія з інших календарів користувача (лише для показу). */
@Serializable
data class ExternalEvent(
    val id: String,
    val calendar: String,
    val color: Long,
    val title: String,
    val startDate: String,
    /** HH:mm або null для подій на весь день. */
    val startTime: String? = null,
    /** Для подій на весь день — дата після останнього дня (як у Google). */
    val endDate: String,
    val durationMinutes: Int? = null,
    val link: String? = null,
) {
    fun occursOn(day: LocalDate): Boolean {
        val s = parseDate(startDate) ?: return false
        if (startTime != null) return s == day
        val e = parseDate(endDate) ?: s.plusDays(1)
        return !day.isBefore(s) && day.isBefore(e)
    }
}

object ExternalEvents {
    private val serializer = ListSerializer(ExternalEvent.serializer())
    private val _events = MutableStateFlow<List<ExternalEvent>>(emptyList())
    val events: StateFlow<List<ExternalEvent>> = _events.asStateFlow()

    private fun file(context: Context) = File(context.filesDir, "external_events.json")

    fun load(context: Context) {
        val f = file(context)
        _events.value = if (f.exists()) runCatching {
            PlannerRepository.json.decodeFromString(serializer, f.readText())
        }.getOrDefault(emptyList()) else emptyList()
    }

    fun save(context: Context, list: List<ExternalEvent>) {
        file(context).writeText(PlannerRepository.json.encodeToString(serializer, list))
        _events.value = list
    }

    fun clear(context: Context) = save(context, emptyList())
}
