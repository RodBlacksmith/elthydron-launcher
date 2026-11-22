package com.elthydron.launcher.elth

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Real date → Elthydron date.
 *
 * For now the real year 2026 is anchored to 1345 P.F. (the year the Faedhros game is set in),
 * with real days and months shown as numbers. Swap in Elthydron month names here once they exist.
 */
object ElthCalendar {
    const val ANCHOR_REAL_YEAR = 2026
    const val ANCHOR_PF_YEAR = 1345

    private val roman = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")

    fun pfYear(date: LocalDate): Int = ANCHOR_PF_YEAR + (date.year - ANCHOR_REAL_YEAR)

    /** e.g. "Saturday · 21 · XI · 1345 P.F." */
    fun format(date: LocalDate): String {
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
        val month = roman[date.monthValue - 1]
        return "$weekday · ${date.dayOfMonth} · $month · ${pfYear(date)} P.F."
    }
}
