package com.blazecore.adb

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.blazecore.perf.ShellRunner

/** APK sementara: klien ADB belum disertakan. Versi lengkap ada di folder adb_nanti/. */
object AdbShell : ShellRunner { override fun run(cmd: String): String? = null }

object DevOptions {
    fun open(ctx: Context) {
        val on = Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val i = if (on) Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) else Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
