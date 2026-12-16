package com.blazecore.perf

import android.content.Context
import org.json.JSONObject

data class PerfConfig(
    var cpu: Boolean = true, var ram: Boolean = true, var temp: Boolean = true,
    var battery: Boolean = true, var fps: Boolean = false, var time: Boolean = false,
    var scalePct: Int = 100,      // ukuran 70..160
    var opacityPct: Int = 64,     // transparansi latar 20..100 (default 64%)
    var refreshMs: Long = 1000,   // 500..5000
    var locked: Boolean = false,  // true = sentuhan tembus ke game, tidak bisa digeser
    var x: Int = 24, var y: Int = 24
) {
    private fun f(r: JSONObject, k: String, d: Boolean) = r.optInt(k, if (d) 1 else 0) == 1

    /** Menerima JSON dari halaman X-Lab: {on:true, cfg:{rog:{cpu,ram,tmp,bat,fps,time}, rogScale, rogOpacity, rogRefresh, rogLock}} */
    fun merge(j: JSONObject) {
        val c = j.optJSONObject("cfg") ?: j
        c.optJSONObject("rog")?.let { r ->
            cpu = f(r, "cpu", cpu); ram = f(r, "ram", ram); temp = f(r, "tmp", temp)
            battery = f(r, "bat", battery); fps = f(r, "fps", fps); time = f(r, "time", time)
        }
        if (c.has("rogScale")) scalePct = c.optInt("rogScale").coerceIn(70, 160)
        if (c.has("rogOpacity")) opacityPct = c.optInt("rogOpacity").coerceIn(20, 100)
        if (c.has("rogRefresh")) refreshMs = c.optLong("rogRefresh").coerceIn(500, 5000)
        if (c.has("rogLock")) locked = c.optBoolean("rogLock")
    }

    fun save(ctx: Context) = ctx.getSharedPreferences("perf_cfg", 0).edit()
        .putBoolean("cpu", cpu).putBoolean("ram", ram).putBoolean("temp", temp)
        .putBoolean("bat", battery).putBoolean("fps", fps).putBoolean("time", time)
        .putInt("scale", scalePct).putInt("op", opacityPct).putLong("ref", refreshMs)
        .putBoolean("lock", locked).putInt("x", x).putInt("y", y).apply()

    companion object {
        fun load(ctx: Context): PerfConfig {
            val p = ctx.getSharedPreferences("perf_cfg", 0); val d = PerfConfig()
            return PerfConfig(
                p.getBoolean("cpu", d.cpu), p.getBoolean("ram", d.ram), p.getBoolean("temp", d.temp),
                p.getBoolean("bat", d.battery), p.getBoolean("fps", d.fps), p.getBoolean("time", d.time),
                p.getInt("scale", d.scalePct), p.getInt("op", d.opacityPct), p.getLong("ref", d.refreshMs),
                p.getBoolean("lock", d.locked), p.getInt("x", d.x), p.getInt("y", d.y)
            )
        }
    }
}
