package com.elthydron.launcher

import android.content.Context

object BuildConfigInfo {
    /** e.g. "0.1.7" — read from the installed package, so no BuildConfig is needed. */
    @Suppress("DEPRECATION")
    fun version(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}
