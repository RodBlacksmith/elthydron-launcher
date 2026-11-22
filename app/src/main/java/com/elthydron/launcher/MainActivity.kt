package com.elthydron.launcher

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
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
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.AppRepository
import com.elthydron.launcher.data.Vault
import com.elthydron.launcher.data.VyrStore
import com.elthydron.launcher.elth.Bard
import com.elthydron.launcher.elth.Body
import com.elthydron.launcher.elth.CalendarReader
import com.elthydron.launcher.elth.DayEvent
import com.elthydron.launcher.elth.FaceScan
import com.elthydron.launcher.elth.Faces
import com.elthydron.launcher.elth.RavenListener
import com.elthydron.launcher.elth.Reminders
import com.elthydron.launcher.ui.Root
import com.elthydron.launcher.ui.theme.ElthTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    lateinit var vault: Vault
        private set
    lateinit var vyr: VyrStore
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var body: Body
        private set
    lateinit var bard: Bard
        private set

    /** Goes up by one every time Home is pressed while we're already home. */
    var homeEvents by mutableIntStateOf(0)
        private set

    var isDefaultHome by mutableStateOf(true)
        private set
    var events by mutableStateOf<List<DayEvent>>(emptyList())
        private set
    var nextAlarm by mutableStateOf<Long?>(null)
        private set
    var ravensEnabled by mutableStateOf(false)
        private set
    var calendarAllowed by mutableStateOf(false)
        private set
    var stepsAllowed by mutableStateOf(false)
        private set
    var batteryFree by mutableStateOf(false)
        private set
    var hearthScan by mutableStateOf<FaceScan?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        vault = Vault.get(this)
        vyr = VyrStore.get(this)
        apps = AppRepository(this)
        body = Body(this)
        bard = Bard(this)

        Reminders.ensureChannel(this)
        Reminders.rescheduleAll(this)
        apps.listen { reloadApps() }
        reloadApps()
        body.watchSleep()
        scanHearth()

        setContent {
            ElthTheme(vault.state.theme) {
                Root(this@MainActivity, homeEvents)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        bard.start()
    }

    override fun onDestroy() {
        apps.stopListening()
        body.stopSteps()
        body.stopWatchingSleep()
        bard.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) homeEvents++
    }

    /** Re-reads everything that can change while we're away: calendar, alarm, permissions. */
    fun refresh() {
        isDefaultHome = checkDefaultHome()
        ravensEnabled = RavenListener.isEnabled(this)
        calendarAllowed = CalendarReader.hasPermission(this)
        stepsAllowed = body.hasStepPermission()
        batteryFree = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        if (stepsAllowed) body.startSteps()
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        nextAlarm = am.nextAlarmClock?.triggerTime
        lifecycleScope.launch {
            events = withContext(Dispatchers.IO) { CalendarReader.upcoming(this@MainActivity) }
        }
    }

    fun reloadApps() {
        lifecycleScope.launch {
            apps.reload(vault.state.iconPack)
            vault.seedPaths(apps.apps)
        }
    }

    fun setIconPack(pkg: String) {
        vault.setIconPack(pkg)
        reloadApps()
    }

    fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    fun launch(entry: AppEntry) = apps.launch(entry)

    // ---- The Hearth picture --------------------------------------------------------

    /** Copies the chosen picture (GIFs included) into the launcher's own storage. */
    fun setHearthPicture(uri: Uri) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { copyPicture(uri) }
            if (path == null) {
                toast("Couldn't read that picture")
                return@launch
            }
            val old = vault.state.hearthPicture
            vault.setHearthPicture(path)
            if (old.isNotEmpty() && old != path) File(old).delete()
            scanHearth()
        }
    }

    fun removeHearthPicture() {
        val old = vault.state.hearthPicture
        vault.setHearthPicture("")
        if (old.isNotEmpty()) File(old).delete()
        hearthScan = null
    }

    private fun scanHearth() {
        val path = vault.state.hearthPicture
        if (path.isEmpty()) {
            hearthScan = null
            return
        }
        lifecycleScope.launch {
            hearthScan = withContext(Dispatchers.Default) { Faces.scan(path) }
        }
    }

    private fun copyPicture(uri: Uri): String? = try {
        val dir = File(filesDir, "hearth")
        dir.mkdirs()
        val ext = when (contentResolver.getType(uri)) {
            "image/gif" -> "gif"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val file = File(dir, "hearth_${System.currentTimeMillis()}.$ext")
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

    // ---- Vyr -----------------------------------------------------------------------

    fun addReminder(text: String, at: Long) {
        val r = vyr.addReminder(text, at)
        Reminders.schedule(this, r)
    }

    fun deleteReminder(id: Long) {
        Reminders.cancel(this, id)
        vyr.deleteReminder(id)
    }

    /** Opens Google Keep with the note already written; one tap there saves it. */
    fun noteToKeep(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        val keep = Intent(send).setPackage(KEEP)
        try {
            if (packageManager.resolveActivity(keep, 0) != null) {
                startActivity(keep)
            } else {
                startActivity(Intent.createChooser(send, "Save the note in…"))
            }
        } catch (e: Exception) {
            toast("Couldn't open Keep")
        }
    }

    fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            toast("Open Settings → Notification access and allow Elthydron")
        }
    }

    /** JOYUI/MIUI: let Elthydron start on its own, so Vyr keeps reading your mail. */
    fun openAutostart() {
        val miui = Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
        try {
            startActivity(miui)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (e2: Exception) {
                toast("Open Settings → Apps → Elthydron → Autostart")
            }
        }
    }

    @SuppressLint("BatteryLife")
    fun requestBatteryFreedom() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e2: Exception) {
                toast("Open Settings → Battery → Elthydron → No restrictions")
            }
        }
    }

    // ---- Being the home screen -----------------------------------------------------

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

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_ROLE) {
            isDefaultHome = checkDefaultHome()
            if (!isDefaultHome) openHomeSettings()
        }
    }

    /** Swipe down on the Hearth → notification shade. */
    @SuppressLint("WrongConstant")
    fun expandNotifications() {
        try {
            val service = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        } catch (e: Throwable) {
        }
    }

    companion object {
        private const val REQ_ROLE = 4103
        private const val KEEP = "com.google.android.keep"
    }
}
