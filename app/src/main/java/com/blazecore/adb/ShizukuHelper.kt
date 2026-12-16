package com.blazecore.adb

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.blazecore.perf.PerfMonitorService
import com.blazecore.perf.ShellRunner
import rikka.shizuku.Shizuku

/**
 * Tombol "Akses Shizuku":
 *  - Aplikasi Shizuku sudah terpasang, layanan belum jalan -> ketuk = langsung buka aplikasi Shizuku
 *  - Aplikasi Shizuku belum terpasang                      -> ketuk = Google Play Store (moe.shizuku.privileged.api),
 *                                                             jika Play Store tidak ada -> browser
 *  - Layanan jalan tapi izin belum diberikan               -> ketuk = munculkan dialog izin
 *                                                             (bila izin ditolak permanen -> buka aplikasi Shizuku)
 *  - Layanan benar-benar aktif (binder hidup + izin)       -> halaman web mengubah tombol jadi "SHIZUKU AKTIF" (pudar, mati)
 *  - Layanan berhenti                                      -> kembali ke "Aktifkan" dan bisa ditekan lagi
 *
 * Status dideteksi dari layanannya (ping binder + izin), BUKAN dari apakah aplikasi Shizuku sedang terbuka.
 */
object ShizukuHelper {
    const val PKG = "moe.shizuku.privileged.api"
    private const val PLAY_PKG = "com.android.vending"
    private const val REQ = 4417
    /** Dipasang Activity: { on -> webView.evaluateJavascript("pxShz($on)", null) } */
    var listener: ((Boolean) -> Unit)? = null
    @Volatile private var last: Boolean? = null

    /** Layanan Shizuku hidup (binder merespons). */
    fun running(): Boolean = try { Shizuku.pingBinder() } catch (e: Throwable) { false }

    /** Layanan hidup DAN aplikasi ini sudah diberi izin -> status "aktif" untuk tombol. */
    fun granted(): Boolean = running() && try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) { false }

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(PKG, 0); true
    } catch (e: Throwable) { false }

    private fun tryStart(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: Throwable) { false }

    private fun openShizukuApp(ctx: Context): Boolean {
        val launch = ctx.packageManager.getLaunchIntentForPackage(PKG) ?: return false
        return tryStart(ctx, launch)
    }

    /** Play Store dulu; kalau tidak tersedia -> halaman Play Store lewat browser. */
    private fun openStore(ctx: Context): Boolean {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PKG")).setPackage(PLAY_PKG)
        if (tryStart(ctx, market)) return true
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PKG"))
        return tryStart(ctx, web)
    }

    /** @return false bila tidak ada satu pun aplikasi yang bisa dibuka (Shizuku, Play Store, maupun browser). */
    fun onTap(ctx: Context): Boolean {
        if (granted()) return true
        if (running()) {
            val permanentlyDenied = try { Shizuku.shouldShowRequestPermissionRationale() } catch (e: Throwable) { false }
            if (!permanentlyDenied && runCatching { Shizuku.requestPermission(REQ) }.isSuccess) return true
            if (openShizukuApp(ctx)) return true      // beri izin manual lewat aplikasi Shizuku
        }
        if (installed(ctx) && openShizukuApp(ctx)) return true
        return openStore(ctx)
    }

    private val onBinder = Shizuku.OnBinderReceivedListener { changed() }
    private val onDead = Shizuku.OnBinderDeadListener { changed() }
    private val onPerm = Shizuku.OnRequestPermissionResultListener { _, _ -> changed() }

    private fun changed(force: Boolean = false) {
        val on = granted()
        if (on) PerfMonitorService.shell = ShellHub
        else if (!AdbState.ok) PerfMonitorService.shell = null
        if (force || last != on) { last = on; listener?.invoke(on) }
    }

    /** Panggil sekali (Activity onCreate). */
    fun register() {
        Shizuku.addBinderReceivedListenerSticky(onBinder)
        Shizuku.addBinderDeadListener(onDead)
        Shizuku.addRequestPermissionResultListener(onPerm)
    }
    fun unregister() {
        Shizuku.removeBinderReceivedListener(onBinder)
        Shizuku.removeBinderDeadListener(onDead)
        Shizuku.removeRequestPermissionResultListener(onPerm)
    }
    /** Cek ulang status layanan (dipanggil saat onResume dan berkala). */
    fun refresh() = changed()
    /** Paksa kirim status ke halaman web (mis. setelah halaman selesai dimuat). */
    fun push() = changed(force = true)
}

/** Shell lewat Shizuku (newProcess dipanggil via refleksi karena disembunyikan di API 13+). */
object ShizukuShell : ShellRunner {
    override fun run(cmd: String): String? {
        if (!ShizukuHelper.granted()) return null
        return try {
            val m = Shizuku::class.java.getDeclaredMethod("newProcess",
                Array<String>::class.java, Array<String>::class.java, String::class.java).apply { isAccessible = true }
            val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            p.inputStream.bufferedReader().readText().also { p.waitFor() }
        } catch (e: Throwable) { null }
    }
}

/** Pilih Shizuku bila aktif, selain itu ADB (hasil aktivasi Wireless Debugging). */
object ShellHub : ShellRunner {
    fun available() = ShizukuHelper.granted() || AdbState.ok
    override fun run(cmd: String): String? = if (ShizukuHelper.granted()) ShizukuShell.run(cmd) else AdbShell.run(cmd)
}
