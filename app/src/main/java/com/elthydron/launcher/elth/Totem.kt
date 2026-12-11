package com.elthydron.launcher.elth

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * The totem is the phone. With Usage access, Android tells us when its screen was in use, even
 * hours later, so a rest can be found after the fact: the long stretch nobody touched it.
 * Only when the screen was on is read, never what was done with it.
 */
object Totem {

    /** An untouched stretch: from the last touch before it to the first touch after it. */
    data class Stretch(val from: Long, val to: Long, val wakes: List<Long> = emptyList()) {
        val minutes: Int get() = ((to - from) / 60_000L).toInt()
    }

    private const val MINUTE = 60_000L

    /** Screen time shorter than this is a glance (checking the time, a notification): not a touch. */
    private const val GLANCE = 2 * MINUTE

    /** Up to this much use between two long stretches is a wake in the night, not the end of the rest. */
    private const val NIGHT_WAKE = 15 * MINUTE

    /** Anything shorter isn't a rest. */
    private const val SHORTEST_REST = 30 * MINUTE

    fun hasAccess(ctx: Context): Boolean = try {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }

    fun openAccessSettings(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /**
     * The untouched stretches of 30 minutes or more that ended in the last 20 hours, longest first.
     * Short wakes in the night (up to 15 minutes of use between two long stretches) are folded in,
     * so a trip to the bathroom doesn't split a night in two.
     */
    fun untouched(ctx: Context, now: Long = System.currentTimeMillis()): List<Stretch> {
        val from = now - 28 * 60 * MINUTE
        val touches = touches(ctx, from, now)
        if (touches.size < 2) return emptyList()

        // The gaps between touches.
        val gaps = ArrayList<Stretch>()
        for (i in 1 until touches.size) {
            val gapFrom = touches[i - 1].second
            val gapTo = touches[i].first
            if (gapTo - gapFrom >= SHORTEST_REST) gaps += Stretch(gapFrom, gapTo)
        }

        // Fold short wakes into the night around them.
        val merged = ArrayList<Stretch>()
        for (g in gaps) {
            val last = merged.lastOrNull()
            if (last != null && g.from - last.to <= NIGHT_WAKE) {
                merged[merged.size - 1] = Stretch(last.from, g.to, last.wakes + last.to)
            } else {
                merged += g
            }
        }

        return merged
            .filter { now - it.to <= 20 * 60 * MINUTE }
            .sortedByDescending { it.to - it.from }
    }

    /** When the phone was really in use: screen-on spells longer than a glance, plus the one going on now. */
    private fun touches(ctx: Context, from: Long, now: Long): List<Pair<Long, Long>> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(from, now)
        val e = UsageEvents.Event()
        val screen = ArrayList<Pair<Long, Long>>()
        val apps = ArrayList<Long>()
        var onAt: Long? = null
        var sawScreen = false
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    sawScreen = true
                    if (onAt == null) onAt = e.timeStamp
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    sawScreen = true
                    screen += Pair(onAt ?: from, e.timeStamp)
                    onAt = null
                }
                UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED -> apps += e.timeStamp
            }
        }
        onAt?.let { screen += Pair(it, now) }

        val spells: List<Pair<Long, Long>> = if (sawScreen) {
            screen
        } else {
            // No screen events on this phone: fall back to apps opening and closing.
            val out = ArrayList<Pair<Long, Long>>()
            var start = -1L
            var end = -1L
            for (t in apps.sorted()) {
                if (start < 0L) {
                    start = t
                    end = t
                } else if (t - end <= GLANCE) {
                    end = t
                } else {
                    out += Pair(start, end + MINUTE)
                    start = t
                    end = t
                }
            }
            if (start >= 0L) out += Pair(start, maxOf(end + MINUTE, if (now - end <= GLANCE) now else end + MINUTE))
            out
        }

        // Glances don't count, but the spell going on right now always does (that's you, awake).
        return spells
            .filter { (a, b) -> b - a >= GLANCE || now - b <= GLANCE }
            .sortedBy { it.first }
    }
}
