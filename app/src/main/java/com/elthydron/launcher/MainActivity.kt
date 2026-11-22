package com.elthydron.launcher

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.elthydron.launcher.data.AppRepository
import com.elthydron.launcher.data.GridItem
import com.elthydron.launcher.data.ItemKind
import com.elthydron.launcher.data.LauncherStore
import com.elthydron.launcher.data.PageStyle
import com.elthydron.launcher.ui.HomeScreen
import com.elthydron.launcher.ui.theme.ElthTheme
import com.elthydron.launcher.widgets.WidgetHostManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    lateinit var store: LauncherStore
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var widgets: WidgetHostManager
        private set

    /** Goes up by one every time the Home button is pressed while we're already home. */
    var homeEvents by mutableIntStateOf(0)
        private set

    var isDefaultHome by mutableStateOf(true)
        private set

    /** Last measured grid cell size in pixels, used to size new widgets. */
    var cellSizePx: Pair<Float, Float> = 200f to 200f

    private class PendingWidget(val appWidgetId: Int, val pageId: Long, val info: AppWidgetProviderInfo)

    private var pending: PendingWidget? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        store = LauncherStore(this)
        apps = AppRepository(this)
        widgets = WidgetHostManager(this)

        apps.listen { reloadApps() }
        reloadApps()

        setContent {
            ElthTheme(store.state.theme) {
                HomeScreen(this@MainActivity, homeEvents)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.startListening()
    }

    override fun onStop() {
        super.onStop()
        widgets.stopListening()
    }

    override fun onResume() {
        super.onResume()
        isDefaultHome = checkDefaultHome()
    }

    override fun onDestroy() {
        apps.stopListening()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) homeEvents++
    }

    fun reloadApps() {
        lifecycleScope.launch { apps.reload(store.state.iconPack) }
    }

    fun setIconPack(pkg: String) {
        store.setIconPack(pkg)
        reloadApps()
    }

    fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ---- Adding and removing things ----------------------------------------------------

    fun addApp(pageId: Long, pkg: String, cls: String, userSerial: Long) {
        val s = store.state
        val page = s.pages.firstOrNull { it.id == pageId } ?: return
        val w = if (page.style == PageStyle.TEXT) minOf(3, s.columns) else 1
        val ok = store.addItem(pageId, w, 1) { id, c, r ->
            GridItem(id, ItemKind.APP, c, r, w, 1, pkg = pkg, cls = cls, userSerial = userSerial)
        }
        if (!ok) toast("No room left on this page")
    }

    fun addClock(pageId: Long) {
        val w = minOf(5, store.state.columns)
        val ok = store.addItem(pageId, w, 2) { id, c, r -> GridItem(id, ItemKind.ELTH_CLOCK, c, r, w, 2) }
        if (!ok) toast("No room left on this page")
    }

    /** Copies the chosen picture (GIFs included) into the launcher's own storage and frames it. */
    fun addPictureFrame(pageId: Long, uri: Uri) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { copyPicture(uri) }
            if (path == null) {
                toast("Couldn't read that picture")
                return@launch
            }
            val build = { w: Int, h: Int ->
                store.addItem(pageId, w, h) { id, c, r ->
                    GridItem(id, ItemKind.PHOTO_FRAME, c, r, w, h, extra = path)
                }
            }
            if (!build(2, 3) && !build(2, 2) && !build(1, 1)) {
                File(path).delete()
                toast("No room left on this page")
            }
        }
    }

    private fun copyPicture(uri: Uri): String? = try {
        val dir = File(filesDir, "frames")
        dir.mkdirs()
        val ext = when (contentResolver.getType(uri)) {
            "image/gif" -> "gif"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val file = File(dir, "frame_${System.currentTimeMillis()}.$ext")
        val input = contentResolver.openInputStream(uri)
        if (input == null) {
            null
        } else {
            input.use { src -> file.outputStream().use { dst -> src.copyTo(dst) } }
            file.absolutePath
        }
    } catch (e: Exception) {
        null
    }

    private fun releaseItem(item: GridItem) {
        when (item.kind) {
            ItemKind.WIDGET -> widgets.delete(item.widgetId)
            ItemKind.PHOTO_FRAME -> if (item.extra.isNotEmpty()) File(item.extra).delete()
            else -> {}
        }
    }

    fun removeItem(pageId: Long, itemId: Long) {
        store.removeItem(pageId, itemId)?.let { releaseItem(it) }
    }

    fun deletePage(pageId: Long) {
        val removed = store.removePage(pageId) ?: return
        removed.items.forEach { releaseItem(it) }
    }

    // ---- Adding an Android widget: bind → (configure) → place ------------------------

    @Suppress("DEPRECATION")
    fun beginAddWidget(info: AppWidgetProviderInfo, pageId: Long) {
        val id = widgets.host.allocateAppWidgetId()
        pending = PendingWidget(id, pageId, info)
        val bound = try {
            widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        } catch (e: Exception) {
            false
        }
        if (bound) {
            configureOrFinish()
            return
        }
        // First time only: Android asks "Allow Elthydron to create widgets?"
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        try {
            startActivityForResult(intent, REQ_BIND)
        } catch (e: Exception) {
            cancelPending()
            toast("This phone won't let me add that widget")
        }
    }

    private fun configureOrFinish() {
        val p = pending ?: return
        val optional = Build.VERSION.SDK_INT >= 31 &&
            (p.info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (p.info.configure != null && !optional) {
            try {
                widgets.host.startAppWidgetConfigureActivityForResult(this, p.appWidgetId, 0, REQ_CONFIGURE, null)
            } catch (e: Exception) {
                finishAddWidget()
            }
        } else {
            finishAddWidget()
        }
    }

    private fun finishAddWidget() {
        val p = pending ?: return
        pending = null
        val s = store.state
        val (w, h) = widgets.defaultCells(p.info, cellSizePx.first, cellSizePx.second, s.columns, s.rows)
        val ok = store.addItem(p.pageId, w, h) { id, c, r ->
            GridItem(id, ItemKind.WIDGET, c, r, w, h, widgetId = p.appWidgetId)
        }
        if (!ok) {
            widgets.delete(p.appWidgetId)
            toast("No room for a $w×$h widget on this page")
        }
    }

    private fun cancelPending() {
        pending?.let { widgets.delete(it.appWidgetId) }
        pending = null
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_BIND -> if (resultCode == RESULT_OK) configureOrFinish() else cancelPending()
            REQ_CONFIGURE -> if (resultCode == RESULT_OK) finishAddWidget() else cancelPending()
            REQ_ROLE -> {
                isDefaultHome = checkDefaultHome()
                if (!isDefaultHome) openHomeSettings()
            }
        }
    }

    // ---- Being the default home screen -------------------------------------------------

    @Suppress("DEPRECATION")
    private fun checkDefaultHome(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return res?.activityInfo?.packageName == packageName
    }

    @Suppress("DEPRECATION")
    fun requestDefaultHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                try {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE)
                    return
                } catch (e: Exception) {
                    // Fall through to the settings screen.
                }
            }
        }
        openHomeSettings()
    }

    private fun openHomeSettings() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
            }
        }
    }

    /** Swipe down on the home screen → notification shade. */
    @SuppressLint("WrongConstant")
    fun expandNotifications() {
        try {
            val service = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        } catch (e: Throwable) {
        }
    }

    companion object {
        private const val REQ_BIND = 4101
        private const val REQ_CONFIGURE = 4102
        private const val REQ_ROLE = 4103
    }
}
