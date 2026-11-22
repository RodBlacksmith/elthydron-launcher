package com.elthydron.launcher.elth

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.R
import com.elthydron.launcher.data.Reminder
import com.elthydron.launcher.data.VyrStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Vyr's reminders: set with an alarm, delivered as an ordinary notification. */
object Reminders {
    private const val CHANNEL = "vyr_reminders"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Vyr's reminders", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Reminders you gave Vyr"
            nm.createNotificationChannel(ch)
        }
    }

    private fun pendingFor(ctx: Context, id: Long): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra("id", id)
        return PendingIntent.getBroadcast(
            ctx, (id % Int.MAX_VALUE).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(ctx: Context, r: Reminder) {
        if (r.fired) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingFor(ctx, r.id)
        val at = maxOf(r.at, System.currentTimeMillis() + 2_000L)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingFor(ctx, id))
    }

    fun rescheduleAll(ctx: Context) {
        VyrStore.get(ctx).reminders.filter { !it.fired }.forEach { schedule(ctx, it) }
    }

    fun show(ctx: Context, r: Reminder) {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_vyr)
            .setContentTitle("Vyr reminds you")
            .setContentText(r.text)
            .setStyle(Notification.BigTextStyle().bigText(r.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            nm.notify((r.id % Int.MAX_VALUE).toInt(), n)
        } catch (e: SecurityException) {
            // Notifications switched off for the launcher.
        }
    }

    /**
     * Pulls a time out of what you typed. Understands "at 18:30", "18h", "at 6pm", "in 20 min",
     * "in 2 hours", "tomorrow", and the Portuguese "às 18:30", "daqui a 2 horas", "amanhã".
     * Returns the text without the time words, and the time (or null if none was found).
     */
    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Pair<String, Long?> {
        var text = " $input "
        var day: LocalDate = now.toLocalDate()
        var dayGiven = false
        var time: LocalTime? = null
        var at: LocalDateTime? = null

        val tomorrow = Regex("(?i)\\s(tomorrow|amanhã|amanha)\\s")
        if (tomorrow.containsMatchIn(text)) {
            day = day.plusDays(1)
            dayGiven = true
            text = text.replace(tomorrow, " ")
        }

        val relative = Regex("(?i)\\s(in|daqui a|dentro de)\\s+(\\d{1,3})\\s*(m|min|mins|minutes|minutos|h|hr|hrs|hour|hours|hora|horas)\\b")
        relative.find(text)?.let { m ->
            val n = m.groupValues[2].toLong()
            val unit = m.groupValues[3].lowercase()
            at = if (unit.startsWith("h")) now.plusHours(n) else now.plusMinutes(n)
            text = text.replace(m.value, " ")
        }

        if (at == null) {
            val clock = Regex("(?i)\\s(?:at\\s+|às\\s+|as\\s+)?(\\d{1,2})[:h.](\\d{2})\\b")
            val hourOnly = Regex("(?i)\\s(?:at\\s+|às\\s+)?(\\d{1,2})\\s*(am|pm|h)\\b")
            val c = clock.find(text)
            if (c != null) {
                val h = c.groupValues[1].toInt()
                val min = c.groupValues[2].toInt()
                if (h in 0..23 && min in 0..59) {
                    time = LocalTime.of(h, min)
                    text = text.replace(c.value, " ")
                }
            } else {
                val o = hourOnly.find(text)
                if (o != null) {
                    var h = o.groupValues[1].toInt()
                    when (o.groupValues[2].lowercase()) {
                        "pm" -> {
                            if (h < 12) h += 12
                        }
                        "am" -> {
                            if (h == 12) h = 0
                        }
                    }
                    if (h in 0..23) {
                        time = LocalTime.of(h, 0)
                        text = text.replace(o.value, " ")
                    }
                }
            }
            val t = time
            if (t != null) {
                var candidate = LocalDateTime.of(day, t)
                if (!dayGiven && candidate.isBefore(now)) candidate = candidate.plusDays(1)
                at = candidate
            } else if (dayGiven) {
                at = LocalDateTime.of(day, LocalTime.of(9, 0))
            }
        }

        val cleaned = text.replace(Regex("\\s+"), " ").trim().trimEnd(',', '.', '-')
        val millis = at?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        return cleaned.ifEmpty { input.trim() } to millis
    }

    const val ACTION_FIRE = "com.elthydron.launcher.REMINDER"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders.rescheduleAll(context)
            Reminders.ACTION_FIRE -> {
                val id = intent.getLongExtra("id", -1L)
                val store = VyrStore.get(context)
                val r = store.reminders.firstOrNull { it.id == id } ?: return
                Reminders.show(context, r)
                store.markFired(id)
            }
        }
    }
}
