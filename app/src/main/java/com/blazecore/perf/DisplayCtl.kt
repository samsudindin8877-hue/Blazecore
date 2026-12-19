package com.blazecore.perf

import android.content.Context
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import com.blazecore.adb.ShellHub
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Smart DPI Custom: baca dan terapkan resolusi (`wm size`) dan DPI (`wm density`) NYATA.
 *
 * - Membaca: `wm size` / `wm density` (Physical = bawaan HP, Override = yang sedang dipakai). Bila `wm` tidak bisa dibaca,
 *   dipakai DisplayMetrics + Settings "forced" + Display.Mode + getprop, dan nilai asli yang pernah terbaca disimpan.
 * - Menerapkan: hanya lewat ShellHub (Shizuku / ADB TCP/IP). Tanpa akses itu Android menolak perubahan, jadi hasilnya GAGAL
 *   dengan pesan jelas (tidak ada simulasi).
 * - Setelah menerapkan, nilai dibaca ulang dari sistem dan dicocokkan; hanya yang cocok dilaporkan berhasil.
 * - Lebar/tinggi dan DPI adalah dua perintah terpisah (`wm size` vs `wm density`), tidak pernah tertukar.
 */
object DisplayCtl {
    private const val PREF = "display_cfg"
    const val W_MIN = 720; const val W_MAX = 2000
    const val D_MIN = 199; const val D_MAX = 900
    const val H_MIN = 640; const val H_MAX = 4800

    /** Dipasang MainActivity: kirim JSON hasil ke halaman web (window.pxDisp). */
    @Volatile var listener: ((String) -> Unit)? = null
    @Volatile private var busy = false

    private val SIZE = Regex("(\\d{3,5})\\s*x\\s*(\\d{3,5})")
    private val NUM = Regex("(\\d{2,4})")

    /** Perintah BACA: lewat ShellHub bila ada, selain itu proses biasa (wm/getprop sering bisa dibaca tanpa izin khusus). */
    private fun sh(cmd: String): String? {
        if (ShellHub.available()) {
            val r = ShellHub.run(cmd)
            if (!r.isNullOrBlank()) return r
        }
        return try {
            val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
            p.inputStream.bufferedReader().readText().also { p.waitFor() }
        } catch (e: Throwable) { null }
    }

    private fun pickSize(out: String?, label: String): Pair<Int, Int>? {
        val line = out?.lineSequence()?.firstOrNull { it.contains(label, true) } ?: return null
        val m = SIZE.find(line) ?: return null
        return m.groupValues[1].toInt() to m.groupValues[2].toInt()
    }

    private fun pickNum(out: String?, label: String): Int? {
        val line = out?.lineSequence()?.firstOrNull { it.contains(label, true) } ?: return null
        return NUM.find(line.substringAfter(':', line))?.groupValues?.get(1)?.toIntOrNull()
    }

