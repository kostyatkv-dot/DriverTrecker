package ua.kv.planner.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.kv.planner.MainActivity
import ua.kv.planner.R
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.Task

object Notifications {
    const val CHANNEL_ID = "reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.channel_reminders_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notificationId(taskId: String, reminderId: String): Int = "$taskId|$reminderId".hashCode()

    fun show(context: Context, data: PlannerData, task: Task, reminderId: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val notifId = notificationId(task.id, reminderId)
        val path = data.ancestors(task.id).joinToString(" › ") { it.title }
        val whenText = listOfNotNull(task.date, task.time).joinToString(" ")
        val body = listOf(path, whenText).filter { it.isNotBlank() }.joinToString(" · ")

        val open = PendingIntent.getActivity(
            context, notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_TASK_ID, task.id)
                setData(Uri.parse("planner://open/${task.id}"))
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val done = actionIntent(context, ReminderReceiver.ACTION_DONE, task.id, notifId)
        val snooze = actionIntent(context, ReminderReceiver.ACTION_SNOOZE, task.id, notifId)

        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(body.ifBlank { context.getString(R.string.reminder) })
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(body, task.notes).filter { it.isNotBlank() }.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_done), done)
            .addAction(0, context.getString(R.string.action_snooze), snooze)
            .build()
        NotificationManagerCompat.from(context).notify(notifId, n)
    }

    private fun actionIntent(context: Context, action: String, taskId: String, notifId: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ReminderReceiver::class.java).apply {
                this.action = action
                data = Uri.parse("planner://$action/$taskId/$notifId")
                putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
                putExtra(ReminderReceiver.EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
