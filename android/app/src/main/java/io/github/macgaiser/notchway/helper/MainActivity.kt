package io.github.macgaiser.notchway.helper

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var setup: TextView
    private lateinit var copy: Button
    private lateinit var enable: Button

    private val grantCommand =
        "adb shell pm grant io.github.macgaiser.notchway.helper android.permission.WRITE_SECURE_SETTINGS"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        status = findViewById(R.id.status)
        log = findViewById(R.id.log)
        setup = findViewById(R.id.setup)
        copy = findViewById(R.id.copy)
        enable = findViewById(R.id.enable)
        copy.setOnClickListener {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("adb", grantCommand))
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
        }
        enable.setOnClickListener {
            Wireless.ensureOn(this)
            refresh()
        }
        Wireless.watchWifi(this)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        log.text = (if (Wireless.macToken(this) == null) getString(R.string.no_mac) + "\n\n" else "") + Wireless.history(this).ifBlank { getString(R.string.log_empty) }
        val allowed = Wireless.canWrite(this)
        setup.text = getString(R.string.setup, grantCommand)
        setup.visibility = if (allowed) android.view.View.GONE else android.view.View.VISIBLE
        copy.visibility = setup.visibility
        enable.isEnabled = allowed
        status.setText(
            when {
                !allowed -> R.string.status_no_permission
                Wireless.isOn(this) -> R.string.status_on
                else -> R.string.status_off
            }
        )
    }
}
