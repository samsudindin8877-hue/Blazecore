package com.blazecore.adb

import android.content.Context
import androidx.annotation.RequiresApi
import java.net.ConnectException
import java.net.SocketTimeoutException

/** Pairing + koneksi ADB nyata lewat Wireless Debugging. Semua fungsi memblokir: panggil dari thread latar. */
object WirelessAdb {
    enum class PairResult { OK, REJECTED, UNREACHABLE }

    @Volatile private var mgr: PxAdbManager? = null

    fun isConnected(): Boolean {
        val m = mgr ?: return false
        return try { m.isConnected() } catch (e: Throwable) { false }
    }

    /** Menyiapkan kunci RSA lebih awal (pembuatan pertama ~1 dtk) supaya pairing tidak menunggu. */
    fun warmUp(ctx: Context) { runCatching { PxAdbManager.get(ctx) } }

    /**
     * Pairing dengan kode 6 digit ke layanan pairing yang sedang tampil di layar Wireless debugging.
     * Mencoba setiap host berurutan (127.0.0.1 lebih dulu).
     */
    @RequiresApi(30)
    fun pair(ctx: Context, hosts: List<String>, port: Int, code: String): PairResult {
        val m = try { PxAdbManager.get(ctx) } catch (e: Throwable) { return PairResult.REJECTED }
        var result = PairResult.UNREACHABLE
        for (h in hosts) {
            try {
                if (m.pair(h, port, code)) return PairResult.OK
                result = PairResult.REJECTED                        // server menjawab tetapi menolak
            } catch (e: ConnectException) {
            } catch (e: SocketTimeoutException) {
            } catch (e: Throwable) { result = PairResult.REJECTED }
        }
        return result
    }

    /**
     * Menyambung ke layanan koneksi Wireless Debugging (ditemukan lewat mDNS) lalu membuktikan koneksi hidup
     * dengan menjalankan `echo`. Mencoba 3x. null bila gagal. Hasil BELUM dipasang: lihat [attach].
     */
    fun connect(ctx: Context): PxAdbManager? {
        val m = try { PxAdbManager.get(ctx) } catch (e: Throwable) { return null }
        repeat(3) { i ->
            val ok = try { m.autoConnect(ctx.applicationContext, 6_000) } catch (e: Throwable) { false }
            if (ok && verify(m)) return m
            if (i < 2) runCatching { Thread.sleep(1_500) }
        }
        return null
    }

    private fun verify(m: PxAdbManager): Boolean = try {
        m.openStream("shell:echo blaze").use { it.openInputStream().bufferedReader().readText() }.trim() == "blaze"
    } catch (e: Throwable) { false }

    /** Jadikan [m] koneksi aktif (dipakai [shell] / AdbShell). */
    fun attach(m: PxAdbManager) { mgr = m }

    /** Tutup koneksi [m] dan lepaskan bila itu yang aktif. */
    fun discard(m: PxAdbManager) {
        if (mgr === m) mgr = null
        runCatching { (m as? java.io.Closeable)?.close() }
    }

    /** Output perintah, atau null bila tidak tersambung / gagal (koneksi lalu dilepas). */
    fun shell(cmd: String): String? {
        val m = mgr ?: return null
        return try {
            if (!m.isConnected()) { discard(m); null }
            else m.openStream("shell:$cmd").use { it.openInputStream().bufferedReader().readText() }
        } catch (e: Throwable) { discard(m); null }
    }

    // ---- Sambung ulang otomatis (tanpa kode baru) ----
    private const val PREF = "wadb"
    @Volatile private var reconnecting = false
    @Volatile private var lastTry = 0L

    /** Tandai bahwa pairing + koneksi pernah berhasil (kunci sudah dikenali Android), jadi sambung ulang otomatis masuk akal. */
    fun markPaired(ctx: Context) { ctx.applicationContext.getSharedPreferences(PREF, 0).edit().putBoolean("paired", true).apply() }
    fun wasPaired(ctx: Context): Boolean = ctx.applicationContext.getSharedPreferences(PREF, 0).getBoolean("paired", false)

    /** Wireless Debugging sedang dinyalakan di Opsi Developer (Android 11+). */
    fun systemEnabled(ctx: Context): Boolean = try {
        android.provider.Settings.Global.getInt(ctx.contentResolver, "adb_wifi_enabled", 0) == 1
    } catch (e: Throwable) { false }

    /**
     * Satu percobaan sambung ulang ke layanan Wireless Debugging yang sudah dipasangkan (mDNS). Memblokir: thread latar.
     * Dibatasi satu percobaan berjalan dan jeda 10 dtk antar percobaan. @return true bila tersambung.
     */
    fun reconnectOnce(ctx: Context): Boolean {
        if (isConnected() || reconnecting) return isConnected()
        if (android.os.SystemClock.elapsedRealtime() - lastTry < 10_000L) return false
        reconnecting = true; lastTry = android.os.SystemClock.elapsedRealtime()
        return try {
            val m = try { PxAdbManager.get(ctx) } catch (e: Throwable) { return false }
            val ok = try { m.autoConnect(ctx.applicationContext, 4_000) } catch (e: Throwable) { false }
            if (ok && verify(m)) { attach(m); true } else { false }
        } finally { reconnecting = false }
    }
}
