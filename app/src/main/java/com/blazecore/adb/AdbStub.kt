package com.blazecore.adb

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.blazecore.perf.ShellRunner

/** Shell lewat ADB: Wireless Debugging (pairing di aplikasi) bila tersambung, selain itu ADB TCP/IP. */
object AdbShell : ShellRunner { override fun run(cmd: String): String? = WirelessAdb.shell(cmd) ?: AdbTcp.shell(cmd) }

object DevOptions {
    /** Membuka Opsi Developer (baris Wireless debugging disorot). @return false bila Opsi Developer belum aktif (dibuka Tentang ponsel). */
    fun open(ctx: Context): Boolean {
        val on = Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val i = if (on) Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                else Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return on
    }
}
