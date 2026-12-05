package ua.kv.planner.data

/**
 * Злиття даних двох пристроїв: для кожного запису перемагає новіша версія (updatedAt),
 * видалення (deleted) перемагає, якщо воно пізніше за останню зміну запису.
 */
object SyncMerge {
    private const val TOMBSTONE_TTL_MS = 365L * 24 * 60 * 60 * 1000

    fun merge(local: PlannerData, remote: PlannerData, now: Long = System.currentTimeMillis()): PlannerData {
        val deleted = (local.deleted.keys + remote.deleted.keys)
            .associateWith { maxOf(local.deleted[it] ?: 0L, remote.deleted[it] ?: 0L) }
            .filterValues { now - it < TOMBSTONE_TTL_MS }

        fun <T> mergeList(a: List<T>, b: List<T>, id: (T) -> String, upd: (T) -> Long): List<T> {
            val map = LinkedHashMap<String, T>()
            for (x in a) map[id(x)] = x
            for (x in b) {
                val cur = map[id(x)]
                if (cur == null || upd(x) > upd(cur)) map[id(x)] = x
            }
            return map.values.filter { x ->
                val d = deleted[id(x)]
                d == null || upd(x) > d
            }
        }

        val merged = PlannerData(
            version = maxOf(local.version, remote.version),
            spheres = mergeList(local.spheres, remote.spheres, { it.id }, { it.updatedAt }),
            tasks = mergeList(local.tasks, remote.tasks, { it.id }, { it.updatedAt }),
            deleted = deleted,
        )
        return if (merged == local) local else merged
    }
}
