package com.elthydron.launcher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Holds the home screen layout and saves it to the phone after every change. */
class LauncherStore(context: Context) {

    private val prefs = context.getSharedPreferences("elthydron_launcher", Context.MODE_PRIVATE)

    var state by mutableStateOf(load())
        private set

    fun update(transform: (LauncherState) -> LauncherState) {
        state = transform(state)
        prefs.edit().putString(KEY_STATE, toJson(state).toString()).apply()
    }

    fun newId(): Long {
        val id = prefs.getLong(KEY_NEXT_ID, 1000L)
        prefs.edit().putLong(KEY_NEXT_ID, id + 1).apply()
        return id
    }

    // ---- Items -------------------------------------------------------------------------

    fun addItem(pageId: Long, w: Int, h: Int, build: (id: Long, col: Int, row: Int) -> GridItem): Boolean {
        val s = state
        val page = s.pages.firstOrNull { it.id == pageId } ?: return false
        val spot = GridMath.findFreeSpot(page.items, s.columns, s.rows, w, h) ?: return false
        val item = build(newId(), spot.first, spot.second)
        update { st ->
            st.copy(pages = st.pages.map { if (it.id == pageId) it.copy(items = it.items + item) else it })
        }
        return true
    }

    fun moveResize(pageId: Long, itemId: Long, col: Int, row: Int, w: Int, h: Int): Boolean {
        val s = state
        val page = s.pages.firstOrNull { it.id == pageId } ?: return false
        if (!GridMath.canPlace(page.items, s.columns, s.rows, itemId, col, row, w, h)) return false
        update { st ->
            st.copy(pages = st.pages.map { p ->
                if (p.id != pageId) p
                else p.copy(items = p.items.map { if (it.id == itemId) it.copy(col = col, row = row, w = w, h = h) else it })
            })
        }
        return true
    }

    fun removeItem(pageId: Long, itemId: Long): GridItem? {
        val item = state.pages.firstOrNull { it.id == pageId }?.items?.firstOrNull { it.id == itemId } ?: return null
        update { st ->
            st.copy(pages = st.pages.map { p ->
                if (p.id == pageId) p.copy(items = p.items.filterNot { it.id == itemId }) else p
            })
        }
        return item
    }

    // ---- Pages -------------------------------------------------------------------------

    fun addPage(style: PageStyle) {
        val id = newId()
        update { st ->
            st.copy(pages = st.pages + HomePage(id, "Page ${st.pages.size + 1}", style, emptyList()))
        }
    }

    /** Returns the removed page (so its widgets can be released), or null. */
    fun removePage(pageId: Long): HomePage? {
        val s = state
        if (s.pages.size <= 1) return null
        val idx = s.pages.indexOfFirst { it.id == pageId }
        if (idx < 0) return null
        val removed = s.pages[idx]
        update { st ->
            val pages = st.pages.filterNot { it.id == pageId }
            val home = when {
                st.homeIndex == idx -> 0
                st.homeIndex > idx -> st.homeIndex - 1
                else -> st.homeIndex
            }
            st.copy(pages = pages, homeIndex = home.coerceIn(0, pages.lastIndex))
        }
        return removed
    }

    fun movePage(pageId: Long, delta: Int) {
        update { st ->
            val i = st.pages.indexOfFirst { it.id == pageId }
            val j = i + delta
            if (i < 0 || j < 0 || j > st.pages.lastIndex) return@update st
            val homeId = st.pages[st.homeIndex.coerceIn(0, st.pages.lastIndex)].id
            val list = st.pages.toMutableList()
            val moved = list.removeAt(i)
            list.add(j, moved)
            st.copy(pages = list, homeIndex = list.indexOfFirst { it.id == homeId }.coerceAtLeast(0))
        }
    }

    fun renamePage(pageId: Long, title: String) = update { st ->
        st.copy(pages = st.pages.map { if (it.id == pageId) it.copy(title = title) else it })
    }

    fun setPageStyle(pageId: Long, style: PageStyle) = update { st ->
        st.copy(pages = st.pages.map { if (it.id == pageId) it.copy(style = style) else it })
    }

    fun setHome(pageId: Long) = update { st ->
        val idx = st.pages.indexOfFirst { it.id == pageId }
        if (idx < 0) st else st.copy(homeIndex = idx)
    }

