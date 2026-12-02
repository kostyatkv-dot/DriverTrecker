package ua.kv.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import ua.kv.planner.PlannerApp
import ua.kv.planner.widget.TodayWidget

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = PlannerApp.repo
        if (intent.action == ACTION_MIDNIGHT) {
            ReminderScheduler.rescheduleAll(context)
            val pending = goAsync()
            TodayWidget.refresh(context) { pending.finish() }
            return
        }
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        when (intent.action) {
            ACTION_FIRE -> {
                val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: "snooze"
                val data = repo.current
                val task = data.task(taskId)
                if (task != null && !task.isClosed) Notifications.show(context, data, task, reminderId)
                // Запланувати наступне спрацювання (для повторюваних завдань і нагадувань).
                ReminderScheduler.rescheduleAll(context)
            }
            ACTION_DONE -> {
                NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIF_ID, 0))
                repo.completeTask(taskId)
            }
            ACTION_SNOOZE -> {
                NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIF_ID, 0))
                ReminderScheduler.snooze(context, taskId)
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "ua.kv.planner.REMINDER_FIRE"
        const val ACTION_DONE = "ua.kv.planner.REMINDER_DONE"
        const val ACTION_SNOOZE = "ua.kv.planner.REMINDER_SNOOZE"
        const val ACTION_MIDNIGHT = "ua.kv.planner.MIDNIGHT"
        const val EXTRA_TASK_ID = "taskId"
        const val EXTRA_REMINDER_ID = "reminderId"
        const val EXTRA_NOTIF_ID = "notifId"
    }
}
