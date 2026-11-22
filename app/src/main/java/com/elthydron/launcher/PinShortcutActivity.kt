package com.elthydron.launcher

import android.app.Activity
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/**
 * Chrome's "Add to Home screen" (and other apps' shortcuts) land here. The shortcut is accepted
 * and appears in the Archive; if its name matches a folder's rule (Elthydron, Azgaar, Armoria…)
 * it joins that folder on its own.
 */
class PinShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                val request = launcherApps.getPinItemRequest(intent)
                if (request != null &&
                    request.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT &&
                    request.isValid &&
                    request.accept()
                ) {
                    val name = request.shortcutInfo?.shortLabel ?: "Shortcut"
                    Toast.makeText(this, "$name added to the Archive", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't add that shortcut", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
