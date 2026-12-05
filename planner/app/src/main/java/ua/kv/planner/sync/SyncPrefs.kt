package ua.kv.planner.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SyncState(
    val connected: Boolean = false,
    val email: String? = null,
    val running: Boolean = false,
    val lastSync: Long = 0L,
    val error: String? = null,
    val needsReconnect: Boolean = false,
    val driveEnabled: Boolean = true,
    val calendarEnabled: Boolean = true,
    val externalEnabled: Boolean = true,
)

/** Налаштування і стан синхронізації (локально на пристрої). */
class SyncPrefs(context: Context) {
    private val p = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SyncState> = _state.asStateFlow()
    val current: SyncState get() = _state.value

    var driveFileId: String?
        get() = p.getString("driveFileId", null)
        set(v) = p.edit().putString("driveFileId", v).apply()

    private fun read() = SyncState(
        connected = p.getBoolean("connected", false),
        email = p.getString("email", null),
        lastSync = p.getLong("lastSync", 0L),
        error = p.getString("error", null),
        needsReconnect = p.getBoolean("needsReconnect", false),
        driveEnabled = p.getBoolean("drive", true),
        calendarEnabled = p.getBoolean("calendar", true),
        externalEnabled = p.getBoolean("external", true),
    )

    @Synchronized
    fun edit(change: (SyncState) -> SyncState) {
        val s = change(_state.value)
        p.edit()
            .putBoolean("connected", s.connected)
            .putString("email", s.email)
            .putLong("lastSync", s.lastSync)
            .putString("error", s.error)
            .putBoolean("needsReconnect", s.needsReconnect)
            .putBoolean("drive", s.driveEnabled)
            .putBoolean("calendar", s.calendarEnabled)
            .putBoolean("external", s.externalEnabled)
            .apply()
        _state.value = s
    }

    fun disconnect() {
        p.edit().remove("driveFileId").apply()
        edit { SyncState(driveEnabled = it.driveEnabled, calendarEnabled = it.calendarEnabled, externalEnabled = it.externalEnabled) }
    }
}
