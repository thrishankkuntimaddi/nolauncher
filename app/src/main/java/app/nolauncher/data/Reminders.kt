package app.nolauncher.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.nolauncher.MainActivity
import app.nolauncher.NoLauncherApp
import app.nolauncher.R

/** Alarms and notifications for tasks that have a time. Everything stays on the phone. */
object Reminders {
    private const val CHANNEL = "reminders"
    const val ACTION_DONE = "app.nolauncher.TASK_DONE"
    private const val ACTION_DUE = "app.nolauncher.TASK_DUE"
    const val EXTRA_TASK = "task"

    private fun alarms(context: Context) = ContextCompat.getSystemService(context, AlarmManager::class.java)!!

    /** Without this Android may deliver a reminder some minutes late. */
    fun onTime(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms(context).canScheduleExactAlarms()

    fun canNotify(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun intent(context: Context, action: String, id: Long) = PendingIntent.getBroadcast(
        context, 0,
        // The data makes each task's intent distinct.
        Intent(context, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("nolauncher:task/$id")).putExtra(EXTRA_TASK, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context, id: Long, at: Long) {
        val pi = intent(context, ACTION_DUE, id)
        val am = alarms(context)
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            onTime(context) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(context: Context, id: Long) = alarms(context).cancel(intent(context, ACTION_DUE, id))

    /** Takes a reminder that already showed off the notification shade. */
    fun dismiss(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel("$id", 0)

    fun show(context: Context, task: Task) {
        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_HIGH))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_TASKS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            "${task.id}", 0,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_task)
                .setContentTitle(task.text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, "Done", intent(context, ACTION_DONE, task.id))
                .build(),
        )
    }
}

/** A reminder is due, "Done" was tapped on one, or the phone restarted or changed its clock. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val todos = (context.applicationContext as NoLauncherApp).todos
        if (intent.action == Reminders.ACTION_DONE) {
            val id = intent.getLongExtra(Reminders.EXTRA_TASK, 0)
            todos.finish(id)
            Reminders.dismiss(context, id)
        } else {
            todos.syncReminders()
        }
    }
}
