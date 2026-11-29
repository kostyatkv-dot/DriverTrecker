package ua.kv.planner.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class Priority { LOW, MEDIUM, HIGH, URGENT }

@Serializable
enum class TaskStatus { TODO, IN_PROGRESS, WAITING, DONE, CANCELLED }

/** Хто виконує: самостійно, із залученням інших, або повністю делеговано. */
@Serializable
enum class Execution { SELF, WITH_OTHERS, DELEGATED }

@Serializable
enum class Frequency { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }

/** Довгий горизонт для цілей. */
@Serializable
enum class Horizon { NONE, QUARTER, YEAR }

@Serializable
data class Recurrence(
    val frequency: Frequency = Frequency.NONE,
    /** Кожні N днів/тижнів/місяців/років. */
    val interval: Int = 1,
    /** Для щотижневого повторення: 1 = понеділок … 7 = неділя. */
    val daysOfWeek: List<Int> = emptyList(),
    /** Дата завершення повторень (yyyy-MM-dd) або null. */
    val until: String? = null,
) {
    val isRepeating: Boolean get() = frequency != Frequency.NONE
}

@Serializable
enum class ReminderType { BEFORE_START, AT_DATE_TIME }

@Serializable
data class Reminder(
    val id: String = newId(),
    val type: ReminderType = ReminderType.BEFORE_START,
    /** Для BEFORE_START: за скільки хвилин до початку (0 = у момент початку). */
    val minutesBefore: Int = 15,
    /** Для AT_DATE_TIME: yyyy-MM-ddTHH:mm. */
    val dateTime: String? = null,
    /** Для AT_DATE_TIME: власне повторення нагадування. */
    val repeat: Recurrence = Recurrence(),
)

@Serializable
data class Sphere(
    val id: String = newId(),
    val name: String,
    val emoji: String = "⭐",
    val color: Long = 0xFF5C6BC0,
    val order: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class Task(
    val id: String = newId(),
    val parentId: String? = null,
    val title: String = "",
    val notes: String = "",
    val sphereIds: List<String> = emptyList(),
    /** yyyy-MM-dd. Для повторюваних — дата найближчого невиконаного повторення. */
    val date: String? = null,
    /** HH:mm або null (на весь день). */
    val time: String? = null,
    val durationMinutes: Int? = null,
    val priority: Priority = Priority.MEDIUM,
    val recurrence: Recurrence = Recurrence(),
    val execution: Execution = Execution.SELF,
    /** Кого залучити / кому делеговано. */
    val people: String = "",
    val risks: String = "",
    val resources: String = "",
    val status: TaskStatus = TaskStatus.TODO,
    val reminders: List<Reminder> = emptyList(),
    val horizon: Horizon = Horizon.NONE,
    val goalYear: Int? = null,
    /** Номер кварталу 1..4 для Horizon.QUARTER. */
    val goalQuarter: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val completionCount: Int = 0,
) {
    val localDate: LocalDate? get() = parseDate(date)
    val localTime: LocalTime? get() = parseTime(time)
    val isDone: Boolean get() = status == TaskStatus.DONE
    val isClosed: Boolean get() = status == TaskStatus.DONE || status == TaskStatus.CANCELLED
}

@Serializable
data class PlannerData(
    val version: Int = 1,
    val spheres: List<Sphere> = emptyList(),
    val tasks: List<Task> = emptyList(),
    /** Видалені id → час видалення (для майбутньої синхронізації). */
    val deleted: Map<String, Long> = emptyMap(),
) {
    fun task(id: String?): Task? = id?.let { i -> tasks.firstOrNull { it.id == i } }
    fun sphere(id: String): Sphere? = spheres.firstOrNull { it.id == id }
    fun children(id: String): List<Task> = tasks.filter { it.parentId == id }.sortedForList()

    fun descendantIds(id: String): Set<String> {
        val result = mutableSetOf<String>()
        val queue = ArrayDeque(listOf(id))
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (t in tasks) if (t.parentId == cur && result.add(t.id)) queue.addLast(t.id)
        }
        return result
    }

    /** Ланцюжок предків від кореня до безпосереднього батька. */
    fun ancestors(id: String): List<Task> {
        val result = mutableListOf<Task>()
        var cur = task(id)?.parentId
        val seen = mutableSetOf<String>()
        while (cur != null && seen.add(cur)) {
            val p = task(cur) ?: break
            result.add(0, p)
            cur = p.parentId
        }
        return result
    }

    /** Прогрес за безпосередніми підзавданнями: (виконано, усього), скасовані не рахуються. */
    fun progress(id: String): Pair<Int, Int> {
        val kids = tasks.filter { it.parentId == id && it.status != TaskStatus.CANCELLED }
        return kids.count { it.isDone } to kids.size
    }

    fun allChildrenDone(id: String): Boolean {
        val (done, total) = progress(id)
        return total > 0 && done == total
    }
}

fun List<Task>.sortedForList(): List<Task> = sortedWith(
    compareBy<Task> { it.isClosed }
        .thenBy { it.date ?: "9999" }
        .thenBy { it.time ?: "99" }
        .thenByDescending { it.priority.ordinal }
        .thenBy { it.createdAt }
)

fun parseDate(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
fun parseTime(s: String?): LocalTime? = s?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
