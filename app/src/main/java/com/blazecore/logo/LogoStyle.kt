package com.blazecore.logo

import android.content.Context
import android.graphics.Color

/** Warna 3 lapis logo (ARGB). */
data class LogoColors(val sym: Int, val tag: Int, val name: Int)

/**
 * Warna logo yang dipakai layar native. Sumber kebenarannya tetap di halaman web (tema + "Warna Logo" di Pengaturan):
 * halaman mengirim warna efektifnya lewat BlazeCore.logoColors(), disimpan di sini, dan dipakai logo native pada
 * pembukaan berikutnya. Nilai bawaan = tema abu-abu + tulisan putih, sama dengan tampilan awal di web.
 */
object LogoStyle {
    val DEF_SYM: Int = Color.parseColor("#B4BDC8")
    val DEF_TAG: Int = Color.argb(199, 255, 255, 255)   // putih 78%
    val DEF_NAME: Int = Color.WHITE

    private const val PREFS = "blaze_logo"

    fun read(ctx: Context): LogoColors {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return LogoColors(
            p.getInt("sym", DEF_SYM),
            p.getInt("tag", DEF_TAG),
            p.getInt("name", DEF_NAME)
        )
    }

    /** Simpan warna dari halaman web (hex "#rrggbb" / "#rgb"). Nilai tak valid diabaikan (warna lama dipertahankan). */
    fun save(ctx: Context, sym: String, tag: String, name: String, tagAlpha: Int) {
        val cur = read(ctx)
        val s = hex(sym)
        val t = hex(tag)
        val n = hex(name)
        val next = LogoColors(
            s ?: cur.sym,
            if (t != null) withAlpha(t, tagAlpha.coerceIn(0, 255)) else cur.tag,
            n ?: cur.name
        )
        if (next == cur) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("sym", next.sym).putInt("tag", next.tag).putInt("name", next.name).apply()
    }

    private fun withAlpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    private fun hex(v: String): Int? {
        val s = v.trim()
        if (!Regex("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$").matches(s)) return null
        return try { Color.parseColor(if (s.length == 4) "#" + s.substring(1).map { "$it$it" }.joinToString("") else s) }
        catch (e: IllegalArgumentException) { null }
    }
}
