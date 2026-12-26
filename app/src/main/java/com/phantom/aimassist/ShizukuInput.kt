package com.phantom.aimassist

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.UserServiceArgs

object ShizukuInput {
    @Volatile private var messenger: Messenger? = null

    fun bind(ctx: Context) {
        if (messenger != null) return
        try {
            val args = UserServiceArgs(ComponentName(ctx.packageName, InputUserService::class.java.name))
                .daemon(false).processNameSuffix("input").debuggable(false).version(1)
            Shizuku.bindUserService(args, object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    messenger = Messenger(binder); Log.i("ShizukuInput", "bound")
                }
                override fun onServiceDisconnected(name: ComponentName?) { messenger = null }
            })
        } catch (t: Throwable) { Log.e("ShizukuInput", "bind", t) }
    }

    private fun send(what: Int, x: Float = 0f, y: Float = 0f) {
        val m = messenger ?: return
        val msg = Message.obtain().apply {
            this.what = what
            data = Bundle().apply { putFloat("x", x); putFloat("y", y) }
        }
        try { m.send(msg) } catch (t: Throwable) { Log.e("ShizukuInput", "send", t) }
    }
    fun down(x: Float, y: Float) = send(1, x, y)
    fun move(x: Float, y: Float) = send(2, x, y)
    fun up() = send(3)
    fun tap(x: Float, y: Float) = send(4, x, y)
}
