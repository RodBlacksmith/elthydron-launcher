package com.elthydron.launcher

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.AppRepository
import com.elthydron.launcher.data.Party
import com.elthydron.launcher.data.Stone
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
import com.elthydron.launcher.widgets.WidgetHostManager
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
    lateinit var widgets: WidgetHostManager
        private set

    private class PendingWidget(val appWidgetId: Int, val info: AppWidgetProviderInfo)

    private var pendingWidget: PendingWidget? = null

    /** What the gallery picker is choosing a picture for: an app's icon or a companion's stone. */
    private var pictureFor: ((Uri) -> Unit)? = null
    private val pickPicture = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val use = pictureFor
        pictureFor = null
        if (uri != null && use != null) use(uri)
    }

    /** Which party the contact picker is choosing a companion for. */
    private var contactForParty: Long? = null
    private val pickContact = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val party = contactForParty
        contactForParty = null
        val uri = result.data?.data
        if (result.resultCode == RESULT_OK && uri != null && party != null) addCompanion(party, uri)
    }

    /** The number waiting for Android's "Allow Elthydron to make phone calls?". */
    private var pendingCall: String? = null
    private val askCall = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val number = pendingCall
        pendingCall = null
        if (number != null) {
            if (granted) placeCall(number) else openDialer(number)
        }
    }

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

    /** Whether the Dreamvow can read when the phone was last used (Usage access). */
    var totemAccess by mutableStateOf(false)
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
        widgets = WidgetHostManager(this)

        Reminders.ensureChannel(this)
        Reminders.rescheduleAll(this)
        apps.listen { reloadApps() }
        reloadApps()
        vault.seedParties()
        body.watchSleep()
        scanHearth()

        setContent {
            ElthTheme(vault.state.theme) {
                Root(this@MainActivity, homeEvents)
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
        totemAccess = com.elthydron.launcher.elth.Totem.hasAccess(this)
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
            apps.reload(vault.state.iconPack, vault.state.customIcons)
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

    // ---- Your own icons --------------------------------------------------------------

    fun changeIcon(app: AppEntry) {
        val key = app.key
        pickPictureThen { uri -> setCustomIcon(key, uri) }
    }

    private fun pickPictureThen(use: (Uri) -> Unit) {
        pictureFor = use
        try {
            pickPicture.launch("image/*")
        } catch (e: Exception) {
            pictureFor = null
            toast("Couldn't open the gallery")
        }
    }

    fun resetIcon(app: AppEntry) {
        vault.state.customIcons[app.key]?.let { File(it).delete() }
        vault.clearCustomIcon(app.key)
        reloadApps()
    }

    /** Crops the picture to a square, shrinks it to icon size and keeps it. */
    private fun setCustomIcon(key: String, uri: Uri) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { squarePicture(uri, "icons") }
            if (path == null) {
                toast("Couldn't read that picture")
                return@launch
            }
            vault.state.customIcons[key]?.let { File(it).delete() }
            vault.setCustomIcon(key, path)
            reloadApps()
        }
    }

    /** Reads a picture, crops it to a centred square, shrinks it to 256 px and keeps it as a PNG. */
    private fun squarePicture(uri: Uri, folder: String): String? = try {
        val src = if (Build.VERSION.SDK_INT >= 28) {
            android.graphics.ImageDecoder.decodeBitmap(
                android.graphics.ImageDecoder.createSource(contentResolver, uri)
            ) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1024) decoder.setTargetSampleSize(longest / 1024)
            }
        } else {
            contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
        }
        if (src == null) {
            null
        } else {
            val side = minOf(src.width, src.height)
            val square = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val small = android.graphics.Bitmap.createScaledBitmap(square, 256, 256, true)
            val dir = File(filesDir, folder)
            dir.mkdirs()
            val file = File(dir, "${folder}_${System.nanoTime()}.png")
            file.outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        }
    } catch (e: Throwable) {
        null
    }

    // ---- The Sending Stone ---------------------------------------------------------

    /** Opens the phone's contacts; the one you choose joins [partyId]. */
    fun addCompanion(partyId: Long) {
        contactForParty = partyId
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        try {
            pickContact.launch(intent)
        } catch (e: Exception) {
            contactForParty = null
            toast("Couldn't open your contacts")
        }
    }

    /**
     * The picker lets us read just the chosen number, without asking for all your contacts.
     * Their photo comes along when the phone allows it; otherwise the stone gets their initial.
     */
    private fun addCompanion(partyId: Long, uri: Uri) {
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                try {
                    contentResolver.query(
                        uri,
                        arrayOf(
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                        ),
                        null, null, null,
                    )?.use { c ->
                        if (!c.moveToFirst()) {
                            null
                        } else {
                            val name = c.getString(0).orEmpty()
                            val number = c.getString(1).orEmpty()
                            val photoUri = c.getString(2)
                            val photo = photoUri?.let { squarePicture(Uri.parse(it), "stones") }.orEmpty()
                            Triple(name, number, photo)
                        }
                    }
                } catch (e: Exception) {
                    null
                }
            }
            if (found == null || found.second.isBlank()) {
                toast("Couldn't read that contact's number")
                return@launch
            }
            val (name, number, photo) = found
            val party = vault.state.parties.firstOrNull { it.id == partyId } ?: return@launch
            if (party.stones.any { sameNumber(it.number, number) }) {
                if (photo.isNotEmpty()) File(photo).delete()
                toast("${name.ifBlank { number }} is already in ${party.name}")
                return@launch
            }
            vault.addStone(partyId, Stone(vault.newId(), name.ifBlank { number }, number, photo))
            toast("${name.ifBlank { number }} joins ${party.name}")
        }
    }

    private fun sameNumber(a: String, b: String): Boolean {
        val da = a.filter { it.isDigit() }
        val db = b.filter { it.isDigit() }
        return da.isNotEmpty() && db.isNotEmpty() && (da.endsWith(db.takeLast(9)) || db.endsWith(da.takeLast(9)))
    }

    /** Rings them straight away. The first time, Android asks once if Elthydron may make calls. */
    fun call(stone: Stone) {
        if (checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            placeCall(stone.number)
        } else {
            pendingCall = stone.number
            try {
                askCall.launch(android.Manifest.permission.CALL_PHONE)
            } catch (e: Exception) {
                pendingCall = null
                openDialer(stone.number)
            }
        }
    }

    private fun placeCall(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)))
        } catch (e: Exception) {
            openDialer(number)
        }
    }

    /** Without leave to call, the dialer opens with the number ready: one more tap. */
    private fun openDialer(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        } catch (e: Exception) {
            toast("Couldn't open the dialer")
        }
    }

    fun changeStonePicture(stone: Stone) {
        val id = stone.id
        pickPictureThen { uri ->
            lifecycleScope.launch {
                val path = withContext(Dispatchers.IO) { squarePicture(uri, "stones") }
                if (path == null) {
                    toast("Couldn't read that picture")
                    return@launch
                }
                val old = vault.findStone(id)?.photo.orEmpty()
                vault.updateStone(id) { it.copy(photo = path) }
                if (old.isNotEmpty()) File(old).delete()
            }
        }
    }

    fun removeStone(stone: Stone) {
        if (stone.photo.isNotEmpty()) File(stone.photo).delete()
        vault.removeStone(stone.id)
    }

    fun dissolveParty(party: Party) {
        for (s in party.stones) if (s.photo.isNotEmpty()) File(s.photo).delete()
        vault.removeParty(party.id)
    }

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

    // ---- The Observatory: real Android widgets ------------------------------------

    /** bind (Android asks once: "Allow Elthydron to create widgets?") → configure → place. */
    @Suppress("DEPRECATION")
    fun beginAddWidget(info: AppWidgetProviderInfo) {
        val id = widgets.host.allocateAppWidgetId()
        pendingWidget = PendingWidget(id, info)
        val bound = try {
            widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        } catch (e: Exception) {
            false
        }
        if (bound) {
            configureOrFinish()
            return
        }
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        try {
            startActivityForResult(intent, REQ_BIND)
        } catch (e: Exception) {
            cancelPendingWidget()
            toast("This phone won't let me add that widget")
        }
    }

    private fun configureOrFinish() {
        val p = pendingWidget ?: return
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
        val p = pendingWidget ?: return
        pendingWidget = null
        vault.addWatch(p.appWidgetId, defaultWidgetHeight(p.info))
    }

    private fun cancelPendingWidget() {
        pendingWidget?.let { widgets.delete(it.appWidgetId) }
        pendingWidget = null
    }

    /** A sensible first height; Gmail starts tall enough for five emails. Change it with Arrange. */
    private fun defaultWidgetHeight(info: AppWidgetProviderInfo): Int {
        val density = resources.displayMetrics.density
        val pkg = info.provider.packageName
        if (pkg == "com.google.android.gm") return 400
        var dp = (info.minHeight / density).toInt()
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) dp = maxOf(dp, info.targetCellHeight * 90)
        return (dp + 24).coerceIn(120, 480)
    }

    fun removeWidget(id: Int) {
        vault.removeWatch(id)
        widgets.delete(id)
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
        when (requestCode) {
            REQ_ROLE -> {
                isDefaultHome = checkDefaultHome()
                if (!isDefaultHome) openHomeSettings()
            }
            REQ_BIND -> if (resultCode == RESULT_OK) configureOrFinish() else cancelPendingWidget()
            REQ_CONFIGURE -> if (resultCode == RESULT_OK) finishAddWidget() else cancelPendingWidget()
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
        private const val REQ_BIND = 4101
        private const val REQ_CONFIGURE = 4102
        private const val KEEP = "com.google.android.keep"
    }
}
