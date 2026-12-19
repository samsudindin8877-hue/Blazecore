package com.blazecore.adb

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.SecureRandom
import java.security.Signature
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Sertifikat X.509 v3 self-signed (RSA-2048 / SHA256withRSA) yang ditulis langsung dalam DER.
 * Dibutuhkan TLS Wireless Debugging (klien harus menunjukkan sertifikat). Ditulis sendiri supaya tidak perlu
 * BouncyCastle / sun-security-android. Logika yang sama sudah diuji: dibaca CertificateFactory dan diverifikasi OpenSSL.
 */
internal object SelfSignedCert {
    private fun tlv(tag: Int, body: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(tag)
        val n = body.size
        when {
            n < 0x80 -> o.write(n)
            n <= 0xff -> { o.write(0x81); o.write(n) }
            n <= 0xffff -> { o.write(0x82); o.write(n shr 8); o.write(n and 0xff) }
            else -> { o.write(0x83); o.write(n shr 16); o.write((n shr 8) and 0xff); o.write(n and 0xff) }
        }
        o.write(body)
        return o.toByteArray()
    }

    private fun cat(vararg parts: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        for (p in parts) o.write(p)
        return o.toByteArray()
    }

    private fun seq(vararg parts: ByteArray): ByteArray = tlv(0x30, cat(*parts))

    private fun utcTime(ms: Long): ByteArray {
        val f = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return tlv(0x17, f.format(Date(ms)).toByteArray())
    }

    /** DER sertifikat untuk [kp] dengan subjek/penerbit "CN=[cn]", berlaku 10 tahun. */
    fun create(kp: KeyPair, cn: String): ByteArray {
        // sha256WithRSAEncryption (1.2.840.113549.1.1.11) + NULL
        val sigAlg = seq(
            tlv(0x06, byteArrayOf(0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x0b)),
            tlv(0x05, ByteArray(0))
        )
        // Name ::= SEQUENCE { SET { SEQUENCE { commonName (2.5.4.3), UTF8String } } }
        val name = seq(tlv(0x31, seq(tlv(0x06, byteArrayOf(0x55, 0x04, 0x03)), tlv(0x0c, cn.toByteArray(Charsets.UTF_8)))))
        val now = System.currentTimeMillis()
        val validity = seq(utcTime(now - 86_400_000L), utcTime(now + 3650L * 86_400_000L))
        val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)
        val tbs = seq(
            tlv(0xa0, tlv(0x02, byteArrayOf(2))),   // version [0] = v3
            tlv(0x02, serial.toByteArray()),
            sigAlg, name, validity, name,
            kp.public.encoded                        // SubjectPublicKeyInfo (X.509) apa adanya
        )
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(kp.private); update(tbs); sign() }
        return seq(tbs, sigAlg, tlv(0x03, cat(byteArrayOf(0), sig)))
    }
}
