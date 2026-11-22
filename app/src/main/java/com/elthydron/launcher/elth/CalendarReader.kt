package com.elthydron.launcher.elth

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

data class DayEvent(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val day: LocalDate,
)

/** Reads the calendars already synced to the phone (Google Calendar and the rest). */
object CalendarReader {

    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Today's and tomorrow's events that haven't finished yet. */
    fun upcoming(ctx: Context, days: Long = 2): List<DayEvent> {
        if (!hasPermission(ctx)) return emptyList()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val out = ArrayList<DayEvent>()
        try {
            // All-day events are stored in UTC, so widen the window by a day on each side.
            val cursor = CalendarContract.Instances.query(
                ctx.contentResolver, projection, start - 86_400_000L, end + 86_400_000L,
            ) ?: return emptyList()
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(no title)"
                    val begin = c.getLong(2)
                    val finish = c.getLong(3)
                    val allDay = c.getInt(4) == 1
                    if (allDay) {
                        val first = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val last = Instant.ofEpochMilli(finish - 1).atZone(ZoneOffset.UTC).toLocalDate()
                        var d: LocalDate = if (first.isBefore(today)) today else first
                        while (!d.isAfter(last) && d.isBefore(today.plusDays(days))) {
                            out += DayEvent(id, title, begin, finish, true, d)
                            d = d.plusDays(1)
                        }
                    } else {
                        if (finish < now || begin >= end) continue
                        val d = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
                        out += DayEvent(id, title, begin, finish, false, if (d.isBefore(today)) today else d)
                    }
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return out
            .distinctBy { Triple(it.id, it.day, it.begin) }
            .sortedWith(compareBy<DayEvent>({ it.day }, { !it.allDay }, { it.begin }))
    }

    fun open(ctx: Context, e: DayEvent) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (ex: Exception) {
        }
    }
}