    // ---- Look & grid -------------------------------------------------------------------

    fun setTheme(theme: ThemeId) = update { it.copy(theme = theme) }

    fun setUseWallpaper(use: Boolean) = update { it.copy(useWallpaper = use) }

    fun setIconPack(pkg: String) = update { it.copy(iconPack = pkg) }

    /** Only changes the grid if everything already placed still fits. */
    fun setGrid(columns: Int, rows: Int): Boolean {
        val fits = state.pages.all { p -> p.items.all { it.col + it.w <= columns && it.row + it.h <= rows } }
        if (!fits) return false
        update { it.copy(columns = columns, rows = rows) }
        return true
    }

    // ---- Saving ------------------------------------------------------------------------

    private fun load(): LauncherState {
        val raw = prefs.getString(KEY_STATE, null) ?: return defaultState()
        return try {
            fromJson(JSONObject(raw))
        } catch (e: Exception) {
            defaultState()
        }
    }

    private fun defaultState() = LauncherState(
        pages = listOf(
            HomePage(1L, "Hearth", PageStyle.TEXT, listOf(GridItem(2L, ItemKind.ELTH_CLOCK, 0, 0, 5, 2))),
            HomePage(3L, "Archive", PageStyle.ICONS, emptyList()),
        ),
    )

    private fun toJson(s: LauncherState): JSONObject {
        val pages = JSONArray()
        for (p in s.pages) {
            val items = JSONArray()
            for (i in p.items) {
                val io = JSONObject()
                io.put("id", i.id)
                io.put("kind", i.kind.name)
                io.put("col", i.col)
                io.put("row", i.row)
                io.put("w", i.w)
                io.put("h", i.h)
                io.put("pkg", i.pkg)
                io.put("cls", i.cls)
                io.put("user", i.userSerial)
                io.put("widgetId", i.widgetId)
                io.put("extra", i.extra)
                items.put(io)
            }
            val po = JSONObject()
            po.put("id", p.id)
            po.put("title", p.title)
            po.put("style", p.style.name)
            po.put("items", items)
            pages.put(po)
        }
        val o = JSONObject()
        o.put("pages", pages)
        o.put("homeIndex", s.homeIndex)
        o.put("theme", s.theme.name)
        o.put("useWallpaper", s.useWallpaper)
        o.put("columns", s.columns)
        o.put("rows", s.rows)
        o.put("iconPack", s.iconPack)
        return o
    }

    private fun fromJson(o: JSONObject): LauncherState {
        val pagesJson = o.getJSONArray("pages")
        val pages = ArrayList<HomePage>()
        for (pi in 0 until pagesJson.length()) {
            val po = pagesJson.getJSONObject(pi)
            val itemsJson = po.optJSONArray("items") ?: JSONArray()
            val items = ArrayList<GridItem>()
            for (ii in 0 until itemsJson.length()) {
                val io = itemsJson.getJSONObject(ii)
                val kind = enumOr(io.optString("kind"), ItemKind.APP)
                items += GridItem(
                    id = io.optLong("id"),
                    kind = kind,
                    col = io.optInt("col"),
                    row = io.optInt("row"),
                    w = io.optInt("w", 1),
                    h = io.optInt("h", 1),
                    pkg = io.optString("pkg"),
                    cls = io.optString("cls"),
                    userSerial = io.optLong("user"),
                    widgetId = io.optInt("widgetId", -1),
                    extra = io.optString("extra"),
                )
            }
            pages += HomePage(
                id = po.optLong("id"),
                title = po.optString("title", "Page"),
                style = enumOr(po.optString("style"), PageStyle.ICONS),
                items = items,
            )
        }
        if (pages.isEmpty()) return defaultState()
        return LauncherState(
            pages = pages,
            homeIndex = o.optInt("homeIndex", 0).coerceIn(0, pages.lastIndex),
            theme = enumOr(o.optString("theme"), ThemeId.FAEDHROS),
            useWallpaper = o.optBoolean("useWallpaper", false),
            columns = o.optInt("columns", 5),
            rows = o.optInt("rows", 9),
            iconPack = o.optString("iconPack"),
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val KEY_STATE = "state_v1"
        const val KEY_NEXT_ID = "next_id"
    }
}
