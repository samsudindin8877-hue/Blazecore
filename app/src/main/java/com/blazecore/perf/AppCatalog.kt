package com.blazecore.perf

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Daftar aplikasi ASLI yang terpasang di HP, untuk App Selector.
 *
 * - Sumber: PackageManager.queryIntentActivities(MAIN + LAUNCHER) -> hanya aplikasi yang memang bisa dibuka dari launcher.
 *   Aplikasi sistem tanpa ikon launcher tidak ikut. Tidak ada daftar contoh/dummy.
 * - Android 11+ (package visibility): cukup <queries> intent MAIN/LAUNCHER di manifest. Tidak memakai QUERY_ALL_PACKAGES.
 * - Klasifikasi game = perkiraan dari metadata resmi aplikasi (ApplicationInfo.category == GAME, atau flag FLAG_IS_GAME lama).
 *   Aplikasi yang tidak bisa dipastikan sebagai game masuk "Aplikasi" (tetap muncul di "Semua"). Tidak 100% akurat.
 */
object AppCatalog {
    private const val CACHE_MS = 4_000L
    private var cacheAt = 0L
    private var cacheJson = ""

    // Game populer yang sering tidak mengisi kategori GAME di manifest-nya
    private val KNOWN_GAMES = setOf("com.dts.freefireth", "com.dts.freefiremax")

    private val icons = object : LruCache<String, String>(300) {}

    private fun launcherIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    @Suppress("DEPRECATION")
    private fun queryLaunchers(pm: PackageManager): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(launcherIntent(), PackageManager.ResolveInfoFlags.of(0L))
        else pm.queryIntentActivities(launcherIntent(), 0)

    @Suppress("DEPRECATION")
    fun isGame(ai: ApplicationInfo): Boolean {
        if (ai.packageName in KNOWN_GAMES) return true
        if (Build.VERSION.SDK_INT >= 26 && ai.category == ApplicationInfo.CATEGORY_GAME) return true
        return (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    }

    /** {"ok":true,"usage":bool,"apps":[{"pkg","name","game","min"}]} - tanpa ikon (ikon diambil per aplikasi lewat icon()). */
    @Synchronized
    fun json(ctx: Context, force: Boolean = false): String {
        val now = System.currentTimeMillis()
        if (!force && cacheJson.isNotEmpty() && now - cacheAt < CACHE_MS) return cacheJson
        val pm = ctx.packageManager
        val seen = HashSet<String>()
        val rows = ArrayList<Triple<String, String, Boolean>>()
        try {
            for (ri in queryLaunchers(pm)) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                val pkg = ai.packageName
                if (pkg == ctx.packageName || !seen.add(pkg)) continue     // tanpa duplikasi, tanpa BLAZE CORE sendiri
                val name = (ri.loadLabel(pm)?.toString() ?: "").trim().ifEmpty { pkg }
                rows.add(Triple(pkg, name, isGame(ai)))
            }
        } catch (e: Exception) {
            return "{\"ok\":false,\"apps\":[]}"
        }
        rows.sortBy { it.second.lowercase() }

        val usage = PlayTime.hasAccess(ctx)
        val mins: Map<String, Long> = if (usage) PlayTime.minutesMap(ctx) else emptyMap()
        val arr = JSONArray()
        for ((pkg, name, game) in rows) {
            arr.put(JSONObject().put("pkg", pkg).put("name", name).put("game", game)
                .put("min", ((mins[pkg] ?: 0L) / 60_000L).toInt()))
        }
        cacheJson = JSONObject().put("ok", true).put("usage", usage).put("apps", arr).toString()
        cacheAt = now
        return cacheJson
    }

    /** Ikon asli aplikasi sebagai data URI PNG 96px; "" bila gagal / tidak terpasang. */
    fun icon(ctx: Context, pkg: String): String {
        icons.get(pkg)?.let { return it }
        return try {
            val pm = ctx.packageManager
            val d = pm.getApplicationIcon(pkg)
            val bos = ByteArrayOutputStream()
            toBitmap(d, 96).compress(Bitmap.CompressFormat.PNG, 100, bos)
            val uri = "data:image/png;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
            icons.put(pkg, uri); uri
        } catch (e: Exception) { "" }
    }

    /** Dari daftar paket (dipisah koma) kembalikan array JSON yang MASIH terpasang & bisa dibuka (untuk membersihkan entri usang). */
    fun stillInstalled(ctx: Context, pkgs: List<String>): String {
        val pm = ctx.packageManager
        val ok = JSONArray()
        for (p in pkgs) {
            if (p.isBlank()) continue
            if (try { pm.getLaunchIntentForPackage(p) != null } catch (e: Exception) { false }) ok.put(p)
        }
        return ok.toString()
    }

    private fun toBitmap(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, size, size); d.draw(Canvas(b)); return b
    }
}
