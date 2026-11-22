package com.elthydron.launcher.data

enum class ThemeId { FAEDHROS, VARXARION }

/** ICONS = icon + label. TEXT = names only, for minimalist pages. */
enum class PageStyle { ICONS, TEXT }

enum class ItemKind { APP, WIDGET, ELTH_CLOCK, PHOTO_FRAME }

/** Anything placed on a page grid: an app, an Android widget or an Elthydron widget. */
data class GridItem(
    val id: Long,
    val kind: ItemKind,
    val col: Int,
    val row: Int,
    val w: Int,
    val h: Int,
    val pkg: String = "",
    val cls: String = "",
    val userSerial: Long = 0L,
    val widgetId: Int = -1,
    /** Extra data, e.g. the saved picture's file path for a picture frame. */
    val extra: String = "",
) {
    fun overlaps(c: Int, r: Int, cw: Int, ch: Int): Boolean =
        c < col + w && col < c + cw && r < row + h && row < r + ch
}

data class HomePage(
    val id: Long,
    val title: String,
    val style: PageStyle,
    val items: List<GridItem>,
)

data class LauncherState(
    val pages: List<HomePage>,
    val homeIndex: Int = 0,
    val theme: ThemeId = ThemeId.FAEDHROS,
    val useWallpaper: Boolean = false,
    val columns: Int = 5,
    val rows: Int = 9,
    /** Package name of the chosen icon pack, or "" for original icons. */
    val iconPack: String = "",
)

object GridMath {
    fun canPlace(
        items: List<GridItem>, cols: Int, rows: Int,
        ignoreId: Long, c: Int, r: Int, w: Int, h: Int,
    ): Boolean {
        if (w < 1 || h < 1 || c < 0 || r < 0 || c + w > cols || r + h > rows) return false
        return items.none { it.id != ignoreId && it.overlaps(c, r, w, h) }
    }

    /** First free top-left spot (scanning row by row) for a w×h item, or null. */
    fun findFreeSpot(items: List<GridItem>, cols: Int, rows: Int, w: Int, h: Int): Pair<Int, Int>? {
        if (w > cols || h > rows) return null
        for (r in 0..rows - h) {
            for (c in 0..cols - w) {
                if (canPlace(items, cols, rows, -1L, c, r, w, h)) return c to r
            }
        }
        return null
    }
}
