package com.phantom.aimassist

import android.app.Service
import android.content.Intent
import android.os.*
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import java.lang.reflect.Method

class InputUserService : Service() {
    private var im: Any? = null
    private var inject: Method? = null
    private var execMode = false
    private var down = false
    private var t0 = 0L
    private var px = 0f; private var py = 0f

    private val handler = Handler(Looper.getMainLooper()) { msg ->
        val x = msg.data.getFloat("x"); val y = msg.data.getFloat("y")
        when (msg.what) {
            1 -> doDown(x, y); 2 -> doMove(x, y); 3 -> doUp(); 4 -> doTap(x, y)
        }
        true
    }
    private val messenger = Messenger(handler)

    override fun onBind(i: Intent?): IBinder = messenger.binder
    override fun onCreate() { super.onCreate(); init() }

    private fun init() {
        try {
            val sm = Class.forName("android.os.ServiceManager")
            val b = sm.getMethod("getService", String::class.java).invoke(null, "input") as IBinder
            val st = Class.forName("android.hardware.input.IInputManager\$Stub")
            im = st.getMethod("asInterface", IBinder::class.java).invoke(null, b)
            inject = im!!.javaClass.methods.firstOrNull {
                it.name == "injectInputEvent" && it.parameterTypes.size == 2
            }
            if (inject == null) execMode = true
            Log.i("InputSvc", "reflect=${inject != null} exec=$execMode")
        } catch (t: Throwable) { Log.e("InputSvc", "init", t); execMode = true }
    }

    private fun ex(cmd: String) = try { Runtime.getRuntime().exec(cmd).waitFor() } catch (_: Throwable) {}

    private fun injectEvent(ev: MotionEvent) {
        try { inject?.invoke(im, ev, 0) } catch (t: Throwable) { Log.e("InputSvc","inj",t) }
        ev.recycle()
    }

    private fun ev(t: Long, a: Int, x: Float, y: Float): MotionEvent {
        val e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        return e
    }

    private fun doDown(x: Float, y: Float) {
        t0 = SystemClock.uptimeMillis(); down = true; px = x; py = y
        if (execMode) ex("input motionevent DOWN ${x.toInt()} ${y.toInt()}")
        else injectEvent(ev(t0, MotionEvent.ACTION_DOWN, x, y))
    }
    private fun doMove(x: Float, y: Float) {
        if (!down) return
        px = x; py = y
        if (execMode) ex("input motionevent MOVE ${x.toInt()} ${y.toInt()}")
        else injectEvent(ev(t0, MotionEvent.ACTION_MOVE, x, y))
    }
    private fun doUp() {
        if (!down) return
        down = false
        if (execMode) ex("input motionevent UP ${px.toInt()} ${py.toInt()}")
        else injectEvent(ev(t0, MotionEvent.ACTION_UP, px, py))
    }
    private fun doTap(x: Float, y: Float) {
        if (execMode) { ex("input tap ${x.toInt()} ${y.toInt()}"); return }
        if (!down) {
            val t = SystemClock.uptimeMillis()
            injectEvent(ev(t, MotionEvent.ACTION_DOWN, x, y))
            handler.postDelayed({ injectEvent(ev(t, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y)) }, 40)
        } else {
            val pd = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            injectEvent(multi(pd, SystemClock.uptimeMillis(), px, py, x, y))
            handler.postDelayed({
                if (down) {
                    val pu = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                    injectEvent(multi(pu, SystemClock.uptimeMillis(), px, py, x, y))
                }
            }, 40)
        }
    }
    private fun multi(action: Int, t: Long, x0: Float, y0: Float, x1: Float, y1: Float): MotionEvent {
        val props = arrayOf(
            MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply { x = x0; y = y0; pressure = 1f; size = 1f },
            MotionEvent.PointerCoords().apply { x = x1; y = y1; pressure = 1f; size = 1f }
        )
        return MotionEvent.obtain(t0, t, action, 2, props, coords, 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_TOUCHSCREEN, 0)
    }
}
