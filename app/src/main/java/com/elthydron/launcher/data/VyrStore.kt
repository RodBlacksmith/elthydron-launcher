package com.elthydron.launcher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class Quest(val id: Long, val title: String, val xp: Int, val done: Boolean, val created: Long, val doneAt: Long = 0L)

data class Reminder(val id: Long, val text: String, val at: Long, val fired: Boolean = false)

enum class RavenTier { TOP, NORMAL, ASIDE }

/** An email worth (or not worth) your time, read from a Gmail or Proton notification. */
data class Raven(
    val key: String,
    val pkg: String,
    val sender: String,
    val subject: String,
    val preview: String,
    val posted: Long,
    val tier: RavenTier,
)

enum class RuleAction { TOP, ASIDE }

data class RavenRule(
    val id: Long,
    val from: String,
    val subject: String,
    val repliesOnly: Boolean,
    val action: RuleAction,
)

/**
 * One rest in the Moonwake Logs. [start] and [end] are 0 for rests recorded before they were kept.
 * [source]: "camp" (made and broken by hand), "dreamvow" (worked out from when the phone was last used),
 * "saa" (Sleep as Android).
 */
data class Rest(
    val day: String,
    val minutes: Int,
    val start: Long = 0L,
    val end: Long = 0L,
    val source: String = "",
    /** How many naps topped this rest up (rests begun within 2 hours of waking from it). */
    val topUps: Int = 0,
)

data class HeroStats(
    val xp: Int = 0,
    val stepsByDay: Map<String, Int> = emptyMap(),
    val lastCounter: Float = -1f,
    /** How many times the phone had been switched on when [lastCounter] was read. */
    val lastBoot: Int = -1,
    val journeySteps: Long = 0L,
    val stepXpByDay: Map<String, Int> = emptyMap(),
    val rests: List<Rest> = emptyList(),
    val sleepStart: Long = 0L,
    /** Who made the camp that's running: "camp" or "saa". */
    val sleepSource: String = "camp",
    /** When the current adventuring day began: waking from the last rest. 0 = by the calendar until the first one. */
    val dayStart: Long = 0L,
    /** The day blessed by a full 8-hour rest, or "" when none is. */
    val blessedDay: String = "",
)

/** Levels: 100 XP to reach level 2, 200 more for level 3, 300 more for level 4… */
object Levels {
    data class Progress(val level: Int, val into: Int, val needed: Int)

    fun of(xp: Int): Progress {
        var level = 1
        var floor = 0
        var need = 100
        while (xp >= floor + need) {
            floor += need
            level++
            need = 100 * level
        }
        return Progress(level, xp - floor, need)
    }
}

