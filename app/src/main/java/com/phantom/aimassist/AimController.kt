package com.phantom.aimassist

import android.content.SharedPreferences
import kotlin.math.sqrt
import kotlin.random.Random

class AimController(private val prefs: SharedPreferences) {
    private var down = false
    private var px = 0f; private var py = 0f
    private var lastTarget = 0L; private var lastShot = 0L

    fun onFrame(heads: List<Head>, w: Int, h: Int, now: Long) {
        if (!AssistState.enabled) {
            if (down) { ShizukuInput.up(); down = false }
            return
        }
        val cx = w / 2f; val cy = h / 2f
        val short = minOf(w, h).toFloat()
        val fovR = short * prefs.getFloat("fov", 0.30f)
        val gyro = prefs.getBoolean("gyro_mode", true)
        val baseGain = prefs.getFloat("gain", 0.08f)
        val gain = if (gyro) baseGain * 0.6f else baseGain
        val trigR = short * prefs.getFloat("trig", 0.03f)
        val triggerOn = prefs.getBoolean("trigger", false)

        var best: Head? = null; var bestD = Float.MAX_VALUE
        for (hd in heads) {
            val dx = hd.x - cx; val dy = hd.y - cy
            val d = sqrt(dx * dx + dy * dy)
            if (d <= fovR && d < bestD) { bestD = d; best = hd }
        }
        if (best == null) {
            if (down && now - lastTarget > 120) { ShizukuInput.up(); down = false }
            return
        }
        lastTarget = now
        val dx = best.x - cx; val dy = best.y - cy

        if (triggerOn && bestD <= trigR && now - lastShot > 220) {
            ShizukuInput.tap(
                prefs.getFloat("fire_x", 0.90f) * w,
                prefs.getFloat("fire_y", 0.80f) * h
            )
            lastShot = now
        }

        if (!down) {
            down = true
            px = prefs.getFloat("anchor_x", 0.72f) * w
            py = prefs.getFloat("anchor_y", 0.50f) * h
            ShizukuInput.down(px, py)
        }

        px += dx * gain + (Random.nextFloat() - 0.5f) * 1.5f
        py += dy * gain + (Random.nextFloat() - 0.5f) * 1.5f

        if (px < w * 0.30f || px > w * 0.97f || py < h * 0.10f || py > h * 0.90f) {
            ShizukuInput.up(); down = false; return
        }
        ShizukuInput.move(px, py)
    }
}
