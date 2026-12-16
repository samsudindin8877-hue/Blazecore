package com.blazecore.adb

import android.content.Context
import android.os.Build
import com.blazecore.perf.ShellRunner
import io.github.muntashirakon.adb.AbsAdbConnectionManager   // libadb-android (cek package di README versi yang dipakai)
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.*
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/** Klien ADB di dalam aplikasi: pairing kode 6 digit + koneksi Wireless Debugging (Android 11+). */
class PxAdbManager private constructor(ctx: Context, private val key: PrivateKey, private val cert: Certificate) :
    AbsAdbConnectionManager() {

    init { setApi(Build.VERSION.SDK_INT) }
    override fun getPrivateKey(): PrivateKey = key
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "BlazeCore"

    companion object {
        @Volatile private var inst: PxAdbManager? = null
        fun get(ctx: Context): PxAdbManager = inst ?: synchronized(this) {
            inst ?: create(ctx.applicationContext).also { inst = it }
        }

        // Kunci disimpan sekali, jadi setelah dipasangkan tidak perlu kode baru lagi.
        private fun create(ctx: Context): PxAdbManager {
            val kf = File(ctx.filesDir, "adb_key.pk8"); val cf = File(ctx.filesDir, "adb_cert.der")
            if (kf.exists() && cf.exists()) {
                val k = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
                val c = CertificateFactory.getInstance("X.509").generateCertificate(cf.inputStream())
                return PxAdbManager(ctx, k, c)
            }
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=BlazeCore")
            val signer = JcaContentSignerBuilder("SHA512withRSA").build(kp.private)
            val holder = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(System.nanoTime()),
                Date(System.currentTimeMillis() - 86_400_000L), Date(System.currentTimeMillis() + 3_650L * 86_400_000L),
                name, kp.public).build(signer)
            val c = JcaX509CertificateConverter().getCertificate(holder)
            kf.writeBytes(kp.private.encoded); cf.writeBytes(c.encoded)
            return PxAdbManager(ctx, kp.private, c)
        }
    }
}

/** ShellRunner lewat ADB: dipakai FPS monitor dan perintah `wm density`. */
object AdbShell : ShellRunner {
    @Volatile var mgr: PxAdbManager? = null
    override fun run(cmd: String): String? = try {
        val m = mgr
        if (m == null || !m.isConnected()) null
        else m.openStream("shell:$cmd").use { it.openInputStream().bufferedReader().readText() }
    } catch (e: Exception) { null }
}