/** Everything Vyr keeps: quests, reminders, ravens and their rules, and the hero's progress. */
class VyrStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("vyr", Context.MODE_PRIVATE)

    var quests by mutableStateOf(loadList(K_QUESTS) { questFrom(it) })
        private set
    var reminders by mutableStateOf(loadList(K_REMINDERS) { reminderFrom(it) })
        private set
    var ravens by mutableStateOf(loadList(K_RAVENS) { ravenFrom(it) })
        private set
    var rules by mutableStateOf(loadRules())
        private set
    var hero by mutableStateOf(loadHero())
        private set

    init {
        repairSteps()
    }

    private fun nextId(): Long {
        val id = prefs.getLong("next_id", 1000L)
        prefs.edit().putLong("next_id", id + 1).apply()
        return id
    }

    // ---- Quests --------------------------------------------------------------------

    fun addQuest(title: String, xp: Int = 10) {
        quests = quests + Quest(nextId(), title, xp, false, System.currentTimeMillis())
        saveQuests()
    }

    fun completeQuest(id: Long) {
        val q = quests.firstOrNull { it.id == id } ?: return
        if (q.done) return
        quests = quests.map { if (it.id == id) it.copy(done = true, doneAt = System.currentTimeMillis()) else it }
        saveQuests()
        gainXp(q.xp)
    }

    fun deleteQuest(id: Long) {
        quests = quests.filterNot { it.id == id }
        saveQuests()
    }

    private fun saveQuests() {
        // Finished quests are kept for a week, for the hero's weekly tally.
        val weekAgo = System.currentTimeMillis() - 7L * DAY
        quests = quests.filter { !it.done || it.doneAt > weekAgo }
        saveList(K_QUESTS, quests) { questTo(it) }
    }

    // ---- Reminders -----------------------------------------------------------------

    fun addReminder(text: String, at: Long): Reminder {
        val r = Reminder(nextId(), text, at)
        reminders = reminders + r
        saveReminders()
        return r
    }

    fun markFired(id: Long) {
        reminders = reminders.map { if (it.id == id) it.copy(fired = true) else it }
        saveReminders()
    }

    fun deleteReminder(id: Long) {
        reminders = reminders.filterNot { it.id == id }
        saveReminders()
    }

    private fun saveReminders() {
        val dayAgo = System.currentTimeMillis() - DAY
        reminders = reminders.filter { !it.fired || it.at > dayAgo }.sortedBy { it.at }
        saveList(K_REMINDERS, reminders) { reminderTo(it) }
    }

    // ---- Ravens --------------------------------------------------------------------

    fun upsertRaven(key: String, pkg: String, sender: String, subject: String, preview: String, posted: Long) {
        val raven = Raven(key, pkg, sender, subject, preview, posted, classify(sender, subject))
        val others = ravens.filterNot { it.key == key || (it.sender == sender && it.subject == subject) }
        ravens = (listOf(raven) + others).sortedByDescending { it.posted }
        saveRavens()
    }

    fun dismissRaven(key: String) {
        ravens = ravens.filterNot { it.key == key }
        saveRavens()
    }

    private fun saveRavens() {
        val cutoff = System.currentTimeMillis() - 3L * DAY
        ravens = ravens.filter { it.posted > cutoff }.take(60)
        saveList(K_RAVENS, ravens) { ravenTo(it) }
    }

    fun classify(sender: String, subject: String): RavenTier {
        val isReply = REPLY.containsMatchIn(subject)
        for (r in rules) {
            if (r.from.isBlank() && r.subject.isBlank()) continue
            if (r.from.isNotBlank() && !sender.contains(r.from.trim(), ignoreCase = true)) continue
            if (r.subject.isNotBlank() && !subject.contains(r.subject.trim(), ignoreCase = true)) continue
            if (r.repliesOnly && !isReply) continue
            return if (r.action == RuleAction.TOP) RavenTier.TOP else RavenTier.ASIDE
        }
        return RavenTier.NORMAL
    }

    fun addRule(from: String, subject: String, repliesOnly: Boolean, action: RuleAction) {
        rules = rules + RavenRule(nextId(), from.trim(), subject.trim(), repliesOnly, action)
        saveRules()
    }

    fun deleteRule(id: Long) {
        rules = rules.filterNot { it.id == id }
        saveRules()
    }

    private fun saveRules() {
        saveList(K_RULES, rules) { ruleTo(it) }
        // Re-sort the ravens already in, under the new rules.
        ravens = ravens.map { it.copy(tier = classify(it.sender, it.subject)) }
        saveRavens()
    }

    // ---- The hero ------------------------------------------------------------------

    private fun gainXp(amount: Int) {
        hero = hero.copy(xp = hero.xp + amount)
        saveHero()
    }

    /**
     * Feeds the phone's step counter (steps since the phone was switched on).
     * Only a real restart starts the count again. A counter that slips backwards, or leaps
     * by more than anyone could walk, is a hiccup in the sensor: no steps are added for it.
     */
    fun addStepCounter(counter: Float, boot: Int) {
        val now = System.currentTimeMillis()
        // No rest for 30 hours (or Sleep as Android was forgotten): the day ends anyway.
        val h = if (hero.dayStart > 0L && now - hero.dayStart > 30 * HOUR) beginDay(hero, now) else hero
        val today = dayKey(h)
        val restarted = boot >= 0 && h.lastBoot >= 0 && boot != h.lastBoot
        val raw = when {
            h.lastCounter < 0f -> 0
            restarted -> counter.toInt()
            counter >= h.lastCounter -> (counter - h.lastCounter).toInt()
            // Older data without the restart count: only a small counter can be a fresh start.
            h.lastBoot < 0 && counter <= MAX_STEP_JUMP -> counter.toInt()
            else -> 0
        }
        val delta = if (raw in 1..MAX_STEP_JUMP) raw else 0
        if (delta == 0) {
            if (counter != h.lastCounter || boot != h.lastBoot) {
                hero = h.copy(lastCounter = counter, lastBoot = boot)
                saveHero()
            }
            return
        }
        val stepsToday = (h.stepsByDay[today] ?: 0) + delta
        // 5 XP per mile walked (2,000 steps), up to 25 XP a day.
        val earnedToday = h.stepXpByDay[today] ?: 0
        val shouldHave = ((stepsToday / STEPS_PER_MILE) * 5).coerceAtMost(25)
        val bonus = (shouldHave - earnedToday).coerceAtLeast(0)
        val recentDays = (h.stepsByDay + (today to stepsToday)).entries
            .sortedByDescending { it.key }.take(14).associate { it.key to it.value }
        hero = h.copy(
            xp = h.xp + bonus,
            lastCounter = counter,
            lastBoot = boot,
            stepsByDay = recentDays,
            journeySteps = h.journeySteps + delta,
            stepXpByDay = mapOf(today to earnedToday + bonus),
        )
        saveHero()
    }

    /**
     * The adventuring day: it begins when you wake from a rest of 30 minutes or more, not at midnight,
     * so it follows your shifts. Named by the minute it began, e.g. "2026-12-02T04:30".
     */
    fun dayKey(h: HeroStats = hero): String {
        if (h.dayStart <= 0L) return LocalDate.now().toString()
        return java.time.Instant.ofEpochMilli(h.dayStart).atZone(java.time.ZoneId.systemDefault())
            .toLocalDateTime().withSecond(0).withNano(0).toString()
    }

    /** True while the day that began with a full 8-hour rest lasts. */
    fun isBlessed(h: HeroStats = hero): Boolean = h.blessedDay.isNotEmpty() && h.blessedDay == dayKey(h)

    /** A new day: its steps start from zero, and so does the day's step XP. */
    private fun beginDay(h: HeroStats, at: Long): HeroStats {
        val fresh = h.copy(dayStart = at)
        val key = dayKey(fresh)
        return fresh.copy(stepsByDay = h.stepsByDay + (key to 0), stepXpByDay = mapOf(key to 0))
    }

    /**
     * Undoes the sensor hiccups counted before this was fixed: any day above [MAX_DAY_STEPS]
     * can't be real, so it goes back to zero and the journey is rebuilt from the real days.
     */
    private fun repairSteps() {
        val h = hero
        if (h.stepsByDay.values.none { it > MAX_DAY_STEPS }) return
        val days = h.stepsByDay.mapValues { (_, v) -> if (v > MAX_DAY_STEPS) 0 else v }
        hero = h.copy(stepsByDay = days, journeySteps = days.values.sum().toLong())
        saveHero()
    }

    /** Camp is made. Nothing changes until you wake: only then is it known how long you rested. */
    fun startSleep(at: Long, source: String = "camp") {
        if (hero.sleepStart > 0L) return
        hero = hero.copy(sleepStart = at, sleepSource = source)
        saveHero()
    }

    /** Camp is broken (by hand, or by Sleep as Android stopping). */
    fun endSleep(at: Long) {
        val h = hero
        val start = h.sleepStart
        if (start <= 0L) return
        hero = h.copy(sleepStart = 0L)
        recordRest(start, at, h.sleepSource)
    }

    /**
     * Writes a rest into the Moonwake Logs. Under 30 minutes it never happened. From 30 minutes on,
     * waking begins a new day and the day's steps start again; 5 hours earns 10 XP, and the full
     * 8 hours earns 15 XP and the Blessing. A short rest costs nothing: no punishment.
     * Returns false when it wasn't recorded (too short, or it overlaps a rest already logged).
     */
    fun recordRest(start: Long, end: Long, source: String): Boolean {
        val h = hero
        val minutes = ((end - start) / 60_000L).toInt()
        if (minutes < 30 || overlapsLogged(start, end)) {
            saveHero()
            return false
        }
        // A rest begun within 2 hours of waking tops up that rest instead of starting a new day.
        val previous = topUpTarget(start)
        if (previous != null) {
            topUp(previous, end, minutes)
            return true
        }
        // Over 16 hours, tracking was most likely left running: logged, but no reward.
        val counted = minutes <= 16 * 60
        val bonus = if (counted) restXp(minutes) else 0
        // Only a rest that ends after today began starts a new day.
        val newDay = end > h.dayStart
        val base = if (newDay) beginDay(h, end) else h
        val endDate = java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val rest = Rest(endDate.toString(), minutes, start, end, source)
        hero = base.copy(
            xp = h.xp + bonus,
            rests = keepQuarter(listOf(rest) + h.rests),
            blessedDay = if (newDay && counted && minutes >= 8 * 60) dayKey(base) else h.blessedDay,
        )
        saveHero()
        return true
    }

    /**
     * Back to sleep soon after waking: the nap joins the rest before it. The time slept adds up
     * (the time awake between doesn't), the XP is brought up to what the total is worth, the
     * Blessing comes if the total reaches 8 hours, and the day and its steps carry on.
     */
    private fun topUp(previous: Rest, end: Long, minutes: Int) {
        val h = hero
        val total = previous.minutes + minutes
        val before = if (previous.minutes <= 16 * 60) restXp(previous.minutes) else 0
        val after = if (total <= 16 * 60) restXp(total) else 0
        val endDate = java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val merged = previous.copy(
            day = endDate.toString(),
            minutes = total,
            end = end,
            topUps = previous.topUps + 1,
        )
        hero = h.copy(
            xp = h.xp + (after - before).coerceAtLeast(0),
            rests = keepQuarter(h.rests.map { if (it == previous) merged else it }),
            blessedDay = if (total in (8 * 60)..(16 * 60)) dayKey(h) else h.blessedDay,
        )
        saveHero()
    }

    /** The rest a rest beginning at [start] would top up, if it begins within 2 hours of waking from it. */
    fun topUpTarget(start: Long): Rest? {
        val previous = hero.rests.firstOrNull { it.end > 0L } ?: return null
        return if (start >= previous.end && start - previous.end <= TOP_UP_WINDOW) previous else null
    }

    /** Strikes a rest from the logs, and takes back the XP it gave. */
    fun strikeRest(rest: Rest) {
        val h = hero
        val counted = rest.minutes <= 16 * 60
        val give = if (counted) restXp(rest.minutes) else 0
        hero = h.copy(
            xp = (h.xp - give).coerceAtLeast(0),
            rests = h.rests.filterNot { it == rest },
        )
        saveHero()
    }

    /** True when [start]..[end] overlaps a rest already in the logs. */
    fun overlapsLogged(start: Long, end: Long): Boolean =
        hero.rests.any { it.end > 0L && start < it.end && end > it.start }

    /** The Moonwake Logs keep three months, newest first. */
    private fun keepQuarter(rests: List<Rest>): List<Rest> {
        val cutoff = System.currentTimeMillis() - 92 * DAY
        return rests
            .sortedByDescending { if (it.end > 0L) it.end else 0L }
            .filter { it.end == 0L || it.end >= cutoff }
            .take(200)
    }

    // ---- Saving --------------------------------------------------------------------

    private fun <T> loadList(key: String, read: (JSONObject) -> T): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<T>()
            for (i in 0 until arr.length()) out += read(arr.getJSONObject(i))
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun <T> saveList(key: String, list: List<T>, write: (T) -> JSONObject) {
        val arr = JSONArray()
        for (item in list) arr.put(write(item))
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun loadRules(): List<RavenRule> {
        if (!prefs.contains(K_RULES)) {
            // Your first two rules, from our chat.
            return listOf(
                RavenRule(1L, "Catarina", "", true, RuleAction.TOP),
                RavenRule(2L, "TP4U", "", false, RuleAction.ASIDE),
            )
        }
        return loadList(K_RULES) { ruleFrom(it) }
    }

    private fun loadHero(): HeroStats {
        val raw = prefs.getString(K_HERO, null) ?: return HeroStats()
        return try {
            val o = JSONObject(raw)
            HeroStats(
                xp = o.optInt("xp"),
                stepsByDay = intMap(o.optJSONObject("steps")),
                lastCounter = o.optDouble("lastCounter", -1.0).toFloat(),
                lastBoot = o.optInt("lastBoot", -1),
                journeySteps = o.optLong("journey"),
                stepXpByDay = intMap(o.optJSONObject("stepXp")),
                rests = restsFrom(o.optJSONArray("rests")),
                sleepStart = o.optLong("sleepStart"),
                sleepSource = o.optString("sleepSource", "camp"),
                dayStart = o.optLong("dayStart"),
                blessedDay = o.optString("blessedDay"),
            )
        } catch (e: Exception) {
            HeroStats()
        }
    }

    private fun saveHero() {
        val h = hero
        val o = JSONObject()
        o.put("xp", h.xp)
        o.put("steps", JSONObject(h.stepsByDay))
        o.put("lastCounter", h.lastCounter.toDouble())
        o.put("lastBoot", h.lastBoot)
        o.put("journey", h.journeySteps)
        o.put("stepXp", JSONObject(h.stepXpByDay))
        val rests = JSONArray()
        for (r in h.rests) {
            rests.put(
                JSONObject().put("day", r.day).put("minutes", r.minutes)
                    .put("start", r.start).put("end", r.end).put("source", r.source).put("topUps", r.topUps)
            )
        }
        o.put("rests", rests)
        o.put("sleepStart", h.sleepStart)
        o.put("sleepSource", h.sleepSource)
        o.put("dayStart", h.dayStart)
        o.put("blessedDay", h.blessedDay)
        prefs.edit().putString(K_HERO, o.toString()).apply()
    }

    private fun intMap(o: JSONObject?): Map<String, Int> {
        if (o == null) return emptyMap()
        val out = HashMap<String, Int>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.optInt(k)
        }
        return out
    }

    private fun restsFrom(arr: JSONArray?): List<Rest> {
        if (arr == null) return emptyList()
        val out = ArrayList<Rest>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += Rest(
                o.optString("day"), o.optInt("minutes"), o.optLong("start"), o.optLong("end"),
                o.optString("source"), o.optInt("topUps"),
            )
        }
        return out
    }

    private fun questTo(q: Quest) = JSONObject()
        .put("id", q.id).put("title", q.title).put("xp", q.xp)
        .put("done", q.done).put("created", q.created).put("doneAt", q.doneAt)

    private fun questFrom(o: JSONObject) = Quest(
        o.optLong("id"), o.optString("title"), o.optInt("xp", 10),
        o.optBoolean("done"), o.optLong("created"), o.optLong("doneAt"),
    )

    private fun reminderTo(r: Reminder) = JSONObject()
        .put("id", r.id).put("text", r.text).put("at", r.at).put("fired", r.fired)

    private fun reminderFrom(o: JSONObject) =
        Reminder(o.optLong("id"), o.optString("text"), o.optLong("at"), o.optBoolean("fired"))

    private fun ravenTo(r: Raven) = JSONObject()
        .put("key", r.key).put("pkg", r.pkg).put("sender", r.sender).put("subject", r.subject)
        .put("preview", r.preview).put("posted", r.posted).put("tier", r.tier.name)

    private fun ravenFrom(o: JSONObject) = Raven(
        o.optString("key"), o.optString("pkg"), o.optString("sender"), o.optString("subject"),
        o.optString("preview"), o.optLong("posted"),
        RavenTier.values().firstOrNull { it.name == o.optString("tier") } ?: RavenTier.NORMAL,
    )

    private fun ruleTo(r: RavenRule) = JSONObject()
        .put("id", r.id).put("from", r.from).put("subject", r.subject)
        .put("repliesOnly", r.repliesOnly).put("action", r.action.name)

    private fun ruleFrom(o: JSONObject) = RavenRule(
        o.optLong("id"), o.optString("from"), o.optString("subject"), o.optBoolean("repliesOnly"),
        RuleAction.values().firstOrNull { it.name == o.optString("action") } ?: RuleAction.TOP,
    )

    companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val HOUR = 60L * 60 * 1000

        /** A rest begun this soon after waking joins the one before it. */
        const val TOP_UP_WINDOW = 2 * HOUR
        const val STEPS_PER_MILE = 2000

        /** More than this between two readings of the counter is a sensor hiccup (25 miles). */
        const val MAX_STEP_JUMP = 50_000

        /** No real day has more steps than this (50 miles). */
        const val MAX_DAY_STEPS = 100_000

        /** A full 8-hour rest is worth 15 XP; 5 hours or more, 10; less, nothing. */
        fun restXp(minutes: Int): Int = when {
            minutes >= 8 * 60 -> 15
            minutes >= 5 * 60 -> 10
            else -> 0
        }

        /** "Re:", "RE:", "Res:", "Resp:", "Fwd: Re:"… */
        private val REPLY = Regex("^\\s*(fwd?:\\s*)?(re|res|resp|aw|sv)\\s*:", RegexOption.IGNORE_CASE)

        private const val K_QUESTS = "quests"
        private const val K_REMINDERS = "reminders"
        private const val K_RAVENS = "ravens"
        private const val K_RULES = "rules"
        private const val K_HERO = "hero"

        @Volatile
        private var instance: VyrStore? = null

        fun get(context: Context): VyrStore =
            instance ?: synchronized(this) {
                instance ?: VyrStore(context.applicationContext).also { instance = it }
            }
    }
}
