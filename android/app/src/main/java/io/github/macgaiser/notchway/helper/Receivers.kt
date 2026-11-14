package io.github.macgaiser.notchway.helper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** After boot or an app update: switch wireless debugging on and listen for Wi-Fi changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Wireless.log(context, "woken: ${intent.action?.substringAfterLast('.')}")
        Wireless.watchWifi(context)
        MacJobService.schedule(context)
    }
}

/** A Wi-Fi network became available or changed: Android may have switched wireless debugging off. */
class NetworkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Wireless.log(context, "woken: network")
        MacJobService.schedule(context)
    }
}

/** Notchway tells the app which Mac is the user's (over adb, which holds the DUMP permission). */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra("token") ?: return
        Wireless.setMacToken(context, token)
        Wireless.log(context, "Mac set up")
        resultCode = 1
    }
}
