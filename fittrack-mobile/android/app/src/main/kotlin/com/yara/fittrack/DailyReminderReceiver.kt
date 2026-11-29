package com.yara.fittrack

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.ZonedDateTime
import org.json.JSONObject

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = preferences(context)
        if (!state.contains("account")) return
        val now = ZonedDateTime.now()
        val today = now.toLocalDate().toString()
        val alarm = intent.action == DAILY || intent.action == TEST
        if (alarm && (intent.action == TEST || now.hour >= 6) &&
            today > state.getString("lastDay", "").orEmpty()
        ) {
            val notifications = context.getSystemService(NotificationManager::class.java)
            if (notifications.areNotificationsEnabled()) {
                val bodies = JSONObject(state.getString("bodies", "{}")!!)
                val age = now.toInstant().toEpochMilli() - state.getLong("updated", 0)
                val fallback = state.getString("fallback", "").orEmpty()
                val body = if (age in 0..604800000L)
                    bodies.optString(now.dayOfWeek.value.toString(), fallback) else fallback
                val open = PendingIntent.getActivity(
                    context, ID, Intent(context, MainActivity::class.java)
                        .putExtra("workoutReminder", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val channel = "workout_reminders"
                val builder = if (Build.VERSION.SDK_INT >= 26) {
                    notifications.createNotificationChannel(
                        NotificationChannel(channel, state.getString("channel", "FITTRACK"),
                            NotificationManager.IMPORTANCE_DEFAULT)
                    )
                    Notification.Builder(context, channel)
                } else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(context)
                }
                val notification = builder
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(state.getString("title", "FITTRACK"))
                    .setContentText(body)
                    .setStyle(Notification.BigTextStyle().bigText(body))
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                if (state.edit().putString("lastDay", today).commit()) {
                    notifications.notify(ID, notification)
                }
            }
        }
        schedule(context, keepDue = !alarm && intent.action != Intent.ACTION_TIME_CHANGED &&
            intent.action != Intent.ACTION_TIMEZONE_CHANGED)
    }

    companion object {
        private const val ID = 8100
        private const val DAILY = "com.yara.fittrack.DAILY_REMINDER"
        private const val TEST = "com.yara.fittrack.TEST_REMINDER"

        private fun preferences(context: Context) =
            context.getSharedPreferences("fittrack_daily_reminder", Context.MODE_PRIVATE)

        private fun alarm(context: Context, action: String) = PendingIntent.getBroadcast(
            context, ID, Intent(context, DailyReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun keepAccount(context: Context, account: String?) {
            val state = preferences(context)
            if (account != null && state.getString("account", null) == account) return
            val lastDay = state.getString("lastDay", "")
            check(state.edit().clear().putString("lastDay", lastDay).commit())
            val manager = context.getSystemService(AlarmManager::class.java)
            manager.cancel(alarm(context, DAILY))
            manager.cancel(alarm(context, TEST))
            context.getSystemService(NotificationManager::class.java).cancel(ID)
        }

        fun update(context: Context, values: Map<*, *>) {
            val account = values["account"] as String
            keepAccount(context, account)
            check(preferences(context).edit()
                .putString("account", account)
                .putString("channel", values["channel"] as String)
                .putString("title", values["title"] as String)
                .putString("fallback", values["fallback"] as String)
                .putString("bodies", values["bodies"] as String)
                .putLong("updated", System.currentTimeMillis())
                .commit())
            schedule(context, keepDue = true)
        }

        private fun schedule(context: Context, keepDue: Boolean) {
            val state = preferences(context)
            val now = ZonedDateTime.now()
            val today = now.toLocalDate()
            val morning = today.atTime(6, 0).atZone(now.zone)
            val lastDay = state.getString("lastDay", "").orEmpty()
            val previous = Instant.ofEpochMilli(state.getLong("trigger", 0)).atZone(now.zone)
            val keepToday = keepDue && previous == morning && today.toString() > lastDay
            val date = if ((!now.isBefore(morning) && !keepToday) || today.toString() <= lastDay)
                today.plusDays(1) else today
            val trigger = date.atTime(6, 0).atZone(now.zone).toInstant().toEpochMilli()
            state.edit().putLong("trigger", trigger).apply()
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, alarm(context, DAILY))
        }

        fun accelerate(context: Context) {
            check(preferences(context).contains("account"))
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 5000, alarm(context, TEST)
            )
        }
    }
}
