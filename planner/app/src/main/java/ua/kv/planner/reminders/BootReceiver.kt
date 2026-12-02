package ua.kv.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Після перезавантаження, оновлення застосунку чи зміни часу — перепланувати нагадування. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.rescheduleAll(context)
        val pending = goAsync()
        ua.kv.planner.widget.TodayWidget.refresh(context) { pending.finish() }
    }
}
