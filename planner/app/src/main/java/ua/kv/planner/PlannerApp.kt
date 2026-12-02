package ua.kv.planner

import android.app.Application
import ua.kv.planner.data.PlannerRepository
import ua.kv.planner.data.SettingsStore
import ua.kv.planner.reminders.Notifications
import ua.kv.planner.reminders.ReminderScheduler
import ua.kv.planner.sync.ExternalEvents
import ua.kv.planner.sync.SyncPrefs
import ua.kv.planner.sync.SyncScheduler
import ua.kv.planner.widget.TodayWidget

class PlannerApp : Application() {
    lateinit var repo: PlannerRepository
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var sync: SyncPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        settings.applyTheme()
        repo = PlannerRepository(this)
        sync = SyncPrefs(this)
        ExternalEvents.load(this)
        Notifications.createChannel(this)
        repo.onChanged = { fromSync ->
            ReminderScheduler.rescheduleAll(this)
            TodayWidget.refresh(this)
            if (!fromSync) SyncScheduler.requestSoon(this)
        }
        ReminderScheduler.rescheduleAll(this)
        if (sync.current.connected) SyncScheduler.schedulePeriodic(this)
    }

    companion object {
        lateinit var instance: PlannerApp
            private set
        val repo: PlannerRepository get() = instance.repo
        val settings: SettingsStore get() = instance.settings
        val sync: SyncPrefs get() = instance.sync
    }
}
