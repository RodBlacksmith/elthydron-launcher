package com.elthydron.keys

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** The two looks, matching the launcher's Faedhros and Varxarion themes. */
data class KeysPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val key: Color,
    val keyEdge: Color,
    val accent: Color,
    val accent2: Color,
    val text: Color,
    val textDim: Color,
)

val Faedhros = KeysPalette(
    bgTop = Color(0xFF0D0716),
    bgBottom = Color(0xFF2B1545),
    key = Color(0xFF231536),
    keyEdge = Color(0x66D9AE4E),
    accent = Color(0xFFD9AE4E),
    accent2 = Color(0xFF9D72DB),
    text = Color(0xFFF1EAF8),
    textDim = Color(0xFFB4A6C6),
)

val Varxarion = KeysPalette(
    bgTop = Color(0xFF0B0D10),
    bgBottom = Color(0xFF2A211A),
    key = Color(0xFF1F2226),
    keyEdge = Color(0x6639D5C9),
    accent = Color(0xFFC9923F),
    accent2 = Color(0xFF39D5C9),
    text = Color(0xFFECE6DA),
    textDim = Color(0xFFA9A093),
)

/** Your choices, shared by the keyboard and its setup screen. */
data class KeysPrefs(
    val theme: String = "faedhros",
    val hand: String = "right",
    val haptics: Boolean = true,
    val lang: String = "pt",
    /** Key size: 1.0 was the first build's size; 0.85 is 15% smaller. */
    val scale: Float = 0.85f,
) {
    val palette: KeysPalette get() = if (theme == "varxarion") Varxarion else Faedhros

    companion object {
        const val FILE = "keys"

        fun load(ctx: Context): KeysPrefs {
            val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            return KeysPrefs(
                theme = p.getString("theme", "faedhros") ?: "faedhros",
                hand = p.getString("hand", "right") ?: "right",
                haptics = p.getBoolean("haptics", true),
                lang = p.getString("lang", "pt") ?: "pt",
                scale = p.getFloat("scale", 0.85f),
            )
        }

        fun set(ctx: Context, key: String, value: Any) {
            val e = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            when (value) {
                is String -> e.putString(key, value)
                is Boolean -> e.putBoolean(key, value)
                is Long -> e.putLong(key, value)
                is Float -> e.putFloat(key, value)
            }
            e.apply()
        }
    }
}

/** Drakkinborn for Faedhros's numbers, Oxanium for Varxarion's. */
object KeysFonts {
    private var drakkinborn: FontFamily? = null
    private var oxanium: FontFamily? = null

    fun digits(ctx: Context, theme: String): FontFamily = if (theme == "varxarion") {
        oxanium ?: load(ctx, "oxanium.ttf").also { oxanium = it }
    } else {
        drakkinborn ?: load(ctx, "drakkinborn.ttf").also { drakkinborn = it }
    }

    private fun load(ctx: Context, name: String): FontFamily = try {
        FontFamily(Typeface.createFromAsset(ctx.assets, "fonts/$name"))
    } catch (e: Exception) {
        FontFamily.Default
    }
}
