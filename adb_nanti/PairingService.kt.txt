package com.blazecore.adb

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.blazecore.R   // <- ganti dengan package R aplikasimu
import com.blazecore.perf.PerfMonitorService
import kotlin.concurrent.thread

/**
 * Alur aktivasi:
 * 1 Wi-Fi tersambung -> 2 ketuk "Buka Wireless Debugging" (langsung ke Opsi Developer) ->
 * 3 nyalakan Wireless debugging + "Sambungkan perangkat dengan kode penyambungan" ->
 * 4 ketik 6 digit kode di notifikasi, ketuk Pasangkan (layar kode tetap terbuka).
 */
class PairingService : Service() {
    companion object {
        const val ACTION_BEGIN = "px.adb.BEGIN"; const val ACTION_CODE = "px.adb.CODE"; const val ACTION_STOP = "px.adb.STOP"
        const val KEY_REPLY = "pair_code"
        private const val CH = "px_adb"; private const val NID = 72

        /** Sambung ulang diam-diam (mis. setelah HP restart) — panggil dari Activity.onCreate; tanpa tombol. */
        fun silentReconnect(ctx: Context) {
            val app = ctx.applicationContext
            thread {
                val ok = try { PxAdbManager.get(app).autoConnect(app, 8_000) } catch (e: Exception) { false }
                if (ok) { AdbShell.mgr = PxAdbManager.get(app); PerfMonitorService.shell = ShellHub; AdbState.set(true) }
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var finder: MdnsFinder? = null
    private var host: String? = null
    private var port = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            ACTION_BEGIN -> { fg("Menunggu kode pairing…"); begin() }
            ACTION_CODE -> {
                val code = RemoteInput.getResultsFromIntent(i)?.getCharSequence(KEY_REPLY)?.toString()
                if (code != null) pair(code.filter { it.isDigit() })
            }
            ACTION_STOP -> shutdown()
        }
        return START_NOT_STICKY
    }

    // Langkah 2: langsung ke Opsi Developer di Pengaturan HP
    private fun begin() {
        openDeveloperOptions()
        finder?.stop()
        finder = MdnsFinder(this, "_adb-tls-pairing._tcp") { h, p -> host = h; port = p; main.post { showCodeInput() } }.also { it.start() }
    }

    private fun openDeveloperOptions() {
        val enabled = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val i = if (enabled) Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                else Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)       // Opsi Developer belum aktif -> ke Tentang ponsel
        runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        if (!enabled) main.post { Toast.makeText(this, "Ketuk Nomor build 7 kali untuk mengaktifkan Opsi Developer", Toast.LENGTH_LONG).show() }
    }

    // Langkah 4: kolom kode di notifikasi (RemoteInput)
    private fun showCodeInput() {
        val ri = RemoteInput.Builder(KEY_REPLY).setLabel("Kode pairing 6 digit").build()
        val pi = PendingIntent.getService(this, 3, Intent(this, PairingService::class.java).setAction(ACTION_CODE),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)   // wajib MUTABLE untuk RemoteInput
        val act = NotificationCompat.Action.Builder(0, "Pasangkan", pi).addRemoteInput(ri).build()
        notify(base("Masukkan kode pairing", "Ketik kode 6 digit dari layar Wireless debugging").addAction(act).setOngoing(true))
    }

    private fun pair(code: String) {
        val h = host
        if (h == null || code.length != 6) { notify(base("Kode belum benar", "Ketik 6 digit kode pairing")); return }
        notify(base("Memasangkan…", "Jangan tutup layar kode pairing").setProgress(0, 0, true).setOngoing(true))
        thread {
            val m = PxAdbManager.get(this)
            val paired = try { m.pair(h, port, code) } catch (e: Exception) { false }
            if (!paired) { main.post { showCodeInput() ; notify(base("Gagal memasangkan", "Biarkan layar kode tetap terbuka, lalu ketik ulang")) }; return@thread }
            val ok = try { m.autoConnect(this, 15_000) } catch (e: Exception) { false }   // cari port koneksi lewat mDNS
            main.post { if (ok) done() else notify(base("Terpasang, belum tersambung", "Nyalakan ulang Wireless debugging lalu coba lagi")) }
        }
    }

    private fun done() {
        AdbShell.mgr = PxAdbManager.get(this)
        PerfMonitorService.shell = ShellHub          // FPS & perintah sistem kini bisa jalan
        AdbState.set(true)
        finder?.stop()
        notify(base("Selesai!", "Status akses: Penuh").setOngoing(false))
        stopForeground(STOP_FOREGROUND_DETACH); stopSelf()
    }

    private fun shutdown() { finder?.stop(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { finder?.stop(); super.onDestroy() }

    private fun base(title: String, text: String): NotificationCompat.Builder {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "Aktivasi Blaze Core", NotificationManager.IMPORTANCE_HIGH))
        return NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_pm_cpu).setContentTitle(title).setContentText(text)
    }
    private fun notify(b: NotificationCompat.Builder) = getSystemService(NotificationManager::class.java).notify(NID, b.build())
    private fun fg(text: String) {
        val n = base("Aktivasi Blaze Core", text).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(NID, n)
    }
}
