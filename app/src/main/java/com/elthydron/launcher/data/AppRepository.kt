package com.elthydron.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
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

class AppEntry(
    val label: String,
    val pkg: String,
    val cls: String,
    val user: UserHandle,
    val userSerial: Long,
    val icon: ImageBitmap,
) {
    val key: String get() = keyOf(pkg, cls, userSerial)

    companion object {
        fun keyOf(pkg: String, cls: String, serial: Long) = "$pkg/$cls#$serial"
    }
}

/** Every launchable app on the phone (including dual apps / work profile), with icons. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val iconPx = (56 * context.resources.displayMetrics.density).toInt()

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    private var byKey by mutableStateOf<Map<String, AppEntry>>(emptyMap())

    private var callback: LauncherApps.Callback? = null

    /** Reloads every app. [iconPack] is a package name, or "" for original icons. */
    suspend fun reload(iconPack: String) {
        val list = withContext(Dispatchers.Default) { loadAll(iconPack) }
        apps = list
        byKey = list.associateBy { it.key }
    }

    private fun loadAll(iconPack: String): List<AppEntry> {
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
                val icon = try {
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
                out += AppEntry(info.label.toString(), cn.packageName, cn.className, user, serial, icon)
            }
        }
        out.sortBy { it.label.lowercase() }
        return out
    }

    fun find(pkg: String, cls: String, userSerial: Long): AppEntry? = byKey[AppEntry.keyOf(pkg, cls, userSerial)]

    private fun userFor(serial: Long): UserHandle =
        userManager.getUserForSerialNumber(serial) ?: Process.myUserHandle()

    fun launch(entry: AppEntry) = launch(entry.pkg, entry.cls, entry.userSerial)

    fun launch(pkg: String, cls: String, userSerial: Long) {
        try {
            launcherApps.startMainActivity(ComponentName(pkg, cls), userFor(userSerial), null, null)
        } catch (e: Exception) {
            val fallback = context.packageManager.getLaunchIntentForPackage(pkg)
            if (fallback != null) {
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(fallback)
                } catch (e2: Exception) {
                    toast("Couldn't open that app")
                }
            } else {
                toast("That app seems to be gone")
            }
        }
    }

    fun appInfo(pkg: String, cls: String, userSerial: Long) {
        try {
            launcherApps.startAppDetailsActivity(ComponentName(pkg, cls), userFor(userSerial), null, null)
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e2: Exception) {
                toast("Couldn't open app info")
            }
        }
    }

    fun uninstall(pkg: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            toast("Couldn't start the uninstall")
        }
    }

    /** Calls [onChange] whenever apps are installed, removed or updated. */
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
        }
        callback = cb
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
    }

    fun stopListening() {
        callback?.let { launcherApps.unregisterCallback(it) }
        callback = null
    }

    private fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}
