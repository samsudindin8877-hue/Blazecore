package com.blazecore.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.blazecore.MainActivity
import com.blazecore.R
import com.blazecore.perf.PerfMonitorService
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors

/**
 * Proses Wireless Debugging yang NYATA, dimulai hanya saat tombol "Buka Wireless Debugging" ditekan:
 *
 *  1. Mencari layanan pairing HP ini lewat mDNS (`_adb-tls-pairing._tcp`; hanya ada selama layar "Pasangkan perangkat
 *     dengan kode pairing" tampil di Opsi Developer).
 *  2. Pengguna mengetik 6 digit kode langsung di notifikasi (RemoteInput), sehingga layar kode tidak perlu ditutup
 *     (kode otomatis hangus bila layar itu ditutup).
 *  3. Pairing sungguhan (SPAKE2 + TLS) lewat libadb, lalu menyambung ke ADB over TLS dan membuktikannya dengan
 *     menjalankan perintah. Baru setelah itu AdbState menjadi "ok" (LV3) dan notifikasi berubah menjadi Connected.
 *
 * Notifikasi = notifikasi native Android (NotificationCompat), bukan WebView. Berjalan sebagai foreground service supaya
 * tidak dimatikan sistem saat pengguna berada di layar Pengaturan.
 */
class WirelessPairingService : Service() {

