package com.elthydron.launcher.elth

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.elthydron.launcher.data.Raven
import com.elthydron.launcher.data.VyrStore

/**
 * Reads the notifications Gmail and Proton Mail post when mail arrives (sender, subject, preview)
 * and hands them to Vyr, who sorts them with your rules. Nothing leaves the phone.
 */
class RavenListener : NotificationListenerService() {

    override fun onListenerConnected() {
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (e: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg !in MAIL_APPS) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val ex = n.extras ?: return
        val sender = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val subject = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        if (sender.isEmpty() && subject.isEmpty()) return
        val preview = big.removePrefix(subject).trim().replace(Regex("\\s+"), " ").take(160)
        n.contentIntent?.let { intents[sbn.key] = it }
        VyrStore.get(this).upsertRaven(sbn.key, pkg, sender, subject, preview, sbn.postTime)
    }

    companion object {
        val MAIL_APPS = mapOf(
            "com.google.android.gm" to "Gmail",
            "ch.protonmail.android" to "Proton",
            "me.proton.android.mail" to "Proton",
        )

        /** Tapping a raven opens the email itself, while the phone still remembers how. */
        private val intents = HashMap<String, PendingIntent>()

        fun isEnabled(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun open(ctx: Context, raven: Raven) {
            val pi = intents[raven.key]
            if (pi != null) {
                try {
                    pi.send()
                    return
                } catch (e: Exception) {
                    intents.remove(raven.key)
                }
            }
            val launch = ctx.packageManager.getLaunchIntentForPackage(raven.pkg) ?: return
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(launch)
            } catch (e: Exception) {
            }
        }
    }
}
