package com.blazecore.perf

import android.content.Context
import android.os.Build
import com.blazecore.adb.ShellHub
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Optimalkan GoPhone: empat penyetelan manajemen memori Android, dijalankan lewat shell (Shizuku / ADB).
 *
 *  fr  Freezer scheduler     settings global cached_apps_freezer = enabled              (Android 11+)
 *  mc  Max Cached            device_config activity_manager max_cached_processes = 128   (Android 12+)
 *  mm  Memory Compaction     device_config activity_manager use_compaction = true       (Android 11+)
 *  ik  Imperceptible Kill    device_config activity_manager proactive_kills_enabled = true (Android 12+)
 *
 * Aturan keamanan: nilai asli dibaca & disimpan dulu, tiap penyetelan dibaca ulang untuk dibuktikan,
 * dan mematikan fitur mengembalikan nilai asli (atau menghapus kunci bila dulu tidak ada).
 * Hasil per penyetelan dikirim ke halaman lewat [Feature] -> window.pxFeat(json).
 * Catatan: ROM tertentu bisa mengabaikan flag ini; yang dibuktikan adalah nilainya tersimpan di sistem.
 */
object GoPhone {
    private const val PREF = "gophone_orig"
    @Volatile private var busy = false

    private class Tweak(val label: String, val minSdk: Int, val settings: Boolean, val ns: String, val key: String, val on: String) {
        fun get() = if (settings) "settings get global $key" else "device_config get $ns $key"
        fun put(v: String) = if (settings) "settings put global $key $v" else "device_config put $ns $key $v"
        fun del() = if (settings) "settings delete global $key" else "device_config delete $ns $key"
    }

    private val TWEAKS = linkedMapOf(
        "fr" to Tweak("Freezer scheduler", 30, true, "", "cached_apps_freezer", "enabled"),
        "mc" to Tweak("Max Cached", 31, false, "activity_manager", "max_cached_processes", "128"),
        "mm" to Tweak("Memory Compaction", 30, false, "activity_manager", "use_compaction", "true"),
        "ik" to Tweak("Imperceptible Kill", 31, false, "activity_manager", "proactive_kills_enabled", "true")
    )

    private fun read(t: Tweak): String? = ShellHub.run(t.get())?.trim()?.lineSequence()?.firstOrNull()?.trim()

    /** @param cfg objek `go` dari halaman: {fr,mc,mm,ik} bernilai 1/0. */
    fun apply(ctx: Context, on: Boolean, cfg: JSONObject?) {
        if (busy) { send(false, "Go Phone sedang diproses, tunggu sebentar"); return }
        if (!ShellHub.available()) { send(false, "Akses Shizuku / Wireless Debugging belum tersambung"); return }
        busy = true
        val app = ctx.applicationContext
        thread {
            try {
                val go = cfg?.optJSONObject("go")
                val pref = app.getSharedPreferences(PREF, 0)
                val done = ArrayList<String>(); val skip = ArrayList<String>(); val fail = ArrayList<String>()
                for ((id, t) in TWEAKS) {
                    val want = on && (go?.optInt(id, 0) ?: 0) == 1
                    val saved = pref.contains("o_$id")
                    if (want) {
                        if (Build.VERSION.SDK_INT < t.minSdk) { skip += "${t.label} (butuh Android ${t.minSdk - 19})"; continue }
                        if (!saved) {
                            val cur = read(t)
                            if (cur == null) { fail += t.label; continue }
                            pref.edit().putString("o_$id", cur).apply()
                        }
                        ShellHub.run(t.put(t.on))
                        if (read(t) == t.on) done += t.label else fail += t.label
                    } else if (saved) {
                        val orig = pref.getString("o_$id", "null") ?: "null"
                        ShellHub.run(if (orig == "null" || orig.isEmpty()) t.del() else t.put(orig))
                        val after = read(t)
                        if (after == orig || (orig == "null" && (after == "null" || after.isNullOrEmpty()))) pref.edit().remove("o_$id").apply()
                        else fail += "${t.label} (gagal dikembalikan)"
                    }
                }
                if (!on) {
                    if (fail.isEmpty()) send(true, "Go Phone dimatikan, pengaturan asli dikembalikan")
                    else send(true, "Sebagian pengaturan belum bisa dikembalikan: ${fail.joinToString(", ")}")
                    return@thread
                }
                val parts = ArrayList<String>()
                if (done.isNotEmpty()) parts += "Aktif: ${done.joinToString(", ")}"
                if (skip.isNotEmpty()) parts += "Tidak didukung: ${skip.joinToString(", ")}"
                if (fail.isNotEmpty()) parts += "Gagal: ${fail.joinToString(", ")}"
                if (parts.isEmpty()) parts += "Pilih minimal satu opsi Go Phone"
                send(done.isNotEmpty(), parts.joinToString(" \u00b7 "))
            } catch (e: Throwable) {
                send(false, "Go Phone gagal dijalankan")
            } finally { busy = false }
        }
    }

    private fun send(ok: Boolean, msg: String) = Feature.report("gp", ok, msg)
}

/** Saluran hasil fitur X-Labs ke halaman: window.pxFeat({id, ok, msg}). ok=false -> halaman mematikan toggle-nya. */
object Feature {
    @Volatile var listener: ((String) -> Unit)? = null
    fun report(id: String, ok: Boolean, msg: String) {
        listener?.invoke(JSONObject().put("id", id).put("ok", ok).put("msg", msg).toString())
    }
}

/** Bersihkan Cache: `pm trim-caches` (hak shell) membebaskan cache semua aplikasi. */
object CacheCleaner {
    @Volatile private var busy = false
    fun run() {
        if (busy) return
        if (!ShellHub.available()) { Feature.report("cc", false, "Akses Shizuku / Wireless Debugging belum tersambung"); return }
        busy = true
        thread {
            try {
                val before = freeKb()
                val out = ShellHub.run("pm trim-caches 128G")
                if (out == null) { Feature.report("cc", false, "Gagal membersihkan cache"); return@thread }
                val after = freeKb()
                val gain = if (before != null && after != null && after > before) " \u00b7 ${(after - before) / 1024} MB dibebaskan" else ""
                Feature.report("cc", true, "Cache dibersihkan$gain")
            } finally { busy = false }
        }
    }
    private fun freeKb(): Long? = try {
        val s = android.os.StatFs(android.os.Environment.getDataDirectory().path)
        s.availableBytes / 1024
    } catch (e: Throwable) { null }
}
