package com.elthydron.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.ViewGroup
import kotlin.math.ceil

/** Hosts ordinary Android widgets (Gmail, Calendar, Keep, Spotify…) inside the launcher. */
class WidgetHostManager(private val activity: Activity) {

    val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    val host = AppWidgetHost(activity.applicationContext, HOST_ID)

    private val userManager = activity.getSystemService(Context.USER_SERVICE) as UserManager
    private val views = HashMap<Int, AppWidgetHostView>()
    private val sizes = HashMap<Int, Pair<Int, Int>>()

    fun startListening() {
        try {
            host.startListening()
        } catch (e: Exception) {
            // Some phones throw here if the host is restarted too quickly; harmless.
        }
    }

    fun stopListening() {
        try {
            host.stopListening()
        } catch (e: Exception) {
        }
    }

    /** The live view for a widget, created once and reused. Null if its app was removed. */
    fun viewFor(appWidgetId: Int): AppWidgetHostView? {
        views[appWidgetId]?.let { return it }
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return null
        val view = host.createView(activity, appWidgetId, info)
        views[appWidgetId] = view
        return view
    }

    fun detach(view: AppWidgetHostView) {
        (view.parent as? ViewGroup)?.removeView(view)
    }

    /** Tells the widget how big it is, so it can choose its layout. Sizes are in dp. */
    @Suppress("DEPRECATION")
    fun updateSize(view: AppWidgetHostView, appWidgetId: Int, wDp: Int, hDp: Int) {
        val size = wDp to hDp
        if (sizes[appWidgetId] == size) return
        sizes[appWidgetId] = size
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(wDp.toFloat(), hDp.toFloat())))
            } else {
                view.updateAppWidgetSize(null, wDp, hDp, wDp, hDp)
            }
        } catch (e: Exception) {
        }
    }

    fun delete(appWidgetId: Int) {
        views.remove(appWidgetId)?.let { detach(it) }
        sizes.remove(appWidgetId)
        try {
            host.deleteAppWidgetId(appWidgetId)
        } catch (e: Exception) {
        }
    }

    /** All widgets on the phone, grouped by app name. Slow-ish: call off the main thread. */
    @Suppress("DEPRECATION")
    fun providerGroups(): List<Pair<String, List<AppWidgetProviderInfo>>> {
        val pm = activity.packageManager
        val all = ArrayList<AppWidgetProviderInfo>()
        for (user in userManager.userProfiles) {
            try {
                all += manager.getInstalledProvidersForProfile(user)
            } catch (e: Exception) {
            }
        }
        val visible = all.filter { info ->
            !(Build.VERSION.SDK_INT >= 28 &&
                (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) != 0)
        }
        return visible
            .groupBy { it.provider.packageName }
            .map { (pkg, list) ->
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) {
                    pkg
                }
                label to list.sortedBy { it.loadLabel(pm).orEmpty().lowercase() }
            }
            .sortedBy { it.first.lowercase() }
    }

    /** Default size in grid cells for a new widget. */
    fun defaultCells(
        info: AppWidgetProviderInfo,
        cellWidthPx: Float, cellHeightPx: Float,
        cols: Int, rows: Int,
    ): Pair<Int, Int> {
        var w = 0
        var h = 0
        if (Build.VERSION.SDK_INT >= 31) {
            w = info.targetCellWidth
            h = info.targetCellHeight
        }
        if (w <= 0) w = ceil(info.minWidth / cellWidthPx.coerceAtLeast(1f)).toInt()
        if (h <= 0) h = ceil(info.minHeight / cellHeightPx.coerceAtLeast(1f)).toInt()
        return w.coerceIn(1, cols) to h.coerceIn(1, rows)
    }

    companion object {
        const val HOST_ID = 0x454C54
    }
}
