package com.blazecore.perf

import android.content.Context
import android.os.Process
import org.json.JSONObject
import java.security.SecureRandom

/**
 * Identitas yang tampil di halaman Profil. Tidak ada nilai bawaan / dummy.
 *
 *  - userId    : ID Pengguna, 8 heks acak. Dibuat SEKALI lalu disimpan permanen.
 *  - installId : kode identitas pemasangan Blaze Core, 16 heks acak. Dibuat SEKALI per pemasangan lalu disimpan permanen.
 *                Karena acak dan dibuat di HP itu sendiri, HP yang berbeda otomatis mendapat kode berbeda.
 *  - pid / uid : dibaca langsung dari Android setiap diminta, TIDAK disimpan.
 *                pid mengikuti proses aplikasi yang sedang berjalan (berubah tiap proses dibuat ulang),
 *                uid adalah User ID aplikasi dari sistem Android (tetap selama aplikasi terpasang).
 *
 * Penyimpanan: SharedPreferences privat aplikasi. Ikut terhapus saat aplikasi di-uninstall / "Hapus data".
 * PENTING: AndroidManifest memakai allowBackup="false" supaya berkas ini tidak ikut terbawa ke HP lain lewat
 * pencadangan / pemulihan / transfer HP. Jangan ubah jadi true tanpa mengecualikan blaze_identity.xml.
 */
object Identity {
    private const val PREFS = "blaze_identity"
    private const val K_USER = "user_id"
    private const val K_INSTALL = "install_id"
    private const val LEN_USER = 8
    private const val LEN_INSTALL = 16

    private var user: String? = null
    private var install: String? = null
    private var saved = false

    private fun valid(s: String?, len: Int): Boolean =
        s != null && s.length == len && s.all { it in '0'..'9' || it in 'a'..'f' }

    private fun randomHex(len: Int): String {
        val b = ByteArray((len + 1) / 2).also { SecureRandom().nextBytes(it) }
        return b.joinToString("") { "%02x".format(it.toInt() and 0xff) }.take(len)
    }

    /** Muat ID tersimpan; bila belum ada (atau rusak) buat baru lalu simpan. Bila gagal menyimpan, dicoba lagi pada panggilan berikutnya. */
    @Synchronized
    private fun ensure(ctx: Context) {
        if (saved) return
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val u = user ?: sp.getString(K_USER, null)?.takeIf { valid(it, LEN_USER) } ?: randomHex(LEN_USER)
        val i = install ?: sp.getString(K_INSTALL, null)?.takeIf { valid(it, LEN_INSTALL) } ?: randomHex(LEN_INSTALL)
        user = u
        install = i
        saved = (sp.getString(K_USER, null) == u && sp.getString(K_INSTALL, null) == i) ||
            sp.edit().putString(K_USER, u).putString(K_INSTALL, i).commit()
    }

    /** Angka tiga digit untuk "ID : nnn", diturunkan tetap dari kode instalasi (bukan angka bawaan). Sama dengan hitungan cadangan di index.html. */
    private fun shortNo(code: String): Int = (code.substring(0, 8).toLong(16) % 900).toInt() + 100

    /** {user, id, code, pid, uid} untuk halaman web (BlazeCore.identity()). */
    @Synchronized
    fun json(ctx: Context): String {
        ensure(ctx)
        val u = user ?: ""
        val i = install ?: ""
        return JSONObject()
            .put("user", u)
            .put("id", if (i.length >= 8) shortNo(i) else 0)
            .put("code", i)
            .put("pid", Process.myPid())
            .put("uid", Process.myUid())
            .toString()
    }
}
