package com.blazecore.perf

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/** Shell tingkat tinggi (Shizuku / ADB / root). Dibutuhkan HANYA untuk FPS. */
interface ShellRunner { fun run(cmd: String): String? }

/** Implementasi root. Untuk Shizuku, buat class lain yang mengimplementasikan ShellRunner. */
class RootShell : ShellRunner {
    override fun run(cmd: String): String? = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        p.inputStream.bufferedReader().readText().also { p.waitFor() }
    } catch (e: Exception) { null }
}

class PerfReader(private val ctx: Context, private val shellOf: () -> ShellRunner?) {
    private val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private var prevTotal = 0L
    private var prevIdle = 0L
    private var procStatOk = true

    // ---- RAM: nyata dari ActivityManager ----
    fun ram(): Int? {
        val m = ActivityManager.MemoryInfo(); am.getMemoryInfo(m)
        return if (m.totalMem > 0) ((m.totalMem - m.availMem) * 100 / m.totalMem).toInt() else null
    }

    // ---- Baterai & suhu: nyata dari BatteryManager (suhu = suhu baterai) ----
    fun batteryIntent(): Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    fun battery(i: Intent?): Int? {
        i ?: return null
        val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (l < 0 || s <= 0) null else l * 100 / s
    }
    fun tempC(i: Intent?): Int? {
        val t = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: return null
        return if (t == Int.MIN_VALUE || t <= 0) null else (t / 10f).roundToInt()
    }

    // ---- CPU: /proc/stat (langsung bila boleh; Android 8+ memblokirnya untuk aplikasi biasa -> baca lewat shell Shizuku/ADB);
    //      tanpa keduanya pakai rasio frekuensi; jika tak terbaca -> null (N/A). Memblokir saat lewat shell: panggil dari thread latar. ----
    fun cpu(): Int? {
        val line = procStatLine() ?: return cpuByFreq()
        return try {
            val p = line.trim().split(Regex("\\s+")).drop(1).map { it.toLong() }
            if (p.size < 5) return cpuByFreq()
            val total = p.take(8).sum(); val idle = p[3] + p[4]
            val dT = total - prevTotal; val dI = idle - prevIdle
            val first = prevTotal == 0L
            prevTotal = total; prevIdle = idle
            if (first || dT <= 0) null else ((dT - dI) * 100 / dT).toInt().coerceIn(0, 100)
        } catch (e: Exception) { cpuByFreq() }
    }
    private fun procStatLine(): String? {
        if (procStatOk) try {
            return File("/proc/stat").bufferedReader().use { it.readLine() }
        } catch (e: Exception) { procStatOk = false }
        return shellOf()?.run("head -n 1 /proc/stat")?.lineSequence()?.firstOrNull { it.startsWith("cpu") }
    }
    private fun cpuByFreq(): Int? {
        var cur = 0L; var max = 0L
        for (n in 0 until Runtime.getRuntime().availableProcessors()) {
            val b = "/sys/devices/system/cpu/cpu$n/cpufreq/"
            try {
                val c = File(b + "scaling_cur_freq").readText().trim().toLong()
                val m = File(b + "cpuinfo_max_freq").readText().trim().toLong()
                cur += c; max += m
            } catch (e: Exception) { /* core offline / tidak terbaca */ }
        }
        return if (max > 0) (cur * 100 / max).toInt().coerceIn(0, 100) else null
    }

    // ---- FPS: layer SurfaceFlinger aplikasi di depan. Butuh ShellRunner; tanpa itu -> null (N/A) ----
    @Volatile var fps: Int? = null
    private val busy = AtomicBoolean(false)
    private var layerPkg: String? = null
    private var layer: String? = null

    fun pollFps() {
        val sh = shellOf() ?: run { fps = null; return }
        if (!busy.compareAndSet(false, true)) return
        try {
            val top = sh.run("dumpsys activity activities | grep -E 'ResumedActivity' | head -n 1")
            val pkg = top?.let { Regex("([A-Za-z0-9_.]+)/").find(it)?.groupValues?.get(1) }
            if (pkg == null) { fps = null; return }
            if (pkg != layerPkg) { layerPkg = pkg; layer = null }
            if (layer == null) {
                val ls = (sh.run("dumpsys SurfaceFlinger --list") ?: "").lines().filter { it.contains(pkg) }
                layer = ls.firstOrNull { it.startsWith("SurfaceView") && it.contains("BLAST") }
                    ?: ls.firstOrNull { it.startsWith("SurfaceView") } ?: ls.firstOrNull()
            }
            val lay = layer ?: run { fps = null; return }
            val out = sh.run("dumpsys SurfaceFlinger --latency '$lay'") ?: run { fps = null; return }
            val ts = out.lines().drop(1).mapNotNull { it.trim().split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() }
                .filter { it > 0 && it != Long.MAX_VALUE }
            if (ts.size < 2) { fps = null; return }
            val newest = ts.max(); val oldest = ts.min()
            fps = if (System.nanoTime() - newest > 1_500_000_000L) 0
                  else if (newest > oldest) ((ts.size - 1) * 1e9 / (newest - oldest)).roundToInt() else null
        } catch (e: Exception) { fps = null } finally { busy.set(false) }
    }
}
