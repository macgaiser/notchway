package io.github.macgaiser.notchway.helper

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.provider.Settings

/** Switches "Wireless debugging" back on. Needs WRITE_SECURE_SETTINGS, granted once from the Mac. */
object Wireless {
    private const val SETTING = "adb_wifi_enabled"

    fun canWrite(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun isOn(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, SETTING, 0) == 1

    /** Returns true when wireless debugging is on afterwards. */
    fun ensureOn(ctx: Context): Boolean {
        if (isOn(ctx)) return true
        if (!canWrite(ctx)) return false
        return try {
            Settings.Global.putInt(ctx.contentResolver, SETTING, 1)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private const val PREFS = "log"

    /** Keeps the last events so the app can show what happened while it was not on screen. */
    fun log(ctx: Context, line: String) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = java.text.SimpleDateFormat("dd.MM. HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val old = prefs.getString("lines", "")!!.split("\n").filter { it.isNotBlank() }
        prefs.edit().putString("lines", (listOf("$stamp $line") + old).take(12).joinToString("\n")).apply()
    }

    fun history(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lines", "") ?: ""

    /**
     * Android itself switches wireless debugging off around a network change, possibly after our first
     * try. So try again a few times for a short while.
     */
    fun ensureOnWithRetries(ctx: Context, reason: String, done: () -> Unit) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val delays = longArrayOf(0, 2000, 5000, 8000)
        var last = isOn(ctx)
        log(ctx, "$reason: on=$last, permission=${canWrite(ctx)}")
        delays.forEachIndexed { i, delay ->
            handler.postDelayed({
                val ok = ensureOn(ctx)
                if (ok != last || i == delays.lastIndex) log(ctx, "try ${i + 1}: on=$ok")
                last = ok
                if (i == delays.lastIndex) done()
            }, delay)
        }
    }

    /** Asks the system to wake the app whenever a Wi-Fi network shows up, even if the app is not running. */
    fun watchWifi(ctx: Context) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val intent = Intent(ctx, NetworkReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        cm.registerNetworkCallback(request, pending)
    }
}
