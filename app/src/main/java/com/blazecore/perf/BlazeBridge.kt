package com.blazecore.perf

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.blazecore.adb.AdbState
import com.blazecore.adb.ShellHub
import com.blazecore.adb.ShizukuHelper
import com.blazecore.adb.WirelessAdb
import com.blazecore.adb.WirelessDebug
import com.blazecore.adb.WirelessState
import com.blazecore.adb.XLabsAccess
import com.blazecore.MainActivity
import com.blazecore.logo.LogoStyle
import org.json.JSONObject
import kotlin.concurrent.thread

/** Jembatan halaman web <-> Android. Terpasang sebagai window.BlazeCore. */
class BlazeBridge(private val ctx: Context) {
    companion object {
        /** true bila pengguna mematikan animasi sistem ("Hapus animasi" / skala animasi 0x). */
        private const val PREFS = "blaze_settings"
        /** Pengaturan > Intro pembuka. Bawaan: nyala. */
        fun introEnabled(ctx: Context): Boolean =
            ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("intro", true)

        fun isMotionReduced(ctx: Context): Boolean = try {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) { false }
    }

    @JavascriptInterface fun reduceMotion(): Boolean = isMotionReduced(ctx)

    /** Toggle Intro pembuka di Pengaturan: true = intro diputar saat aplikasi dibuka. */
    @JavascriptInterface fun introOn(): Boolean = introEnabled(ctx)
    @JavascriptInterface fun setIntro(on: Boolean) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("intro", on).apply()
    }

    /** true bila logo native yang menampilkan layar pembuka; halaman web lalu menyembunyikan splash logo miliknya. */
    @JavascriptInterface fun nativeSplash(): Boolean = (ctx as? MainActivity)?.hasNativeSplash() == true

    /** Warna efektif logo dari halaman web (tema + Pengaturan > Warna Logo), dipakai logo native pada pembukaan berikutnya. */
    @JavascriptInterface fun logoColors(sym: String, tag: String, name: String, tagAlpha: Int) =
        LogoStyle.save(ctx, sym, tag, name, tagAlpha)

    private val ui = Handler(Looper.getMainLooper())
    private fun toast(s: String) = ui.post { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }

    /** Halaman Profil: {user,id,code,pid,uid}. ID tersimpan permanen (acak per pemasangan); pid/uid dibaca langsung dari Android. */
    @JavascriptInterface fun identity(): String = Identity.json(ctx)

    @JavascriptInterface fun adbStatus(): String = if (AdbState.ok) "ok" else "limited"
    /** Status proses Wireless Debugging: idle, wait, pairing, connecting, ok, fail, cancel. */
    @JavascriptInterface fun wlState(): String = WirelessState.value
    /** Status akses X-Labs (JSON): wireless, shizuku, shizukuRunning, usage, overlay, sdk, open. open = Wireless Debugging ATAU Shizuku tersambung (LV 2). */
    @JavascriptInterface fun xlabsState(): String = XLabsAccess.json(ctx)
    @JavascriptInterface fun playMinutes(pkgs: String): Int = PlayTime.minutes(ctx, pkgs.split(",").map { it.trim() })
    @JavascriptInterface fun lastPlayed(pkgs: String): String = PlayTime.lastUsed(ctx, pkgs.split(",").map { it.trim() }).toString()
    @JavascriptInterface fun gameInfo(pkgs: String): String = GameInfo.json(ctx, pkgs.split(",").map { it.trim() })
    @JavascriptInterface fun stats(): String = Stats.json(ctx)
    /** App Selector: aplikasi launcher yang terpasang (JSON, tanpa ikon). */
    @JavascriptInterface fun installedApps(): String = AppCatalog.json(ctx)
    @JavascriptInterface fun refreshApps(): String = AppCatalog.json(ctx, true)
    @JavascriptInterface fun appIcon(pkg: String): String = AppCatalog.icon(ctx, pkg)
    @JavascriptInterface fun stillInstalled(pkgs: String): String = AppCatalog.stillInstalled(ctx, pkgs.split(",").map { it.trim() })
    @JavascriptInterface fun shizukuActive(): Boolean = ShizukuHelper.granted()
    /** DPI aktif sekarang (ringan, tanpa shell). Nilai lengkap lewat displayRead(). */
    @JavascriptInterface fun density(): Int = ctx.resources.displayMetrics.densityDpi
    /** Smart DPI Custom: baca resolusi + DPI nyata (asli HP dan aktif). Hasil dikirim ke window.pxDisp(json). */
    @JavascriptInterface fun displayRead() = DisplayCtl.readAsync(ctx)
    /** Smart DPI Custom: {w,h,dpi,reset}. w/h/dpi 0 = tidak diubah (h 0 = otomatis). Hasil ke window.pxDisp(json). */
    @JavascriptInterface fun displayApply(json: String) {
        val j = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
        DisplayCtl.apply(ctx, j.optInt("w", 0), j.optInt("h", 0), j.optInt("dpi", 0), j.optBoolean("reset"))
    }
    /** Izin Android nyata: Akses Penggunaan + Tampil di atas aplikasi lain (tidak otomatis diberikan oleh Shizuku). */
    @JavascriptInterface fun perms(): String = JSONObject()
        .put("usage", PlayTime.hasAccess(ctx))
        .put("overlay", Settings.canDrawOverlays(ctx)).toString()

    @JavascriptInterface
    fun apply(id: String, json: String) {
        val j = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
        // Fitur X-Labs hanya jalan bila Wireless Debugging + Shizuku tersambung (mematikan fitur selalu boleh)
        if (id in XLABS && on(j) && !XLabsAccess.unlocked()) {
            Feature.report(id, false, "Butuh LV 2: sambungkan Shizuku atau Wireless Debugging dulu"); return
        }
        when (id) {
            "gp" -> GoPhone.apply(ctx, on(j), j.optJSONObject("cfg"))
            "cc" -> if (on(j)) CacheCleaner.run()
            // Belum punya implementasi native di build ini: jujur ke pengguna, jangan pura-pura aktif
            "sens", "acc", "sf", "an" -> if (on(j)) Feature.report(id, false, "Fitur ini belum tersedia di versi aplikasi ini")
            "rg" -> monitor(j)
            "tcp_connect" -> thread {
                val port = j.optInt("port", 5555)
                val ok = port in 1..65535 && com.blazecore.adb.AdbTcp.connect(ctx.applicationContext, port)
                if (ok) PerfMonitorService.shell = ShellHub
                AdbState.set(ok || WirelessAdb.isConnected())   // jangan menurunkan status bila Wireless Debugging masih tersambung
                toast(if (ok) "ADB TCP/IP tersambung" else "Gagal tersambung. Pastikan port TCP/IP aktif dan izin USB debugging disetujui")
            }
            // Tombol Wireless Debugging: notifikasi native + pairing nyata (satu-satunya pemicu notifikasi itu)
            "wl_start" -> ui.post { (ctx as? MainActivity)?.let { WirelessDebug.onButton(it) } }
            "overlay_perm" -> ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "usage_perm" -> ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "game_launch" -> {
                val li = runCatching { ctx.packageManager.getLaunchIntentForPackage(j.optString("pkg")) }.getOrNull()
                if (li == null) toast("Aplikasi tidak ditemukan / belum terpasang")
                else if (runCatching { ctx.startActivity(li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) toast("Gagal membuka aplikasi")
            }
            "orient" -> ui.post {
                // Game Space = landscape; setelah ditutup kembali mengikuti rotasi/ukuran layar perangkat (tidak dikunci portrait)
                (ctx as? Activity)?.requestedOrientation = if (j.optBoolean("land")) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                                           else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                // Game Space terbuka = immersive fullscreen; ditutup = status bar & navigation bar dipulihkan
                (ctx as? com.blazecore.MainActivity)?.setGameImmersive(j.optBoolean("land"))
            }
            "shz_open" -> ui.post { if (!ShizukuHelper.onTap(ctx)) toast("Tidak bisa membuka Shizuku, Play Store, atau browser") }
        }
    }

    private val XLABS = setOf("gp", "cc", "sens", "acc", "sf", "an", "rg", "dpi")
    private fun on(j: JSONObject) = j.optBoolean("on", false)

    private fun monitor(j: JSONObject) {
        if (!j.optBoolean("on")) {
            if (PerfMonitorService.running) ctx.startService(Intent(ctx, PerfMonitorService::class.java).setAction(PerfMonitorService.ACTION_STOP)); return
        }
        if (!Settings.canDrawOverlays(ctx)) {
            Feature.report("rg", false, "Izinkan \"Tampil di atas aplikasi lain\" lalu nyalakan Pemantauan ROG lagi")
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
        }
        ContextCompat.startForegroundService(ctx, Intent(ctx, PerfMonitorService::class.java)
            .setAction(PerfMonitorService.ACTION_START).putExtra(PerfMonitorService.EXTRA_JSON, j.toString()))
    }
}
