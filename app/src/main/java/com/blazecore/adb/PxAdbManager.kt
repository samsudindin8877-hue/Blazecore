package com.blazecore.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager   // libadb-android 3.1.1
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec

/**
 * Klien ADB di dalam aplikasi: pairing kode 6 digit + koneksi Wireless Debugging (Android 11+).
 * Kunci RSA + sertifikat dibuat sekali dan disimpan di penyimpanan privat aplikasi, jadi setelah dipasangkan
 * tidak perlu kode baru lagi. Membuat kunci butuh ~1 dtk: panggil [get] dari thread latar.
 */
class PxAdbManager private constructor(private val key: PrivateKey, private val cert: Certificate) : AbsAdbConnectionManager() {

    init { setApi(Build.VERSION.SDK_INT) }

    override fun getPrivateKey(): PrivateKey = key
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "BlazeCore"

    companion object {
        @Volatile private var inst: PxAdbManager? = null

        fun get(ctx: Context): PxAdbManager = inst ?: synchronized(this) {
            inst ?: create(ctx.applicationContext).also { inst = it }
        }

        private fun create(ctx: Context): PxAdbManager {
            val keyFile = File(ctx.filesDir, "wadb_key.pk8")
            val certFile = File(ctx.filesDir, "wadb_cert.der")
            val kp = loadKeys(keyFile) ?: KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().also {
                keyFile.writeBytes(it.private.encoded)
                certFile.delete()                     // sertifikat lama milik kunci lama
            }
            return PxAdbManager(kp.private, loadCert(certFile, kp))
        }

        private fun loadKeys(f: File): KeyPair? = try {
            if (!f.exists()) null else {
                val rsa = KeyFactory.getInstance("RSA")
                val k = rsa.generatePrivate(PKCS8EncodedKeySpec(f.readBytes())) as RSAPrivateCrtKey
                KeyPair(rsa.generatePublic(RSAPublicKeySpec(k.modulus, k.publicExponent)), k)
            }
        } catch (e: Exception) { null }

        /** Pakai sertifikat tersimpan bila kuncinya cocok; kalau tidak, buat baru. */
        private fun loadCert(f: File, kp: KeyPair): Certificate {
            val cf = CertificateFactory.getInstance("X.509")
            try {
                if (f.exists()) {
                    val c = f.inputStream().use { cf.generateCertificate(it) }
                    val a = c.publicKey as? RSAPublicKey
                    val b = kp.public as RSAPublicKey
                    if (a != null && a.modulus == b.modulus && a.publicExponent == b.publicExponent) return c
                }
            } catch (e: Exception) { /* dibuat ulang di bawah */ }
            val der = SelfSignedCert.create(kp, "BlazeCore")
            f.writeBytes(der)
            return cf.generateCertificate(ByteArrayInputStream(der))
        }
    }
}
