package com.fitbuddy.core.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fitbuddy.MainActivity
import com.fitbuddy.R
import com.fitbuddy.feature.workout.RestAlarm

/** Whether a FitBuddy screen is visible; the rest reminder is only useful when it is not. */
object AppVisibility {
    @Volatile
    var isForeground: Boolean = false
}

/**
 * Inexact alarm for the end of a rest. It may arrive a little late in battery saving
 * modes, which is fine for a reminder: the timer on screen is computed from the stored
 * deadline and is always right. No exact-alarm permission is needed.
 */
class AndroidRestAlarm(private val context: Context) : RestAlarm {

    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)

    private fun pendingIntent() = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, RestEndedReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    override fun schedule(atMillis: Long) {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pendingIntent())
    }

    override fun cancel() {
        alarmManager.cancel(pendingIntent())
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    companion object {
        private const val REQUEST_CODE = 6
        const val NOTIFICATION_ID = 6
        const val CHANNEL_ID = "rest_timer"
    }
}

class RestEndedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (AppVisibility.isForeground || !canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AndroidRestAlarm.CHANNEL_ID,
                context.getString(R.string.notification_channel_rest),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, AndroidRestAlarm.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_workouts)
            .setContentTitle(context.getString(R.string.notification_rest_title))
            .setContentText(context.getString(R.string.notification_rest_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(AndroidRestAlarm.NOTIFICATION_ID, notification)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
