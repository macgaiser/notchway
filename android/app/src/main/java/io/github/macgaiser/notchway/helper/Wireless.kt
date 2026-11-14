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
    private const val CONFIG = "config"

    /** Identifies the user's own Mac; set by Notchway over adb. Without it nothing is switched on automatically. */
    fun macToken(ctx: Context): String? =
        ctx.getSharedPreferences(CONFIG, Context.MODE_PRIVATE).getString("token", null)?.takeIf { it.isNotBlank() }

    fun setMacToken(ctx: Context, token: String) {
        ctx.getSharedPreferences(CONFIG, Context.MODE_PRIVATE).edit().putString("token", token.trim()).apply()
    }

    /**
     * Looks for Notchway on the Mac in the local network (Bonjour "_notchway._tcp", token in the text
     * record). Only when the user's own Mac answers is wireless debugging switched on, so Android's
     * "trust this network?" question never appears in hotels and other foreign networks.
     */
    fun switchOnWhenMacIsNear(ctx: Context, reason: String, done: () -> Unit) {
        val token = macToken(ctx)
        if (token == null) {
            log(ctx, "$reason: no Mac set up yet, nothing switched on")
            done()
            return
        }
        val nsd = ctx.getSystemService(android.net.nsd.NsdManager::class.java)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var finished = false
        lateinit var listener: android.net.nsd.NsdManager.DiscoveryListener
        fun finish(text: String?) {
            if (finished) return
            finished = true
            text?.let { log(ctx, it) }
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
            done()
        }
        listener = object : android.net.nsd.NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { finish("$reason: search failed ($errorCode)") }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onServiceLost(info: android.net.nsd.NsdServiceInfo) {}
            override fun onServiceFound(info: android.net.nsd.NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(info, object : android.net.nsd.NsdManager.ResolveListener {
                    override fun onResolveFailed(info: android.net.nsd.NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: android.net.nsd.NsdServiceInfo) {
                        val id = resolved.attributes["id"]?.let { String(it) }
                        if (id == token && !finished) {
                            handler.post {
                                if (finished) return@post
                                finished = true
                                try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
                                log(ctx, "$reason: Mac found, switching on")
                                ensureOnWithRetries(ctx, "Mac", done)
                            }
                        }
                    }
                })
            }
        }
        try {
            nsd.discoverServices("_notchway._tcp", android.net.nsd.NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            finish("$reason: search not possible (${e.message})")
            return
        }
        handler.postDelayed({ finish("$reason: Mac not found, left off") }, 20000)
    }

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
        val delays = longArrayOf(0, 2000, 5000, 8000, 12000, 16000, 20000, 25000, 30000, 40000, 50000, 60000)
        var last = isOn(ctx)
        log(ctx, "$reason: on=$last, permission=${canWrite(ctx)}")
        delays.forEachIndexed { i, delay ->
            handler.postDelayed({
                val wasOn = isOn(ctx)
                if (i == 0 && wasOn && canWrite(ctx)) {
                    // The setting can say "on" while Android's service did not start on the new network.
                    // Switching it off and on again restarts it.
                    log(ctx, "setting already on, restarting it")
                    try { Settings.Global.putInt(ctx.contentResolver, SETTING, 0) } catch (_: SecurityException) {}
                    return@postDelayed
                }
                val ok = ensureOn(ctx)
                if (!wasOn || i == delays.lastIndex) log(ctx, "${delay / 1000}s: was ${if (wasOn) "on" else "off"}, now ${if (ok) "on" else "off"}")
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