    @Suppress("DEPRECATION")
    private fun realMetrics(ctx: Context): DisplayMetrics {
        val dm = DisplayMetrics()
        try {
            val d = (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
            d.getRealMetrics(dm)
        } catch (e: Throwable) {
            val r = ctx.resources.displayMetrics
            dm.widthPixels = r.widthPixels; dm.heightPixels = r.heightPixels; dm.densityDpi = r.densityDpi
        }
        return dm
    }

    private fun modeSize(ctx: Context): Pair<Int, Int>? = try {
        val d = (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
        val m = d.mode
        minOf(m.physicalWidth, m.physicalHeight) to maxOf(m.physicalWidth, m.physicalHeight)
    } catch (e: Throwable) { null }

    private fun forced(ctx: Context, size: Boolean): Boolean = try {
        val v = if (size) Settings.Global.getString(ctx.contentResolver, "display_size_forced")
                else Settings.Secure.getString(ctx.contentResolver, "display_density_forced")
        !v.isNullOrBlank()
    } catch (e: Throwable) { false }

    /** Kondisi layar sekarang + nilai asli HP + nilai terakhir yang diterapkan. Memblokir: panggil dari thread latar. */
    fun snapshot(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val pr = app.getSharedPreferences(PREF, 0)
        val sOut = sh("wm size")
        val dOut = sh("wm density")
        val pSize = pickSize(sOut, "physical size")
        val oSize = pickSize(sOut, "override size")
        val pDpi = pickNum(dOut, "physical density")
        val oDpi = pickNum(dOut, "override density")
        val dm = realMetrics(app)

        val curSize = oSize ?: pSize ?: (minOf(dm.widthPixels, dm.heightPixels) to maxOf(dm.widthPixels, dm.heightPixels))
        val curDpi = oDpi ?: pDpi ?: dm.densityDpi
        val ovrSize = oSize != null || (pSize == null && forced(app, true))
        val ovrDpi = oDpi != null || (pDpi == null && forced(app, false))

        // Nilai asli: dari wm (Physical); bila tidak terbaca -> saat tidak ada override = nilai sekarang; bila ada override -> simpanan/perkiraan
        val savedW = pr.getInt("ow", 0); val savedH = pr.getInt("oh", 0); val savedD = pr.getInt("od", 0)
        val origSize: Pair<Int, Int> = when {
            pSize != null -> pSize
            !ovrSize -> curSize
            savedW > 0 && savedH > 0 -> savedW to savedH
            else -> modeSize(app) ?: curSize
        }
        val origDpi: Int = when {
            pDpi != null -> pDpi
            !ovrDpi -> curDpi
            savedD > 0 -> savedD
            else -> sh("getprop ro.sf.lcd_density")?.trim()?.toIntOrNull() ?: curDpi
        }
        val ed = pr.edit()
        if (pSize != null || !ovrSize) ed.putInt("ow", origSize.first).putInt("oh", origSize.second)
        if (pDpi != null || !ovrDpi) ed.putInt("od", origDpi)
        ed.apply()

        return JSONObject()
            .put("w", curSize.first).put("h", curSize.second).put("dpi", curDpi)
            .put("ow", origSize.first).put("oh", origSize.second).put("odpi", origDpi)
            .put("ovrSize", ovrSize).put("ovrDpi", ovrDpi)
            .put("access", ShellHub.available())
            .put("src", if (pSize != null && pDpi != null) "wm" else "perkiraan")
            .put("lw", pr.getInt("lw", 0)).put("lh", pr.getInt("lh", 0)).put("ld", pr.getInt("ld", 0))
    }

    /** Baca tanpa memblokir pemanggil; hasil dikirim lewat [listener]. */
    fun readAsync(ctx: Context) {
        thread { listener?.invoke(snapshot(ctx).toString()) }
    }

    /**
     * @param w lebar (0 = tidak diubah), @param h tinggi (0 = otomatis sesuai rasio layar asli), @param dpi DPI (0 = tidak diubah)
     * @param reset true = kembalikan resolusi DAN DPI ke bawaan HP
     */
    fun apply(ctx: Context, w: Int, h: Int, dpi: Int, reset: Boolean) {
        if (busy) return
        busy = true
        val app = ctx.applicationContext
        thread {
            val out = try { doApply(app, w, h, dpi, reset) } catch (e: Throwable) {
                JSONObject().put("ok", false).put("msg", "Gagal: ${e.javaClass.simpleName}").put("info", snapshot(app))
            } finally { busy = false }
            listener?.invoke(out.toString())
        }
    }

    private fun doApply(ctx: Context, w: Int, h: Int, dpi: Int, reset: Boolean): JSONObject {
        val before = snapshot(ctx)
        fun res(ok: Boolean, msg: String, info: JSONObject = before) = JSONObject().put("ok", ok).put("msg", msg).put("info", info)

        if (!ShellHub.available())
            return res(false, "Gagal: perubahan butuh akses Penuh. Aktifkan Shizuku atau ADB TCP/IP dulu (Pusat Aktivasi).")

        val ow = before.getInt("ow"); val oh = before.getInt("oh"); val od = before.getInt("odpi")
        val cw = before.getInt("w"); val ch = before.getInt("h"); val cd = before.getInt("dpi")

        val cmds = ArrayList<Pair<String, String>>()   // "size"/"dpi" -> perintah
        var wantW = cw; var wantH = ch; var wantD = cd

        if (reset) {
            wantW = ow; wantH = oh; wantD = od
            if (before.getBoolean("ovrSize") || cw != ow || ch != oh) cmds += "size" to "wm size reset"
            if (before.getBoolean("ovrDpi") || cd != od) cmds += "dpi" to "wm density reset"
            if (cmds.isEmpty()) return res(true, "Sudah sesuai pengaturan awal HP: ${ow}×${oh} · $od DPI")
        } else {
            if (w > 0 || h > 0) {
                val nw = if (w > 0) w else cw
                val lo = minOf(W_MIN, ow); val hi = maxOf(W_MAX, ow)
                if (nw !in lo..hi) return res(false, "Gagal: lebar harus $lo sampai $hi")
                val nh = if (h > 0) h else Math.round(nw.toDouble() * oh / ow).toInt()
                if (nh !in H_MIN..H_MAX) return res(false, "Gagal: tinggi harus $H_MIN sampai $H_MAX")
                wantW = nw; wantH = nh
                if (nw != cw || nh != ch)
                    cmds += "size" to (if (nw == ow && nh == oh) "wm size reset" else "wm size ${nw}x${nh}")
            }
            if (dpi > 0) {
                val lo = minOf(D_MIN, od); val hi = maxOf(D_MAX, od)
                if (dpi !in lo..hi) return res(false, "Gagal: DPI harus $lo sampai $hi")
                wantD = dpi
                if (dpi != cd) cmds += "dpi" to (if (dpi == od) "wm density reset" else "wm density $dpi")
            }
            if (cmds.isEmpty()) return res(true, "Tidak ada perubahan: nilai sama dengan yang sedang aktif")
        }

        // Jalankan satu per satu (resolusi dan DPI tidak pernah digabung)
        for ((_, cmd) in cmds) {
            val o = ShellHub.run(cmd) ?: return res(false, "Gagal: perintah tidak bisa dijalankan (akses Shizuku/ADB terputus)", snapshot(ctx))
            if (o.contains("error", true) || o.contains("exception", true) || o.contains("unknown", true))
                return res(false, "Gagal: sistem menolak perintah (${o.trim().lineSequence().first().take(80)})", snapshot(ctx))
        }

        // Baca ulang dari sistem untuk memastikan benar-benar berubah
        val sizeTouched = cmds.any { it.first == "size" }
        val dpiTouched = cmds.any { it.first == "dpi" }
        var after = before
        var okSize = !sizeTouched; var okDpi = !dpiTouched
        for (i in 0 until 5) {
            Thread.sleep(450)
            after = snapshot(ctx)
            okSize = !sizeTouched || (after.getInt("w") == wantW && after.getInt("h") == wantH)
            okDpi = !dpiTouched || after.getInt("dpi") == wantD
            if (okSize && okDpi) break
        }

        if (okSize && okDpi) {
            val pr = ctx.getSharedPreferences(PREF, 0).edit()
            if (reset) pr.putInt("lw", 0).putInt("lh", 0).putInt("ld", 0)
            else pr.putInt("lw", after.getInt("w")).putInt("lh", after.getInt("h")).putInt("ld", after.getInt("dpi"))
            pr.apply()
            val parts = ArrayList<String>()
            if (sizeTouched) parts += "${after.getInt("w")}×${after.getInt("h")}"
            if (dpiTouched) parts += "${after.getInt("dpi")} DPI"
            return res(true, (if (reset) "Berhasil direset ke bawaan HP: " else "Berhasil diterapkan: ") + parts.joinToString(" · "), after)
        }
        val bad = ArrayList<String>()
        if (!okSize) bad += "resolusi"
        if (!okDpi) bad += "DPI"
        return res(false, "Gagal: ${bad.joinToString(" dan ")} tidak berubah. Perangkat mungkin tidak mendukung atau menolak nilai ini.", after)
    }
}
