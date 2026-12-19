package com.blazecore.adb

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.blazecore.perf.PlayTime
import org.json.JSONObject

/**
 * Gerbang akses X-Labs (menggantikan sistem LV lama).
 * X-Labs terbuka HANYA bila dua syarat terpenuhi bersamaan:
 *   1) Wireless Debugging tersambung (koneksi ADB hasil pairing di aplikasi), dan
 *   2) Shizuku berjalan DAN aplikasi ini sudah diberi izin Shizuku.
 * Izin Android lain (Tampil di atas aplikasi lain, Akses Penggunaan) TIDAK dianggap otomatis ikut diberikan:
 * keduanya dilaporkan terpisah dan diperiksa oleh fitur yang membutuhkannya.
 */
object XLabsAccess {
    fun wireless(): Boolean = WirelessAdb.isConnected()
    fun shizuku(): Boolean = ShizukuHelper.granted()
    fun unlocked(): Boolean = wireless() && shizuku()

    fun json(ctx: Context): String = JSONObject()
        .put("wireless", wireless())
        .put("shizuku", shizuku())
        .put("shizukuRunning", ShizukuHelper.running())
        .put("usage", runCatching { PlayTime.hasAccess(ctx) }.getOrDefault(false))
        .put("overlay", runCatching { Settings.canDrawOverlays(ctx) }.getOrDefault(false))
        .put("sdk", Build.VERSION.SDK_INT)
        .put("open", unlocked())
        .toString()

    /**
     * Detak koneksi: soket Wireless Debugging bisa mati tanpa kabar (Wi-Fi ganti, layar kunci, Wireless Debugging dimatikan).
     * Satu perintah `echo` membuktikannya; [WirelessAdb.shell] otomatis melepas koneksi yang mati.
     * Memblokir: panggil dari thread latar.
     */
    fun heartbeat() {
        if (!WirelessAdb.isConnected()) return
        if (WirelessAdb.shell("echo 1") != null) return
        if (WirelessState.value == "ok") WirelessState.set("idle")
        // ADB TCP/IP (bila ada) tetap dihitung untuk status "Penuh/Terbatas", tetapi bukan syarat X-Labs
        AdbState.set(AdbTcp.shell("echo 1") != null)
    }
}
