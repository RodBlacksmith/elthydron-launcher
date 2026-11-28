package com.elthydron.launcher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class ClockSpot { AUTO, TOP, MIDDLE, BOTTOM }

/** Faedhros: magic, violet and gold, Drakkinborn. Varxarion: brass, circuitry, a futuristic face. */
enum class ThemeId { FAEDHROS, VARXARION }

enum class FolderId(val title: String) {
    TECHNOMANCY("Technomancy"),
    WEAVE("The Weave"),
    MULTITUDE("The Multitude"),
    POLNEN("Across Polnen"),
}

/** An Android widget in the Observatory, and how tall you want it. */
data class WatchWidget(val id: Int, val heightDp: Int)

/** A companion in the Sending Stone: one touch and their phone rings. */
data class Stone(val id: Long, val name: String, val number: String, val photo: String = "")

/** A group of companions inside the Sending Stone, e.g. the Home Party. */
data class Party(val id: Long, val name: String, val stones: List<Stone> = emptyList(), val folded: Boolean = false)

/** Which apps join a folder on their own, without you placing them. */
class FolderRule(val packages: Set<String>, val keywords: List<String>, val games: Boolean)

data class VaultState(
    val paths: List<String> = emptyList(),
    val pathsSeeded: Boolean = false,
    val added: Map<FolderId, Set<String>> = emptyMap(),
    val removed: Map<FolderId, Set<String>> = emptyMap(),
    val hearthPicture: String = "",
    val clockSpot: ClockSpot = ClockSpot.AUTO,
    val useWallpaper: Boolean = false,
    val iconPack: String = "",
    val heroName: String = "Rod",
    val theme: ThemeId = ThemeId.FAEDHROS,
    val observatory: List<WatchWidget> = emptyList(),
    /** Your own icons: app key → picture file. */
    val customIcons: Map<String, String> = emptyMap(),
    /** The Sending Stone's parties, in order. */
    val parties: List<Party> = emptyList(),
    val partiesSeeded: Boolean = false,
)

