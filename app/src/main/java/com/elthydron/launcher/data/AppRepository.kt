package com.elthydron.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app, or a web shortcut pinned from Chrome ("Add to Home screen"). */
class AppEntry(
    val label: String,
    val pkg: String,
    val cls: String,
    val user: UserHandle,
    val userSerial: Long,
    val icon: ImageBitmap,
    val isGame: Boolean,
    val shortcutId: String = "",
) {
    val isShortcut: Boolean get() = shortcutId.isNotEmpty()
    val key: String
        get() = if (isShortcut) "sc:$pkg/$shortcutId#$userSerial" else "$pkg/$cls#$userSerial"
}

/** Every launchable app on the phone (dual apps and work profile included), with icons. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val density = context.resources.displayMetrics.density
    private val iconPx = (56 * density).toInt()

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var byKey by mutableStateOf<Map<String, AppEntry>>(emptyMap())
        private set

    var loaded by mutableStateOf(false)
        private set

    private var callback: LauncherApps.Callback? = null

    /** [iconPack] is a package name, or "" for original icons; [custom] maps app keys to your own pictures. */
    suspend fun reload(iconPack: String, custom: Map<String, String> = emptyMap()) {
        val list = withContext(Dispatchers.Default) { loadAll(iconPack, custom) }
        apps = list
        byKey = list.associateBy { it.key }
        loaded = true
    }

    @Suppress("DEPRECATION")
    private fun loadAll(iconPack: String, custom: Map<String, String>): List<AppEntry> {
        val pm = context.packageManager
        val pack = if (iconPack.isEmpty()) null else IconPackLoader(context, iconPack).takeIf { it.isValid }
        val out = ArrayList<AppEntry>()
        for (user in userManager.userProfiles) {
            val serial = userManager.getSerialNumberForUser(user)
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: Exception) {
                emptyList()
            }
            for (info in activities) {
                val cn = info.componentName
                if (cn.packageName == context.packageName) continue
                val own = customIcon(custom["${cn.packageName}/${cn.className}#$serial"])
                val icon = own ?: try {
                    val themed = pack?.themed(cn)
                    val framed = if (pack != null && themed == null) pack.framed(info.getIcon(0), iconPx, cn.packageName) else null
                    val drawable = when {
                        themed != null -> pm.getUserBadgedIcon(themed, user)
                        framed != null -> pm.getUserBadgedIcon(BitmapDrawable(context.resources, framed), user)
                        else -> info.getBadgedIcon(0)
                    }
                    drawable.toBitmap(iconPx, iconPx).asImageBitmap()
                } catch (e: Exception) {
                    continue
                }
                val appInfo = info.applicationInfo
                val game = appInfo.category == ApplicationInfo.CATEGORY_GAME ||
                    (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                out += AppEntry(info.label.toString(), cn.packageName, cn.className, user, serial, icon, game)
            }
            out += pinnedShortcuts(user, serial, custom)
        }
        out.sortBy { sortKey(it.label) }
        return out
    }

    private fun customIcon(path: String?): ImageBitmap? {
        if (path.isNullOrEmpty()) return null
        return try {
            android.graphics.BitmapFactory.decodeFile(path)
                ?.let { android.graphics.Bitmap.createScaledBitmap(it, iconPx, iconPx, true) }
                ?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

    private fun pinnedShortcuts(user: UserHandle, serial: Long, custom: Map<String, String>): List<AppEntry> {
        if (Build.VERSION.SDK_INT < 25) return emptyList()
        return try {
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            val found: List<ShortcutInfo> = launcherApps.getShortcuts(query, user) ?: emptyList()
            found.mapNotNull { si ->
                val drawable = launcherApps.getShortcutIconDrawable(si, context.resources.displayMetrics.densityDpi)
                    ?: return@mapNotNull null
                val label = (si.shortLabel ?: si.longLabel ?: si.`package`).toString()
                val icon = customIcon(custom["sc:${si.`package`}/${si.id}#$serial"])
                    ?: drawable.toBitmap(iconPx, iconPx).asImageBitmap()
                AppEntry(label, si.`package`, "", user, serial, icon, false, si.id)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun find(key: String): AppEntry? = byKey[key]

    private fun userFor(serial: Long): UserHandle =
        userManager.getUserForSerialNumber(serial) ?: Process.myUserHandle()

    fun launch(entry: AppEntry) {
        try {
            if (entry.isShortcut) {
                if (Build.VERSION.SDK_INT >= 25) {
                    launcherApps.startShortcut(entry.pkg, entry.shortcutId, null, null, entry.user)
                }
            } else {
                launcherApps.startMainActivity(ComponentName(entry.pkg, entry.cls), entry.user, null, null)
            }
        } catch (e: Exception) {
            val fallback = context.packageManager.getLaunchIntentForPackage(entry.pkg)
            if (fallback != null) {
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(fallback)
                } catch (e2: Exception) {
                    toast("Couldn't open ${entry.label}")
                }
            } else {
                toast("Couldn't open ${entry.label}")
            }
        }
    }

    fun appInfo(entry: AppEntry) {
        try {
            if (entry.isShortcut) throw IllegalStateException()
            launcherApps.startAppDetailsActivity(ComponentName(entry.pkg, entry.cls), entry.user, null, null)
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${entry.pkg}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e2: Exception) {
                toast("Couldn't open app info")
            }
        }
    }

    /** Uninstalls an app, or unpins a web shortcut. */
    fun remove(entry: AppEntry) {
        if (entry.isShortcut) {
            if (Build.VERSION.SDK_INT < 25) return
            try {
                val query = LauncherApps.ShortcutQuery()
                    .setPackage(entry.pkg)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val keep = (launcherApps.getShortcuts(query, entry.user) ?: emptyList())
                    .map { it.id }
                    .filter { it != entry.shortcutId }
                launcherApps.pinShortcuts(entry.pkg, keep, entry.user)
            } catch (e: Exception) {
                toast("Couldn't remove that shortcut")
            }
            return
        }
        try {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            toast("Couldn't start the uninstall")
        }
    }

    /** Calls [onChange] whenever apps or pinned shortcuts change. */
    fun listen(onChange: () -> Unit) {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                onChange()
            }

            override fun onPackageAdded(packageName: String, user: UserHandle) {
                onChange()
            }

            override fun onPackageChanged(packageName: String, user: UserHandle) {
                onChange()
            }

            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                onChange()
            }

            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                onChange()
            }

            override fun onShortcutsChanged(packageName: String, shortcuts: List<ShortcutInfo>, user: UserHandle) {
                onChange()
            }
        }
        callback = cb
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
    }

    fun stopListening() {
        callback?.let { launcherApps.unregisterCallback(it) }
        callback = null
    }

    private fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    companion object {
        /** Lower-case, accents removed, so "Échos" sorts with E. */
        fun sortKey(label: String): String =
            java.text.Normalizer.normalize(label.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
    }
}
