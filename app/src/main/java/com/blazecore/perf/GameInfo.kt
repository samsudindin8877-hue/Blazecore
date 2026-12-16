package com.blazecore.perf

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Info game yang SUDAH terpasang di HP: ikon asli, versi, kode versi. Mengembalikan {"ok":false} bila tidak terpasang. */
object GameInfo {
    fun json(ctx: Context, pkgs: List<String>): String {
        val pm = ctx.packageManager
        for (p in pkgs) try {
            val pi = pm.getPackageInfo(p, 0); val ai = pi.applicationInfo ?: continue
            val bos = ByteArrayOutputStream()
            toBitmap(ai.loadIcon(pm), 128).compress(Bitmap.CompressFormat.PNG, 100, bos)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
            return JSONObject().put("ok", true).put("pkg", p).put("name", ai.loadLabel(pm).toString())
                .put("ver", pi.versionName ?: "").put("code", code.toString())
                .put("icon", "data:image/png;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)).toString()
        } catch (e: PackageManager.NameNotFoundException) { /* coba paket berikutnya */ }
        return "{\"ok\":false}"
    }

    private fun toBitmap(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, size, size); d.draw(Canvas(b)); return b
    }
}