    companion object {
        const val ACTION_BEGIN = "com.blazecore.wireless.BEGIN"
        const val ACTION_CODE = "com.blazecore.wireless.CODE"
        const val ACTION_CANCEL = "com.blazecore.wireless.CANCEL"
        const val ACTION_DISMISSED = "com.blazecore.wireless.DISMISSED"

        /** Extra pada intent ke MainActivity: halaman yang harus dibuka. */
        const val EXTRA_OPEN = "com.blazecore.open"
        const val OPEN_WIRELESS = "wireless"

        const val CHANNEL = "blaze_wireless_debugging"
        const val TITLE = "Kode pairing"
        const val MSG_WAIT = "Ketik kode dari \"Pair device with pairing code\"."

        private const val NID = 7201
        private const val KEY_CODE = "pairing_code"
        private const val WAIT_TIMEOUT_MS = 5 * 60_000L   // tanpa aktivitas -> sesi berakhir
        private const val PAIR_TIMEOUT_MS = 25_000L
        private const val CONNECT_TIMEOUT_MS = 45_000L

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Wireless Debugging", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Bantuan memasukkan kode pairing dan status koneksi Wireless Debugging Blaze Core"
                        setShowBadge(false)
                    }
                )
            }
        }

        /** Memulai sesi. Harus dipanggil saat aplikasi tampil di depan (syarat foreground service Android 12+). */
        fun begin(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, WirelessPairingService::class.java).setAction(ACTION_BEGIN))
        }

        /** Aksi "Buka Blaze Core": membuka aplikasi langsung di halaman Wireless Debugging. */
        fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_OPEN, OPEN_WIRELESS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private enum class Phase { IDLE, WAITING, PAIRING, CONNECTING }

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newCachedThreadPool()
    private var phase = Phase.IDLE
    private var token = 0                 // nomor sesi/langkah: hasil thread latar yang sudah usang diabaikan
    private var lastStartId = 0
    private var isFg = false
    private var finder: MdnsFinder? = null
    private var pairPort = 0
    private var pairHost: String? = null
    private var hint = ""
    private var lastError: String? = null

    private val waitTimeout = Runnable {
        finish("fail", "Waktu habis \u00b7 Kode pairing tidak dimasukkan. Tekan Wireless Debugging di Blaze Core untuk mencoba lagi.")
    }
    private val pairDog = Runnable {
        if (phase == Phase.PAIRING) { token++; retry("Pairing tidak merespons. Pastikan layar kode pairing masih terbuka, lalu masukkan kode lagi.") }
    }
    private val connectDog = Runnable {
        if (phase == Phase.CONNECTING) {
            token++
            finish("fail", "Pairing berhasil, tetapi belum tersambung. Matikan lalu nyalakan Wireless debugging, kemudian tekan Wireless Debugging di Blaze Core lagi.")
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (i?.action) {
            ACTION_BEGIN -> startSession()
            ACTION_CODE -> submit(i?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(KEY_CODE)?.toString().orEmpty())
            ACTION_CANCEL -> cancel()
            ACTION_DISMISSED -> dismissed()
            else -> if (phase == Phase.IDLE) stopSelf(startId)
        }
        return Service.START_NOT_STICKY
    }

    // ---------------------------------------------------------------- alur

    private fun startSession() {
        if (phase != Phase.IDLE) { startFg(current()); return }          // tombol ditekan lagi saat sesi berjalan
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            finish("fail", "Tidak didukung \u00b7 Wireless Debugging membutuhkan Android 11 atau lebih baru.")
            return
        }
        if (WirelessAdb.isConnected()) {
            PerfMonitorService.shell = ShellHub
            if (!AdbState.ok) AdbState.set(true)
            finish("ok", "Connected \u00b7 Wireless Debugging sudah tersambung ke Blaze Core.")
            return
        }
        token++
        phase = Phase.WAITING
        pairPort = 0; pairHost = null; lastError = null
        hint = "Menunggu layar kode pairing\u2026"
        WirelessState.set("wait")
        startFg(waiting(alert = true))
        armWait()
        val app = applicationContext
        io.execute { WirelessAdb.warmUp(app) }           // kunci RSA siap sebelum kode diketik
        finder?.stop()
        finder = MdnsFinder(this, "_adb-tls-pairing._tcp",
            onFound = { host, port -> onPairingFound(host, port) },
            onLost = { onPairingLost() },
            onError = { onDiscoveryError() }
        ).also { it.start() }
    }

    private fun onPairingFound(host: String?, port: Int) {
        pairHost = host; pairPort = port
        hint = "\u2713 Layar kode pairing terdeteksi. Ketik kodenya sekarang."
        if (phase == Phase.WAITING) post(waiting(alert = false))
    }

    private fun onPairingLost() {
        pairPort = 0
        hint = "Layar kode pairing ditutup. Buka lagi \u201cPasangkan perangkat dengan kode pairing\u201d."
        if (phase == Phase.WAITING) post(waiting(alert = false))
    }

    private fun onDiscoveryError() {
        hint = "Tidak bisa mencari layar kode pairing. Pastikan Wi-Fi tersambung."
        if (phase == Phase.WAITING) post(waiting(alert = false))
    }

    private fun submit(raw: String) {
        if (phase != Phase.WAITING) { if (phase != Phase.IDLE) post(current()) else stopSelf(lastStartId); return }
        val code = raw.filter { it.isDigit() }
        if (code.length != 6) { retry("Kode harus 6 digit angka. Masukkan ulang kode pairing."); return }
        val port = pairPort
        if (port <= 0) {
            retry("Layar kode pairing belum terbuka. Di Wireless debugging pilih \u201cPasangkan perangkat dengan kode pairing\u201d, lalu masukkan kodenya.")
            return
        }
        val t = ++token
        phase = Phase.PAIRING
        WirelessState.set("pairing")
        main.removeCallbacks(waitTimeout)
        main.postDelayed(pairDog, PAIR_TIMEOUT_MS)
        post(busy("Memasangkan\u2026 Biarkan layar kode pairing tetap terbuka."))
        val app = applicationContext
        val found = pairHost
        io.execute {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WirelessAdb.pair(app, hostCandidates(found), port, code)
                    else WirelessAdb.PairResult.REJECTED
            main.post { if (t == token && phase == Phase.PAIRING) onPaired(r) }
        }
    }

    private fun onPaired(r: WirelessAdb.PairResult) {
        main.removeCallbacks(pairDog)
        when (r) {
            WirelessAdb.PairResult.OK -> startConnect()
            WirelessAdb.PairResult.UNREACHABLE ->
                retry("Tidak bisa menghubungi layar kode pairing. Pastikan layar itu masih terbuka, lalu masukkan kode lagi.")
            WirelessAdb.PairResult.REJECTED ->
                retry("Pairing gagal: kode salah atau layar kode pairing sudah ditutup. Masukkan kode yang tampil sekarang.")
        }
    }

    private fun startConnect() {
        finder?.stop(); finder = null                    // layanan pairing sudah tidak diperlukan
        val t = ++token
        phase = Phase.CONNECTING
        WirelessState.set("connecting")
        main.postDelayed(connectDog, CONNECT_TIMEOUT_MS)
        post(busy("Pairing berhasil. Menyambungkan ke Wireless Debugging\u2026"))
        val app = applicationContext
        io.execute {
            val m = WirelessAdb.connect(app)
            main.post {
                if (m != null && t == token && phase == Phase.CONNECTING) { main.removeCallbacks(connectDog); onConnected(m) }
                else if (m != null) { if (phase == Phase.IDLE) WirelessAdb.discard(m) }     // sesi sudah dibatalkan
                else if (t == token && phase == Phase.CONNECTING) {
                    main.removeCallbacks(connectDog)
                    finish("fail", "Pairing berhasil, tetapi belum tersambung. Matikan lalu nyalakan Wireless debugging, kemudian tekan Wireless Debugging di Blaze Core lagi.")
                }
            }
        }
    }

    private fun onConnected(m: PxAdbManager) {
        WirelessAdb.attach(m)
        WirelessAdb.markPaired(applicationContext)         // kunci dikenali Android: berikutnya bisa tersambung ulang otomatis
        PerfMonitorService.shell = ShellHub              // FPS & perintah sistem kini bisa jalan lewat ADB
        AdbState.set(true)                               // status akses: Penuh (LV3) + halaman web diberi tahu
        finish("ok", "Connected \u00b7 Perangkat tersambung ke Blaze Core lewat Wireless Debugging.")
    }

    /** Gagal tetapi bisa dicoba lagi tanpa memulai ulang (kode salah, layar kode tertutup): kolom kode tetap ada. */
    private fun retry(msg: String) {
        phase = Phase.WAITING
        lastError = msg
        WirelessState.set("fail")
        post(waiting(alert = true))
        armWait()
    }

    private fun cancel() {
        if (phase == Phase.IDLE) { stopSelf(lastStartId); return }
        finish("cancel", "Dibatalkan \u00b7 Proses Wireless Debugging dihentikan. Tekan Wireless Debugging di Blaze Core untuk memulai lagi.", 30_000L)
    }

    /** Pengguna menggeser notifikasi sampai hilang (Android 14+ mengizinkannya): hentikan sesi tanpa notifikasi baru. */
    private fun dismissed() {
        if (phase == Phase.IDLE) { stopSelf(lastStartId); return }
        endSession()
        WirelessState.set("cancel")
        stopForeground(Service.STOP_FOREGROUND_REMOVE); isFg = false
        stopSelf(lastStartId)
    }

    /** Akhiri sesi dengan status akhir; notifikasi dilepas dari foreground lalu diganti notifikasi status yang bisa digeser. */
    private fun finish(state: String, text: String, timeoutMs: Long = 60_000L) {
        endSession()
        WirelessState.set(state)
        val n = result(text, timeoutMs)
        if (!isFg) startFg(n)                            // wajib setelah startForegroundService, walau langsung selesai
        stopForeground(Service.STOP_FOREGROUND_DETACH); isFg = false
        post(n)
        stopSelf(lastStartId)
    }

    private fun endSession() {
        token++
        phase = Phase.IDLE
        main.removeCallbacks(waitTimeout); main.removeCallbacks(pairDog); main.removeCallbacks(connectDog)
        finder?.stop(); finder = null
    }

    private fun armWait() { main.removeCallbacks(waitTimeout); main.postDelayed(waitTimeout, WAIT_TIMEOUT_MS) }

    /** 127.0.0.1 (cara yang dipakai Shizuku), lalu alamat hasil mDNS hanya bila benar milik HP ini. */
    private fun hostCandidates(found: String?): List<String> {
        val l = arrayListOf("127.0.0.1")
        if (found != null && found != "127.0.0.1" && isOwnAddress(found)) l.add(found)
        return l
    }

    private fun isOwnAddress(h: String): Boolean = try {
        NetworkInterface.getByInetAddress(InetAddress.getByName(h)) != null
    } catch (e: Exception) { false }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        finder?.stop(); finder = null
        io.shutdown()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- notifikasi native

    private fun nm(): NotificationManager = getSystemService(NotificationManager::class.java)
    private fun post(n: Notification) { nm().notify(NID, n) }

    private fun startFg(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NID, n)
        isFg = true
    }

    private fun current(): Notification = when (phase) {
        Phase.PAIRING -> busy("Memasangkan\u2026 Biarkan layar kode pairing tetap terbuka.")
        Phase.CONNECTING -> busy("Pairing berhasil. Menyambungkan ke Wireless Debugging\u2026")
        else -> waiting(alert = false)
    }

    private fun svc(code: Int, action: String, mutable: Boolean = false): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, WirelessPairingService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
    )

    private fun base(): NotificationCompat.Builder {
        ensureChannel(this)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_blaze)                                    // huruf B Blaze Core
            .setColor(ContextCompat.getColor(this, R.color.blaze_notif))
            .setContentTitle(TITLE)
            .setContentIntent(openAppIntent(this))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(true)
    }

    private fun openAction() = NotificationCompat.Action.Builder(0, "Buka Blaze Core", openAppIntent(this)).build()
    private fun cancelAction() = NotificationCompat.Action.Builder(0, "Batal", svc(4, ACTION_CANCEL)).build()

    /** Menunggu kode: isi notifikasi + kolom ketik 6 digit (RemoteInput). */
    private fun waiting(alert: Boolean): Notification {
        val first = lastError ?: MSG_WAIT
        // Teks utama selalu "Ketik kode dari ..."; bila ada galat, galatnya ditaruh di atasnya.
        val big = (lastError?.let { it + "\n\n" } ?: "") + MSG_WAIT + "\n" + hint
        val input = RemoteInput.Builder(KEY_CODE).setLabel("Kode pairing 6 digit").build()
        val enter = NotificationCompat.Action.Builder(0, "Masukkan kode", svc(3, ACTION_CODE, mutable = true))
            .addRemoteInput(input).setAllowGeneratedReplies(false).build()
        return base().setContentText(first)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(!alert)
            .setDeleteIntent(svc(5, ACTION_DISMISSED))
            .addAction(enter).addAction(openAction()).addAction(cancelAction())
            .build()
    }

    /** Memasangkan / menyambungkan: progres tanpa kolom ketik (menghindari kode dikirim dua kali). */
    private fun busy(text: String): Notification = base().setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setOngoing(true).setAutoCancel(false).setProgress(0, 0, true)
        .setDeleteIntent(svc(5, ACTION_DISMISSED))
        .addAction(openAction()).addAction(cancelAction())
        .build()

    /** Status akhir (Connected / gagal / dibatalkan / tidak didukung): bisa digeser, hilang sendiri setelah beberapa saat. */
    private fun result(text: String, timeoutMs: Long): Notification = base().setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setOngoing(false).setAutoCancel(true).setOnlyAlertOnce(false)
        .setTimeoutAfter(timeoutMs)
        .addAction(openAction())
        .build()
}
