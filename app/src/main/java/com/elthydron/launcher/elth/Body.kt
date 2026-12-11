package com.elthydron.launcher.elth

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.elthydron.launcher.data.VyrStore

/**
 * The hero's body: steps from the phone's own step counter, and nights from Sleep as Android
 * (it announces when tracking starts and stops, and when the alarm is dismissed).
 */
class Body(private val ctx: Context) : SensorEventListener {

    private val sensors = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var listening = false

    fun hasStepPermission(): Boolean =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun hasStepCounter(): Boolean = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun startSteps() {
        if (listening || !hasStepPermission()) return
        val counter = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        listening = sensors.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stopSteps() {
        if (listening) sensors.unregisterListener(this)
        listening = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_STEP_COUNTER && event.values.isNotEmpty()) {
            val boot = try {
                android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
            } catch (e: Exception) {
                -1
            }
            VyrStore.get(ctx).addStepCounter(event.values[0], boot)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ---- Sleep as Android ----------------------------------------------------------

    private val sleepWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            val store = VyrStore.get(context)
            val now = System.currentTimeMillis()
            when {
                action.endsWith("SLEEP_TRACKING_STARTED") -> store.startSleep(now, "saa")
                action.endsWith("SLEEP_TRACKING_STOPPED") || action.endsWith("ALARM_ALERT_DISMISS") -> store.endSleep(now)
            }
        }
    }

    fun watchSleep() {
        val filter = IntentFilter()
        for (a in SLEEP_EVENTS) filter.addAction(a)
        ContextCompat.registerReceiver(ctx, sleepWatcher, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    fun stopWatchingSleep() {
        try {
            ctx.unregisterReceiver(sleepWatcher)
        } catch (e: Exception) {
        }
    }

    companion object {
        const val SLEEP_PACKAGE = "com.urbandroid.sleep"

        private val SLEEP_EVENTS = listOf(
            "com.urbandroid.sleep.alarmclock.SLEEP_TRACKING_STARTED",
            "com.urbandroid.sleep.alarmclock.SLEEP_TRACKING_STOPPED",
            "com.urbandroid.sleep.SLEEP_TRACKING_STARTED",
            "com.urbandroid.sleep.SLEEP_TRACKING_STOPPED",
            "com.urbandroid.sleep.alarmclock.ALARM_ALERT_DISMISS",
        )

        /** "Make camp": asks Sleep as Android to start tracking tonight. */
        fun makeCamp(ctx: Context): Boolean {
            val action = "com.urbandroid.sleep.alarmclock.START_SLEEP_TRACK"
            val intent = Intent(action).setPackage(SLEEP_PACKAGE)
            return try {
                if (ctx.packageManager.resolveActivity(intent, 0) != null) {
                    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    ctx.sendBroadcast(intent)
                }
                true
            } catch (e: Exception) {
                val open = ctx.packageManager.getLaunchIntentForPackage(SLEEP_PACKAGE)
                if (open != null) {
                    ctx.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                } else {
                    false
                }
            }
        }
    }
}
