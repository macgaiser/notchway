package io.github.macgaiser.notchway.helper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** After boot or an app update: switch wireless debugging on and listen for Wi-Fi changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Wireless.watchWifi(context)
        Wireless.ensureOnWithRetries(context, "start (${intent.action?.substringAfterLast('.')})") { pending.finish() }
    }
}

/** A Wi-Fi network became available or changed: Android may have switched wireless debugging off. */
class NetworkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Wireless.ensureOnWithRetries(context, "network") { pending.finish() }
    }
}
