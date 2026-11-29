package ua.kv.planner

import android.app.Application
import ua.kv.planner.data.PlannerRepository
import ua.kv.planner.data.SettingsStore
import ua.kv.planner.reminders.Notifications
import ua.kv.planner.reminders.ReminderScheduler

class PlannerApp : Application() {
    lateinit var repo: PlannerRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        settings.applyTheme()
        repo = PlannerRepository(this)
        Notifications.createChannel(this)
        repo.onChanged = { ReminderScheduler.rescheduleAll(this) }
        ReminderScheduler.rescheduleAll(this)
    }

    companion object {
        lateinit var instance: PlannerApp
            private set
        val repo: PlannerRepository get() = instance.repo
        val settings: SettingsStore get() = instance.settings
    }
}
