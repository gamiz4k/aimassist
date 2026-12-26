package com.phantom.aimassist

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Head(val x: Float, val y: Float, val score: Float)

class Detector(context: Context) {
    private val S = 320
    private var interp: Interpreter? = null
    private var inBuf: ByteBuffer? = null
    private var outBuf: ByteBuffer? = null
    private var out = FloatArray(0)
    private var ch = 0; private var an = 0; private var chMajor = true; private var ok = false

    init {
        try {
            val bytes = context.assets.open("yolov8n-pose.tflite").use { it.readBytes() }
            val b = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            b.put(bytes); b.rewind()
            val i = Interpreter(b, Interpreter.Options().apply { setNumThreads(4) })
            val sh = i.getOutputTensor(0).shape()
            if (sh[1] == 56) { ch = sh[1]; an = sh[2]; chMajor = true }
            else { an = sh[1]; ch = sh[2]; chMajor = false }
            out = FloatArray(ch * an)
            outBuf = ByteBuffer.allocateDirect(out.size * 4).order(ByteOrder.nativeOrder())
            inBuf = ByteBuffer.allocateDirect(S * S * 3 * 4).order(ByteOrder.nativeOrder())
            interp = i; ok = true
        } catch (t: Throwable) { Log.e("Detector", "init", t) }
    }

    fun detect(bmp: Bitmap): List<Head> {
        if (!ok) return emptyList()
        val i = interp ?: return emptyList()
        val px = IntArray(S * S)
        bmp.getPixels(px, 0, S, 0, 0, S, S)
        val fb = inBuf!!.asFloatBuffer(); fb.rewind()
        var k = 0
        for (y in 0 until S) for (x in 0 until S) {
            val p = px[k++]
            fb.put(((p shr 16) and 0xFF) / 255f)
            fb.put(((p shr 8) and 0xFF) / 255f)
            fb.put((p and 0xFF) / 255f)
        }
        fb.rewind()
        val ob = outBuf!!; val ofb = ob.asFloatBuffer(); ofb.rewind()
        try { i.run(inBuf, ob) } catch (t: Throwable) { Log.e("Detector","run",t); return emptyList() }
        ofb.position(0); ofb.get(out)
        fun v(c: Int, a: Int) = if (chMajor) out[c * an + a] else out[a * ch + c]

        val list = ArrayList<Head>()
        for (a in 0 until an) {
            val conf = v(4, a); if (conf < 0.30f) continue
            val cx = v(0, a); val cy = v(1, a); val w = v(2, a); val h = v(3, a)
            var sx = 0f; var sy = 0f; var sw = 0f
            for (n in 0..4) {
                val base = 5 + n * 3
                val ks = v(base + 2, a)
                if (ks > 0.35f) { sx += v(base, a) * ks; sy += v(base + 1, a) * ks; sw += ks }
            }
            val hx = if (sw > 0.5f) sx / sw else cx
            val hy = if (sw > 0.5f) sy / sw else cy - 0.42f * h
            list.add(Head(hx, hy, conf))
        }
        return list
    }
}
