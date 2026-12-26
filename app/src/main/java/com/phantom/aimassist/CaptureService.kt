package com.phantom.aimassist

import android.app.*
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import kotlin.math.min

class CaptureService : Service() {
    private lateinit var mpm: MediaProjectionManager
    private lateinit var prefs: SharedPreferences
    private var proj: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private lateinit var det: Detector
    private lateinit var aim: AimController
    private var th: HandlerThread? = null
    private var wh: Handler? = null
    private val main = Handler(Looper.getMainLooper())
    private var ov: OverlayView? = null
    private var toggle: ToggleOverlay? = null
    private var w = 0; private var h = 0; private var cw = 0; private var ch = 0

    override fun onCreate() {
        super.onCreate()
        mpm = getSystemService(MediaProjectionManager::class.java)
        prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        det = Detector(this); aim = AimController(prefs)
        th = HandlerThread("det").also { it.start() }
        wh = Handler(th!!.looper)
        ShizukuInput.bind(this)
        addOverlay()
        addToggle()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        @Suppress("DEPRECATION") val data: Intent? = intent?.getParcelableExtra("data")
        val code = intent?.getIntExtra("code", -1) ?: -1
        if (data == null || code == -1) { stopSelf(); return START_NOT_STICKY }
        proj?.stop()
        proj = mpm.getMediaProjection(code, data)
        proj?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, main)
        val sz = displaySize(); w = sz.first; h = sz.second
        rebuild()
        return START_STICKY
    }

    private fun displaySize(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        val b = wm.currentWindowMetrics.bounds
        return Pair(b.width(), b.height())
    }

    private fun notif(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("aim") == null) {
            nm.createNotificationChannel(NotificationChannel("aim", "AimAssist", NotificationManager.IMPORTANCE_LOW))
        }
        return NotificationCompat.Builder(this, "aim")
            .setContentTitle("AimAssist").setContentText("running")
            .setSmallIcon(android.R.drawable.ic_menu_camera).build()
    }

    private fun rebuild() {
        val p = proj ?: return
        val sz = displaySize(); w = sz.first; h = sz.second
        if (w == 0 || h == 0) return
        reader?.setOnImageAvailableListener(null, null); reader?.close(); vd?.release()
        val scale = maxOf(1, (maxOf(w, h) + 799) / 800)
        cw = w / scale; ch = h / scale
        val r = ImageReader.newInstance(cw, ch, PixelFormat.RGBA_8888, 2)
        reader = r
        vd = p.createVirtualDisplay("aim", cw, ch, resources.displayMetrics.densityDpi,
            r.surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null)
        r.setOnImageAvailableListener({ ir -> onImage(ir) }, wh)
    }

    private fun onImage(ir: ImageReader) {
        val img = ir.acquireLatestImage() ?: return
        var full: Bitmap? = null; var cap: Bitmap? = null; var crop: Bitmap? = null; var inp: Bitmap? = null
        try {
            val pl = img.planes[0]
            val iw = img.width; val ih = img.height
            val rs = pl.rowStride; val ps = pl.pixelStride
            val pad = rs - ps * iw
            val bw = iw + pad / ps
            full = Bitmap.createBitmap(bw, ih, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(pl.buffer)
            cap = if (bw != iw) Bitmap.createBitmap(full, 0, 0, iw, ih) else full

            val short = min(w, h).toFloat()
            val fovR = short * prefs.getFloat("fov", 0.30f)
            val cropScreen = fovR * 2f
            val sc = cw.toFloat() / w.toFloat()
            var cc = (cropScreen * sc).toInt(); cc = cc.coerceIn(64, min(cw, ch))
            val l = (cw - cc) / 2; val t = (ch - cc) / 2
            crop = Bitmap.createBitmap(cap, l, t, cc, cc)
            inp = Bitmap.createScaledBitmap(crop, 320, 320, true)

            val hm = det.detect(inp)
            val k = cropScreen / 320f
            val cx = w / 2f; val cy = h / 2f
            val heads = hm.map { Head(cx + (it.x - 160f) * k, cy + (it.y - 160f) * k, it.score) }

            main.post {
                var near: Head? = null; var bd = Float.MAX_VALUE
                for (hh in heads) {
                    val d = (hh.x - cx) * (hh.x - cx) + (hh.y - cy) * (hh.y - cy)
                    if (d < bd) { bd = d; near = hh }
                }
                ov?.let { o ->
                    o.fov = fovR
                    o.hx = near?.x ?: -1f
                    o.hy = near?.y ?: -1f
                    o.invalidate()
                }
                aim.onFrame(heads, w, h, SystemClock.uptimeMillis())
            }
        } catch (t: Throwable) { Log.e("Capture", "frame", t) }
        finally {
            runCatching { img.close() }
            if (cap !== full) cap?.recycle()
            full?.recycle(); crop?.recycle(); inp?.recycle()
        }
    }

    private fun addOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        val wm = getSystemService(WindowManager::class.java)
        val o = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSPARENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        wm.addView(o, lp); ov = o
    }

    private fun addToggle() {
        if (!Settings.canDrawOverlays(this)) return
        val wm = getSystemService(WindowManager::class.java)
        val t = ToggleOverlay(this)
        val size = (64 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSPARENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 220 }
        wm.addView(t, lp); toggle = t
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        reader?.close(); vd?.release()
        ov?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        toggle?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        proj?.stop(); th?.quitSafely()
        super.onDestroy()
    }
    override fun onBind(i: Intent?): IBinder? = null
}
