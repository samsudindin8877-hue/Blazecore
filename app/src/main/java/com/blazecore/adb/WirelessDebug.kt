package com.blazecore.adb

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.blazecore.MainActivity

/**
 * Pintu masuk tombol "Buka Wireless Debugging". Notifikasi HANYA dimulai dari sini (tidak ada pemicu lain).
 * Urutan: izin notifikasi (Android 13+) -> mulai [WirelessPairingService] -> buka Opsi Developer.
 */
object WirelessDebug {
    const val REQ_NOTIF = 7201

    private enum class Gate { OK, NEED_PERMISSION, APP_BLOCKED, CHANNEL_BLOCKED }

    private fun gate(act: Activity): Gate {
        if (Build.VERSION.SDK_INT >= 33 &&
            act.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Gate.NEED_PERMISSION
        WirelessPairingService.ensureChannel(act)
        val nm = act.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return Gate.APP_BLOCKED
        if (nm.getNotificationChannel(WirelessPairingService.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return Gate.CHANNEL_BLOCKED
        return Gate.OK
    }

    /** Dipanggil di thread utama saat tombol ditekan. */
    fun onButton(act: MainActivity) {
        when (gate(act)) {
            Gate.OK -> launch(act)
            Gate.NEED_PERMISSION -> act.askNotificationPermission()
            Gate.APP_BLOCKED -> blocked(act, false)
            Gate.CHANNEL_BLOCKED -> blocked(act, true)
        }
    }

    /** Hasil dialog izin notifikasi. Ditolak -> arahkan ke pengaturan notifikasi (dialog tidak muncul lagi bila ditolak permanen). */
    fun onPermissionResult(act: MainActivity, granted: Boolean) {
        if (granted) onButton(act) else blocked(act, false)
    }

    private fun launch(act: Activity) {
        try {
            WirelessPairingService.begin(act)           // notifikasi muncul dari service ini
        } catch (e: Exception) {
            Toast.makeText(act, "Gagal memulai Wireless Debugging", Toast.LENGTH_LONG).show()
        }
        if (!DevOptions.open(act)) {
            Toast.makeText(act, "Ketuk Nomor build 7 kali untuk mengaktifkan Opsi Developer", Toast.LENGTH_LONG).show()
        }
    }

    private fun blocked(act: Activity, channel: Boolean) {
        Toast.makeText(act, "Aktifkan notifikasi Blaze Core agar kode pairing bisa dimasukkan, lalu tekan tombolnya lagi", Toast.LENGTH_LONG).show()
        val i = if (channel)
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, act.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, WirelessPairingService.CHANNEL)
        else
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, act.packageName)
        runCatching { act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
