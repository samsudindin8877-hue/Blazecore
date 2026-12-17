package com.blazecore.adb

import android.content.Context
import android.util.Base64
import java.io.*
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.*
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec

/** Klien ADB TCP/IP (protokol klasik, port 5555). Semua fungsi memblokir: panggil dari thread latar. */
object AdbTcp {
    private const val CNXN = 0x4e584e43
    private const val AUTH = 0x48545541
    private const val OPEN = 0x4e45504f
    private const val OKAY = 0x59414b4f
    private const val CLSE = 0x45534c43
    private const val WRTE = 0x45545257

    private class Msg(val cmd: Int, val a0: Int, val a1: Int, val data: ByteArray)
    private var sock: Socket? = null
    private var inp: DataInputStream? = null
    private var nextId = 1

    private fun send(cmd: Int, a0: Int, a1: Int, data: ByteArray = ByteArray(0)) {
        val b = ByteBuffer.allocate(24 + data.size).order(LITTLE_ENDIAN)
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(data.size)
        b.putInt(data.sumOf { it.toInt() and 0xff }).putInt(cmd.inv()).put(data)
        sock!!.getOutputStream().apply { write(b.array()); flush() }
    }

    private fun read(): Msg {
        val h = ByteArray(24).also { inp!!.readFully(it) }
        val b = ByteBuffer.wrap(h).order(LITTLE_ENDIAN)
        val cmd = b.int; val a0 = b.int; val a1 = b.int; val len = b.int
        if (len !in 0..(1 shl 20)) throw IOException("Paket ADB tidak valid")
        return Msg(cmd, a0, a1, ByteArray(len).also { inp!!.readFully(it) })
    }

    @Synchronized fun connect(ctx: Context, port: Int): Boolean {
        close()
        return try {
            val keys = keys(ctx)
            val s = Socket().also { sock = it }
            s.connect(InetSocketAddress("127.0.0.1", port), 3000)
            s.soTimeout = 30_000 // waktu untuk menyetujui dialog "Izinkan USB debugging?"
            inp = DataInputStream(s.getInputStream())
            send(CNXN, 0x01000000, 4096, "host::\u0000".toByteArray())
            var signed = false
            var sentKey = false
            var m = read()
            while (m.cmd == AUTH && !sentKey) {
                if (!signed) {
                    // Token 20 byte diperlakukan sebagai hash SHA-1 (sesuai adbd)
                    val prefix = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)
                    val sig = Signature.getInstance("NONEwithRSA").run { initSign(keys.private); update(prefix + m.data); sign() }
                    send(AUTH, 2, 0, sig); signed = true
                } else {
                    val pub = Base64.encodeToString(androidKey(keys.public as RSAPublicKey), Base64.NO_WRAP)
                    send(AUTH, 3, 0, "$pub blazecore@android\u0000".toByteArray()); sentKey = true
                }
                m = read()
            }
            if (m.cmd != CNXN) throw IOException("Otorisasi ditolak")
            s.soTimeout = 8_000
            val ok = shell("echo blaze")?.trim() == "blaze"
            if (!ok) close()
            ok
        } catch (e: Exception) { close(); false }
    }

    /** Output perintah, atau null bila tidak tersambung / gagal (koneksi lalu ditutup). */
    @Synchronized fun shell(cmd: String): String? {
        if (sock == null) return null
        return try {
            val id = nextId++
            send(OPEN, id, 0, "shell:$cmd\u0000".toByteArray())
            val out = ByteArrayOutputStream()
            var opened = false
            while (true) {
                val m = read()
                if (m.a1 != id) continue // sisa paket stream lama
                when (m.cmd) {
                    OKAY -> opened = true
                    WRTE -> { out.write(m.data); send(OKAY, id, m.a0) }
                    CLSE -> { if (!opened) return null; send(CLSE, id, m.a0); break }
                }
            }
            out.toString("UTF-8")
        } catch (e: Exception) { close(); null }
    }

    @Synchronized fun close() { runCatching { sock?.close() }; sock = null; inp = null }

    private fun keys(ctx: Context): KeyPair {
        val f = File(ctx.filesDir, "adb_key.pk8")
        val kf = KeyFactory.getInstance("RSA")
        if (f.exists()) {
            val k = kf.generatePrivate(PKCS8EncodedKeySpec(f.readBytes())) as java.security.interfaces.RSAPrivateCrtKey
            return KeyPair(kf.generatePublic(RSAPublicKeySpec(k.modulus, k.publicExponent)), k)
        }
        return KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            .also { f.writeBytes(it.private.encoded) }
    }

    /** Struktur RSAPublicKey milik Android (524 byte). */
    private fun androidKey(k: RSAPublicKey): ByteArray {
        val n = k.modulus
        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = r32 - n.mod(r32).modInverse(r32)
        val rr = BigInteger.ONE.shiftLeft(4096).mod(n)
        fun le(v: BigInteger) = ByteArray(256) { i -> v.shiftRight(8 * i).toByte() }
        return ByteBuffer.allocate(524).order(LITTLE_ENDIAN)
            .putInt(64).putInt(n0inv.toInt()).put(le(n)).put(le(rr)).putInt(k.publicExponent.toInt()).array()
    }
}
