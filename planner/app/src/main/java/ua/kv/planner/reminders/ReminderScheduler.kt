package ua.kv.planner.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import ua.kv.planner.PlannerApp
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.RecurrenceEngine
import ua.kv.planner.data.Reminder
import ua.kv.planner.data.ReminderType
import ua.kv.planner.data.Task
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {
    private const val PREFS = "scheduled_reminders"
    private const val KEY = "keys"
    val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

    /** Найближчий момент спрацювання нагадування після [now], або null. */
    fun nextTrigger(task: Task, reminder: Reminder, now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        if (task.isClosed) return null
        return when (reminder.type) {
            ReminderType.BEFORE_START -> {
                val start = task.localDate ?: return null
                val time = task.localTime ?: DEFAULT_TIME
                val offsetDays = reminder.minutesBefore / (24 * 60) + 1L
                val from = maxOf(start, now.toLocalDate())
                RecurrenceEngine.occurrences(start, task.recurrence, from, from.plusDays(offsetDays + 800), limit = 60)
                    .asSequence()
                    .map { LocalDateTime.of(it, time).minusMinutes(reminder.minutesBefore.toLong()) }
                    .firstOrNull { it.isAfter(now) }
            }
            ReminderType.AT_DATE_TIME -> {
                val dt = reminder.dateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
                if (!reminder.repeat.isRepeating) return dt.takeIf { it.isAfter(now) }
                val from = maxOf(dt.toLocalDate(), now.toLocalDate())
                RecurrenceEngine.occurrences(dt.toLocalDate(), reminder.repeat, from, from.plusDays(800), limit = 3)
                    .asSequence()
                    .map { LocalDateTime.of(it, dt.toLocalTime()) }
                    .firstOrNull { it.isAfter(now) }
            }
        }
    }

    private fun key(taskId: String, reminderId: String) = "$taskId/$reminderId"

    private fun intentFor(context: Context, key: String): Intent =
        Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            data = Uri.parse("planner://reminder/$key")
            putExtra(ReminderReceiver.EXTRA_TASK_ID, key.substringBefore('/'))
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, key.substringAfter('/'))
        }

    @Synchronized
    fun rescheduleAll(context: Context, data: PlannerData = PlannerApp.repo.current) {
        val am = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getStringSet(KEY, emptySet()) ?: emptySet()
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()

        val desired = mutableMapOf<String, Long>()
        for (task in data.tasks) {
            for (rem in task.reminders) {
                val t = nextTrigger(task, rem, now) ?: continue
                desired[key(task.id, rem.id)] = t.atZone(zone).toInstant().toEpochMilli()
            }
        }

        for (k in old - desired.keys) {
            PendingIntent.getBroadcast(
                context, 0, intentFor(context, k),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
            )?.let { am.cancel(it); it.cancel() }
        }
        for ((k, millis) in desired) {
            val pi = PendingIntent.getBroadcast(
                context, 0, intentFor(context, k),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            setAlarm(am, millis, pi)
        }
        prefs.edit().putStringSet(KEY, desired.keys.toSet()).apply()
        scheduleMidnight(context, am)
    }

    /** Оновити віджет після півночі, коли настає новий день. */
    private fun scheduleMidnight(context: Context, am: AlarmManager) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_MIDNIGHT
            data = Uri.parse("planner://midnight")
        }
        val pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val next = java.time.LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000
        am.set(AlarmManager.RTC, next, pi)
    }

    fun snooze(context: Context, taskId: String, minutes: Long = 10) {
        val am = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            data = Uri.parse("planner://snooze/$taskId")
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, "snooze")
        }
        val pi = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setAlarm(am, System.currentTimeMillis() + minutes * 60_000, pi)
    }

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    private fun setAlarm(am: AlarmManager, millis: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }
}
