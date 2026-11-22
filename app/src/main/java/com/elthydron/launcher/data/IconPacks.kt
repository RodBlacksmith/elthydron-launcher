package com.elthydron.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class IconPackInfo(val pkg: String, val label: String)

/** Finds icon packs installed on the phone (Nova/ADW format, e.g. Whicons). */
object IconPacks {
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME",
    )

    @Suppress("DEPRECATION")
    fun installed(ctx: Context): List<IconPackInfo> {
        val pm = ctx.packageManager
        val seen = LinkedHashMap<String, IconPackInfo>()
        for (action in ACTIONS) {
            val found = try {
                pm.queryIntentActivities(Intent(action), 0)
            } catch (e: Exception) {
                emptyList()
            }
            for (ri in found) {
                val pkg = ri.activityInfo.packageName
                if (!seen.containsKey(pkg)) {
                    seen[pkg] = IconPackInfo(pkg, ri.activityInfo.applicationInfo.loadLabel(pm).toString())
                }
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }
}

/** Reads one icon pack's appfilter.xml and hands out its icons. */
class IconPackLoader(ctx: Context, private val pkg: String) {

    private val res: Resources? = try {
        ctx.packageManager.getResourcesForApplication(pkg)
    } catch (e: Exception) {
        null
    }

    private val byComponent = HashMap<String, String>()
    private val byPackage = HashMap<String, String>()
    private val backs = ArrayList<Bitmap>()
    private var mask: Bitmap? = null
    private var upon: Bitmap? = null
    private var scale = 1f

    val isValid: Boolean get() = res != null && byComponent.isNotEmpty()

    init {
        res?.let { parse(it) }
    }

    private fun parserFor(r: Resources): XmlPullParser? {
        val id = r.getIdentifier("appfilter", "xml", pkg)
        if (id != 0) return r.getXml(id)
        return try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(r.assets.open("appfilter.xml"), "UTF-8")
            parser
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(r: Resources) {
        val parser = parserFor(r) ?: return
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "item" -> {
                            val comp = parser.getAttributeValue(null, "component")
                            val drawable = parser.getAttributeValue(null, "drawable")
                            val cn = comp?.let { parseComponent(it) }
                            if (cn != null && !drawable.isNullOrEmpty()) {
                                val key = "${cn.packageName}/${cn.className}"
                                if (!byComponent.containsKey(key)) byComponent[key] = drawable
                                if (!byPackage.containsKey(cn.packageName)) byPackage[cn.packageName] = drawable
                            }
                        }

                        "iconback" -> {
                            for (i in 0 until parser.attributeCount) {
                                if (parser.getAttributeName(i).startsWith("img")) {
                                    loadBitmap(parser.getAttributeValue(i))?.let { backs.add(it) }
                                }
                            }
                        }

                        "iconmask" -> parser.getAttributeValue(null, "img1")?.let { mask = loadBitmap(it) }
                        "iconupon" -> parser.getAttributeValue(null, "img1")?.let { upon = loadBitmap(it) }
                        "scale" -> parser.getAttributeValue(null, "factor")?.toFloatOrNull()?.let { scale = it }
                    }
                }
                event = parser.next()
            }
        } catch (e: Exception) {
            // A malformed appfilter just means fewer themed icons.
        }
    }

    /** "ComponentInfo{com.whatsapp/com.whatsapp.Main}" → ComponentName. */
    private fun parseComponent(raw: String): ComponentName? {
        val inner = raw.substringAfter("ComponentInfo{", "").substringBefore("}")
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.lastIndex) return null
        val p = inner.substring(0, slash)
        var c = inner.substring(slash + 1)
        if (c.startsWith(".")) c = p + c
        return ComponentName(p, c)
    }

    @Suppress("DEPRECATION")
    private fun drawableByName(name: String): Drawable? {
        val r = res ?: return null
        var id = r.getIdentifier(name, "drawable", pkg)
        if (id == 0) id = r.getIdentifier(name, "mipmap", pkg)
        if (id == 0) return null
        return try {
            r.getDrawable(id, null)
        } catch (e: Exception) {
            null
        }
    }

    private fun loadBitmap(name: String): Bitmap? = try {
        drawableByName(name)?.toBitmap()
    } catch (e: Exception) {
        null
    }

    /** The pack's own icon for this app, or null if the pack doesn't cover it. */
    fun themed(cn: ComponentName): Drawable? {
        val name = byComponent["${cn.packageName}/${cn.className}"] ?: byPackage[cn.packageName] ?: return null
        return drawableByName(name)
    }

    /** For apps the pack doesn't cover: the original icon inside the pack's frame, like Nova does. */
    fun framed(original: Drawable, sizePx: Int, seed: String): Bitmap? {
        if (backs.isEmpty() && mask == null && upon == null) return null
        val full = Rect(0, 0, sizePx, sizePx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (backs.isNotEmpty()) {
            val back = backs[(seed.hashCode() and 0x7fffffff) % backs.size]
            canvas.drawBitmap(back, null, full, paint)
        }

        val inner = (sizePx * scale).toInt().coerceIn(1, sizePx)
        val offset = ((sizePx - inner) / 2).toFloat()
        val layer = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val layerCanvas = Canvas(layer)
        layerCanvas.drawBitmap(original.toBitmap(inner, inner), offset, offset, paint)
        mask?.let { m ->
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            layerCanvas.drawBitmap(m, null, full, maskPaint)
        }
        canvas.drawBitmap(layer, 0f, 0f, paint)

        upon?.let { canvas.drawBitmap(it, null, full, paint) }
        return out
    }
}
