package com.blazecore.perf

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Statistik nyata untuk layer Game Space. Nilai yang tidak bisa dibaca dikirim null -> halaman menampilkan N/A. */
object Stats {
    @Volatile private var ping: Double? = null
    private val io = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    fun json(ctx: Context): String {
        pollPing()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val ram = if (mi.totalMem > 0) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem).toInt() else null
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lv = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val t = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val (ghz, maxGhz) = cpuGhz()
        fun n(v: Any?) = v ?: JSONObject.NULL
        return JSONObject()
            .put("ram", n(ram))
            .put("bat", n(if (lv >= 0 && sc > 0) lv * 100 / sc else null))
            .put("temp", n(if (t != Int.MIN_VALUE && t > 0) t / 10.0 else null))   // suhu baterai
            .put("ghz", n(ghz)).put("maxGhz", n(maxGhz)).put("ping", n(ping)).toString()
    }

    // rata-rata frekuensi inti yang menyala (GHz) dan frekuensi maksimum tertinggi
    private fun cpuGhz(): Pair<Double?, Double?> {
        var sum = 0.0; var cnt = 0; var max = 0.0
        for (i in 0 until Runtime.getRuntime().availableProcessors()) {
            val d = "/sys/devices/system/cpu/cpu$i/cpufreq/"
            try {
                sum += File(d + "scaling_cur_freq").readText().trim().toLong() / 1e6; cnt++
                max = maxOf(max, File(d + "cpuinfo_max_freq").readText().trim().toLong() / 1e6)
            } catch (e: Exception) { /* inti mati / tidak terbaca */ }
        }
        return if (cnt > 0) Pair(sum / cnt, max) else Pair(null, null)
    }

    // ping = waktu sambung TCP ke 1.1.1.1:443 (bukan ping server game); diukur di thread latar
    private fun pollPing() {
        if (!busy.compareAndSet(false, true)) return
        io.execute {
            ping = try {
                val t0 = System.nanoTime()
                Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 1500) }
                (System.nanoTime() - t0) / 1e6
            } catch (e: Exception) { null }
            busy.set(false)
        }
    }
}