/** Your choices: Hearth paths, folder contents, Hearth picture and a few settings. */
class Vault private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    var state by mutableStateOf(load())
        private set

    private fun update(transform: (VaultState) -> VaultState) {
        state = transform(state)
        prefs.edit().putString(KEY, toJson(state).toString()).apply()
    }

    // ---- Folders -------------------------------------------------------------------

    fun folderApps(id: FolderId, apps: List<AppEntry>): List<AppEntry> {
        val rule = RULES.getValue(id)
        val add = state.added[id].orEmpty()
        val rem = state.removed[id].orEmpty()
        return apps.filter { a -> a.key !in rem && (a.key in add || matches(rule, a)) }
    }

    private fun matches(rule: FolderRule, a: AppEntry): Boolean =
        (rule.games && a.isGame) ||
            a.pkg in rule.packages ||
            rule.keywords.any { a.label.contains(it, ignoreCase = true) }

    fun addToFolder(id: FolderId, key: String) = update { s ->
        s.copy(
            added = s.added + (id to (s.added[id].orEmpty() + key)),
            removed = s.removed + (id to (s.removed[id].orEmpty() - key)),
        )
    }

    fun removeFromFolder(id: FolderId, key: String) = update { s ->
        s.copy(
            added = s.added + (id to (s.added[id].orEmpty() - key)),
            removed = s.removed + (id to (s.removed[id].orEmpty() + key)),
        )
    }

    // ---- Hearth paths --------------------------------------------------------------

    /** First run: fill the paths from the apps you had on your Nova home screen. */
    fun seedPaths(apps: List<AppEntry>) {
        if (state.pathsSeeded || apps.isEmpty()) return
        val picked = ArrayList<String>()
        for (wish in DEFAULT_PATHS) {
            val hit = apps.firstOrNull { !it.isShortcut && it.pkg == wish }
                ?: apps.firstOrNull { !it.isShortcut && it.label.equals(wish, ignoreCase = true) }
            if (hit != null && hit.key !in picked) picked += hit.key
        }
        update { it.copy(paths = picked, pathsSeeded = true) }
    }

    fun addPath(key: String) = update { s -> if (key in s.paths) s else s.copy(paths = s.paths + key) }

    fun removePath(key: String) = update { s -> s.copy(paths = s.paths - key) }

    // ---- Settings ------------------------------------------------------------------

    fun setHearthPicture(path: String) = update { it.copy(hearthPicture = path) }
    fun setClockSpot(spot: ClockSpot) = update { it.copy(clockSpot = spot) }
    fun setUseWallpaper(use: Boolean) = update { it.copy(useWallpaper = use) }
    fun setIconPack(pkg: String) = update { it.copy(iconPack = pkg) }
    fun setHeroName(name: String) = update { it.copy(heroName = name) }
    fun setTheme(theme: ThemeId) = update { it.copy(theme = theme) }

    fun setCustomIcon(key: String, path: String) = update { it.copy(customIcons = it.customIcons + (key to path)) }
    fun clearCustomIcon(key: String) = update { it.copy(customIcons = it.customIcons - key) }

    // ---- The Observatory -----------------------------------------------------------

    fun addWatch(id: Int, heightDp: Int) = update { s ->
        if (s.observatory.any { it.id == id }) s else s.copy(observatory = s.observatory + WatchWidget(id, heightDp))
    }

    fun removeWatch(id: Int) = update { s -> s.copy(observatory = s.observatory.filterNot { it.id == id }) }

    fun moveWatch(id: Int, delta: Int) = update { s ->
        val i = s.observatory.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j > s.observatory.lastIndex) {
            s
        } else {
            val list = s.observatory.toMutableList()
            val moved = list.removeAt(i)
            list.add(j, moved)
            s.copy(observatory = list)
        }
    }

    fun resizeWatch(id: Int, deltaDp: Int) = update { s ->
        s.copy(observatory = s.observatory.map {
            if (it.id == id) it.copy(heightDp = (it.heightDp + deltaDp).coerceIn(80, 720)) else it
        })
    }

    // ---- The Sending Stone ---------------------------------------------------------

    /** First run: the Home Party is there waiting, empty. */
    fun seedParties() {
        if (state.partiesSeeded) return
        update { it.copy(parties = it.parties.ifEmpty { listOf(Party(newId(), "Home Party")) }, partiesSeeded = true) }
    }

    fun addParty(name: String) = update { s -> s.copy(parties = s.parties + Party(newId(), name.trim())) }

    fun renameParty(id: Long, name: String) = updateParty(id) { it.copy(name = name.trim()) }

    fun removeParty(id: Long) = update { s -> s.copy(parties = s.parties.filterNot { it.id == id }) }

    fun toggleParty(id: Long) = updateParty(id) { it.copy(folded = !it.folded) }

    fun addStone(partyId: Long, stone: Stone) = updateParty(partyId) { it.copy(stones = it.stones + stone) }

    fun updateStone(id: Long, transform: (Stone) -> Stone) = update { s ->
        s.copy(parties = s.parties.map { party ->
            party.copy(stones = party.stones.map { if (it.id == id) transform(it) else it })
        })
    }

    fun removeStone(id: Long) = update { s ->
        s.copy(parties = s.parties.map { party -> party.copy(stones = party.stones.filterNot { it.id == id }) })
    }

    /** Moves a companion to the end of another party. */
    fun moveStone(id: Long, toParty: Long) = update { s ->
        val stone = s.parties.flatMap { it.stones }.firstOrNull { it.id == id } ?: return@update s
        s.copy(parties = s.parties.map { party ->
            val without = party.stones.filterNot { it.id == id }
            party.copy(stones = if (party.id == toParty) without + stone else without)
        })
    }

    fun findStone(id: Long): Stone? = state.parties.flatMap { it.stones }.firstOrNull { it.id == id }

    private fun updateParty(id: Long, transform: (Party) -> Party) = update { s ->
        s.copy(parties = s.parties.map { if (it.id == id) transform(it) else it })
    }

    private var lastId = 0L

    /** Ids from the clock, never the same twice even when made in the same millisecond. */
    fun newId(): Long {
        val now = System.currentTimeMillis()
        lastId = if (now > lastId) now else lastId + 1
        return lastId
    }

    // ---- Saving --------------------------------------------------------------------

    private fun load(): VaultState {
        val raw = prefs.getString(KEY, null) ?: return VaultState()
        return try {
            fromJson(JSONObject(raw))
        } catch (e: Exception) {
            VaultState()
        }
    }

    private fun toJson(s: VaultState): JSONObject {
        val o = JSONObject()
        o.put("paths", JSONArray(s.paths))
        o.put("pathsSeeded", s.pathsSeeded)
        o.put("added", mapToJson(s.added))
        o.put("removed", mapToJson(s.removed))
        o.put("hearthPicture", s.hearthPicture)
        o.put("clockSpot", s.clockSpot.name)
        o.put("useWallpaper", s.useWallpaper)
        o.put("iconPack", s.iconPack)
        o.put("heroName", s.heroName)
        o.put("theme", s.theme.name)
        val watch = JSONArray()
        for (w in s.observatory) watch.put(JSONObject().put("id", w.id).put("h", w.heightDp))
        o.put("observatory", watch)
        val icons = JSONObject()
        for ((k, v) in s.customIcons) icons.put(k, v)
        o.put("customIcons", icons)
        val parties = JSONArray()
        for (party in s.parties) {
            val stones = JSONArray()
            for (st in party.stones) {
                stones.put(JSONObject().put("id", st.id).put("name", st.name).put("number", st.number).put("photo", st.photo))
            }
            parties.put(JSONObject().put("id", party.id).put("name", party.name).put("folded", party.folded).put("stones", stones))
        }
        o.put("parties", parties)
        o.put("partiesSeeded", s.partiesSeeded)
        return o
    }

    private fun partiesFromJson(arr: JSONArray?): List<Party> {
        if (arr == null) return emptyList()
        val out = ArrayList<Party>()
        for (i in 0 until arr.length()) {
            val po = arr.optJSONObject(i) ?: continue
            val stones = ArrayList<Stone>()
            val sa = po.optJSONArray("stones")
            if (sa != null) {
                for (j in 0 until sa.length()) {
                    val so = sa.optJSONObject(j) ?: continue
                    val number = so.optString("number")
                    if (number.isBlank()) continue
                    stones += Stone(so.optLong("id"), so.optString("name"), number, so.optString("photo"))
                }
            }
            out += Party(po.optLong("id"), po.optString("name"), stones, po.optBoolean("folded", false))
        }
        return out
    }

    private fun fromJson(o: JSONObject) = VaultState(
        paths = stringList(o.optJSONArray("paths")),
        pathsSeeded = o.optBoolean("pathsSeeded", false),
        added = mapFromJson(o.optJSONObject("added")),
        removed = mapFromJson(o.optJSONObject("removed")),
        hearthPicture = o.optString("hearthPicture"),
        clockSpot = ClockSpot.values().firstOrNull { it.name == o.optString("clockSpot") } ?: ClockSpot.AUTO,
        useWallpaper = o.optBoolean("useWallpaper", false),
        iconPack = o.optString("iconPack"),
        heroName = o.optString("heroName", "Rod").ifBlank { "Rod" },
        theme = ThemeId.values().firstOrNull { it.name == o.optString("theme") } ?: ThemeId.FAEDHROS,
        observatory = watchFromJson(o.optJSONArray("observatory")),
        customIcons = iconsFromJson(o.optJSONObject("customIcons")),
        parties = partiesFromJson(o.optJSONArray("parties")),
        partiesSeeded = o.optBoolean("partiesSeeded", false),
    )

    private fun iconsFromJson(o: JSONObject?): Map<String, String> {
        if (o == null) return emptyMap()
        val out = HashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.optString(k)
        }
        return out
    }

    private fun watchFromJson(arr: JSONArray?): List<WatchWidget> {
        if (arr == null) return emptyList()
        val out = ArrayList<WatchWidget>()
        for (i in 0 until arr.length()) {
            val w = arr.optJSONObject(i) ?: continue
            out += WatchWidget(w.optInt("id", -1), w.optInt("h", 200))
        }
        return out.filter { it.id >= 0 }
    }

    private fun mapToJson(m: Map<FolderId, Set<String>>): JSONObject {
        val o = JSONObject()
        for ((k, v) in m) o.put(k.name, JSONArray(v.toList()))
        return o
    }

    private fun mapFromJson(o: JSONObject?): Map<FolderId, Set<String>> {
        if (o == null) return emptyMap()
        val out = HashMap<FolderId, Set<String>>()
        for (id in FolderId.values()) {
            val arr = o.optJSONArray(id.name) ?: continue
            out[id] = stringList(arr).toSet()
        }
        return out
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) out += arr.optString(i)
        return out
    }

    companion object {
        private const val KEY = "vault_v1"

        val RULES: Map<FolderId, FolderRule> = mapOf(
            FolderId.TECHNOMANCY to FolderRule(
                packages = setOf("com.tplink.iot", "com.tuya.smartlife"),
                keywords = listOf("tapo", "smart life", "smartlife"),
                games = false,
            ),
            FolderId.WEAVE to FolderRule(
                packages = setOf(
                    "com.anthropic.claude", "com.openai.chatgpt",
                    "com.patreon.android", "com.stephaneginier.nomad",
                ),
                keywords = listOf("claude", "chatgpt", "elthydron", "azgaar", "armoria", "nomad", "patreon", "mighty dice"),
                games = false,
            ),
            FolderId.MULTITUDE to FolderRule(emptySet(), emptyList(), games = true),
            FolderId.POLNEN to FolderRule(
                packages = setOf(
                    "com.facebook.katana", "com.facebook.lite", "com.instagram.android",
                    "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
                    "com.facebook.orca", "com.facebook.mlite", "com.whatsapp", "com.whatsapp.w4b",
                ),
                keywords = listOf("facebook", "instagram", "tiktok", "messenger", "whatsapp"),
                games = false,
            ),
        )

        /** The apps from your old home screen, by package or by name. */
        private val DEFAULT_PATHS = listOf(
            "com.whatsapp", "com.discord", "com.spotify.music", "Camera", "com.google.android.apps.maps",
        )

        @Volatile
        private var instance: Vault? = null

        fun get(context: Context): Vault =
            instance ?: synchronized(this) {
                instance ?: Vault(context.applicationContext).also { instance = it }
            }
    }
}
