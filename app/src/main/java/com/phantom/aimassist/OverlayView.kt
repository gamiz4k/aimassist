package com.phantom.aimassist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

class OverlayView(context: Context) : View(context) {
    var fov = 0f; var hx = -1f; var hy = -1f
    private val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF3B30.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF34C759.toInt(); style = Paint.Style.FILL
    }
    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        if (fov > 0f) c.drawCircle(cx, cy, fov, circle)
        if (hx >= 0f) c.drawCircle(hx, hy, 12f, dot)
    }
}
