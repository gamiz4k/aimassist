package com.phantom.aimassist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class ToggleOverlay(context: Context) : View(context) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC000000.toInt(); style = Paint.Style.FILL
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0A84FF.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 40f; textAlign = Paint.Align.CENTER
    }
    init {
        setOnClickListener {
            AssistState.enabled = !AssistState.enabled
            invalidate()
        }
    }
    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(width, height) / 2f - 4f
        c.drawCircle(cx, cy, r, bg)
        c.drawCircle(cx, cy, r, ring)
        c.drawText(if (AssistState.enabled) "A" else "x", cx, cy + 14f, txt)
    }
}
