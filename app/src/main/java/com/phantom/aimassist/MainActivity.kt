package com.phantom.aimassist

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {
    companion object { const val RQ_SZ = 100; const val RQ_PR = 200 }
    private lateinit var prefs: SharedPreferences
    private lateinit var status: TextView
    private val sz = Shizuku.OnRequestPermissionResultListener { rc, gr ->
        if (rc == RQ_SZ) {
            if (gr == PackageManager.PERMISSION_GRANTED) startProjection()
            else toast("Shizuku denied")
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        Shizuku.addRequestPermissionResultListener(sz)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        setContentView(ui())
    }

    private fun ui(): View {
        val ll = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48)
        }
        status = TextView(this).apply { text = "idle" }
        ll.addView(status)

        fun btn(t: String, f: () -> Unit) {
            ll.addView(Button(this).apply { text = t; setOnClickListener { f() } })
        }

        btn("Start") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
                toast("allow overlay, then Start"); return@btn
            }
            if (!Shizuku.pingBinder()) {
                val i = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    ?: packageManager.getLaunchIntentForPackage("com.krishna.omnishizuku")
                if (i != null) startActivity(i) else toast("start Shizuku/OmniShizuku")
                return@btn
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(RQ_SZ); return@btn
            }
            startProjection()
        }
        btn("Stop") { stopService(Intent(this, CaptureService::class.java)) }

        fun seek(label: String, key: String, min: Float, max: Float, def: Float) {
            val tv = TextView(this).apply {
                text = "$label: ${"%.2f".format(prefs.getFloat(key, def))}"
            }
            ll.addView(tv)
            val sb = SeekBar(this).apply {
                this.max = 100
                progress = (((prefs.getFloat(key, def) - min) / (max - min)) * 100)
                    .toInt().coerceIn(0, 100)
            }
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + (max - min) * p / 100f
                    prefs.edit().putFloat(key, v).apply()
                    tv.text = "$label: ${"%.2f".format(v)}"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
            ll.addView(sb)
        }
        seek("Gain", "gain", 0.03f, 0.20f, 0.06f)
        seek("FOV", "fov", 0.15f, 0.45f, 0.25f)
        seek("Trigger R", "trig", 0.01f, 0.08f, 0.03f)

        ll.addView(Switch(this).apply {
            text = "Gyro Mode (lower gain)"
            isChecked = prefs.getBoolean("gyro_mode", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("gyro_mode", v).apply() }
        })
        ll.addView(Switch(this).apply {
            text = "Triggerbot"
            isChecked = prefs.getBoolean("trigger", false)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("trigger", v).apply() }
        })
        return ScrollView(this).apply { addView(ll) }
    }

    private fun startProjection() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(mpm.createScreenCaptureIntent(), RQ_PR)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == RQ_PR && res == Activity.RESULT_OK && data != null) {
            val i = Intent(this, CaptureService::class.java).apply {
                putExtra("code", res); putExtra("data", data)
            }
            ContextCompat.startForegroundService(this, i)
            status.text = "running"
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(sz); super.onDestroy()
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
