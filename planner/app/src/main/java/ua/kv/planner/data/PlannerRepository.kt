package ua.kv.planner.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Зберігає всі дані в одному JSON-файлі у внутрішній пам'яті застосунку.
 * Кожна зміна записує файл атомарно і сповіщає слухача (перепланування нагадувань).
 */
class PlannerRepository(context: Context) {

    private val file = File(context.filesDir, "planner.json")
    private val lock = Any()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<PlannerData> = _data.asStateFlow()

    /** Викликається після кожної зміни; fromSync = true, якщо зміну принесла синхронізація. */
    var onChanged: ((fromSync: Boolean) -> Unit)? = null

    val current: PlannerData get() = _data.value

    private fun load(): PlannerData {
        if (!file.exists()) return PlannerData()
        return try {
            json.decodeFromString(PlannerData.serializer(), file.readText())
        } catch (e: Exception) {
            file.copyTo(File(file.parentFile, "planner-corrupted-${System.currentTimeMillis()}.json"), overwrite = true)
            PlannerData()
        }
    }

    private fun save(d: PlannerData) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(PlannerData.serializer(), d))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    private fun update(fromSync: Boolean = false, transform: (PlannerData) -> PlannerData) {
        synchronized(lock) {
            val old = _data.value
            val new = transform(old)
            if (new === old || new == old) return
            _data.value = new
            save(new)
        }
        onChanged?.invoke(fromSync)
    }

    // ───────────── Синхронізація ─────────────

    /** Злити дані з іншого пристрою (Google Drive). */
    fun mergeRemote(remote: PlannerData) = update(fromSync = true) { SyncMerge.merge(it, remote) }

    /**
     * Застосувати зміни із Google Календаря. Кожна пара: (updatedAt завдання на момент читання, нова версія).
     * Якщо користувач встиг змінити завдання під час синхронізації — його версія залишається.
     * null у першому елементі означає нове завдання.
     */
    fun applySyncUpdates(updates: List<Pair<Long?, Task>>) {
        if (updates.isEmpty()) return
        update(fromSync = true) { d ->
            val byId = updates.associateBy { it.second.id }
            val existing = d.tasks.map { t ->
                val u = byId[t.id]
                if (u != null && u.first == t.updatedAt) u.second else t
            }
            val known = d.tasks.mapTo(HashSet()) { it.id }
            val added = updates.filter { it.first == null && it.second.id !in known && it.second.id !in d.deleted }.map { it.second }
            d.copy(tasks = existing + added)
        }
    }

    // ───────────── Завдання ─────────────

    fun upsertTask(task: Task) = update { d ->
        val t = task.copy(updatedAt = System.currentTimeMillis())
        val exists = d.tasks.any { it.id == t.id }
        d.copy(tasks = if (exists) d.tasks.map { if (it.id == t.id) t else it } else d.tasks + t)
    }

    /** Видаляє завдання разом з усіма підзавданнями. */
    fun deleteTask(id: String) = update { d ->
        val ids = d.descendantIds(id) + id
        val now = System.currentTimeMillis()
        d.copy(
            tasks = d.tasks.filterNot { it.id in ids },
            deleted = d.deleted + ids.associateWith { now },
        )
    }

    fun setStatus(id: String, status: TaskStatus) = update { d ->
        val now = System.currentTimeMillis()
        d.copy(tasks = d.tasks.map {
            if (it.id == id) it.copy(
                status = status,
                updatedAt = now,
                completedAt = if (status == TaskStatus.DONE) now else null,
            ) else it
        })
    }

    /**
     * Позначає завдання виконаним. Повторюване завдання переходить на наступну дату,
     * а його підзавдання знову стають невиконаними.
     * Повертає id батьківського завдання, якщо всі його підзавдання тепер виконані.
     */
    fun completeTask(id: String): String? {
        var prompt: String? = null
        update { d ->
            val t = d.task(id) ?: return@update d
            val now = System.currentTimeMillis()
            val start = t.localDate
            val next = if (t.recurrence.isRepeating && start != null) {
                RecurrenceEngine.nextAfter(start, t.recurrence, start)
            } else null

            val newTasks = if (next != null) {
                val desc = d.descendantIds(id)
                d.tasks.map {
                    when {
                        it.id == id -> it.copy(
                            date = next.toString(),
                            status = TaskStatus.TODO,
                            completedAt = now,
                            completionCount = it.completionCount + 1,
                            updatedAt = now,
                        )
                        it.id in desc && it.status != TaskStatus.CANCELLED ->
                            it.copy(status = TaskStatus.TODO, completedAt = null, updatedAt = now)
                        else -> it
                    }
                }
            } else {
                d.tasks.map {
                    if (it.id == id) it.copy(
                        status = TaskStatus.DONE,
                        completedAt = now,
                        completionCount = it.completionCount + 1,
                        updatedAt = now,
                    ) else it
                }
            }
            val nd = d.copy(tasks = newTasks)
            if (next == null) {
                val parent = nd.task(t.parentId)
                if (parent != null && !parent.isClosed && nd.allChildrenDone(parent.id)) prompt = parent.id
            }
            nd
        }
        return prompt
    }

    // ───────────── Сфери ─────────────

    fun upsertSphere(sphere: Sphere) = update { d ->
        val s = sphere.copy(updatedAt = System.currentTimeMillis())
        val exists = d.spheres.any { it.id == s.id }
        d.copy(
            spheres = if (exists) d.spheres.map { if (it.id == s.id) s else it }
            else d.spheres + s.copy(order = (d.spheres.maxOfOrNull { it.order } ?: -1) + 1)
        )
    }

    fun deleteSphere(id: String) = update { d ->
        val now = System.currentTimeMillis()
        d.copy(
            spheres = d.spheres.filterNot { it.id == id },
            tasks = d.tasks.map {
                if (id in it.sphereIds) it.copy(sphereIds = it.sphereIds - id, updatedAt = now) else it
            },
            deleted = d.deleted + (id to now),
        )
    }

    fun moveSphere(id: String, delta: Int) = update { d ->
        val list = d.spheres.sortedBy { it.order }.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@update d
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        val now = System.currentTimeMillis()
        d.copy(spheres = list.mapIndexed { idx, s -> if (s.order != idx) s.copy(order = idx, updatedAt = now) else s })
    }

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
