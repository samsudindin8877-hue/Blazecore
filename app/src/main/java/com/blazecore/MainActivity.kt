package com.blazecore

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.blazecore.adb.AdbShell
import com.blazecore.adb.AdbState
import com.blazecore.adb.ShizukuHelper
import com.blazecore.adb.WirelessAdb
import com.blazecore.adb.WirelessDebug
import com.blazecore.adb.XLabsAccess
import com.blazecore.adb.AdbTcp
import com.blazecore.adb.ShellHub
import com.blazecore.perf.Feature
import com.blazecore.perf.PerfMonitorService
import com.blazecore.adb.WirelessPairingService
import com.blazecore.adb.WirelessState
import com.blazecore.logo.LogoSplash
import com.blazecore.perf.BlazeBridge
import com.blazecore.perf.DisplayCtl

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val ui = Handler(Looper.getMainLooper())
    private var resumed = false
    // Logo BLAZE CORE native (layar pembuka). null bila "Hapus animasi" aktif atau sudah selesai dilepas.
    @Volatile private var splash: LogoSplash? = null
    // true selama Game Space terbuka: status bar + navigation bar disembunyikan (immersive fullscreen)
    private var isGameSpaceActive = false
    // Inset terakhir (px CSS): atas, kanan, bawah, kiri
    private var insets = floatArrayOf(0f, 0f, 0f, 0f)
    // Permintaan dari notifikasi Wireless Debugging ("Buka Blaze Core"): buka halaman Wireless setelah halaman web siap.
    private var pendingOpenWireless = false
    private var pageReady = false

    /**
     * Tiap 2 dtk selama layar tampil: cek ulang Shizuku, buktikan Wireless Debugging masih hidup, sambung ulang otomatis bila
     * terputus (hanya bila sudah pernah dipasangkan dan Wireless Debugging masih menyala), hentikan Pemantauan ROG bila akses
     * X-Labs hilang, lalu beri tahu halaman supaya status X-Labs ikut terbuka / tertutup.
     */
    private val shizukuPoll = object : Runnable {
        override fun run() {
            if (!resumed) return
            ShizukuHelper.refresh()
            val app = applicationContext
            kotlin.concurrent.thread {
                XLabsAccess.heartbeat()
                if (AdbState.ok && !XLabsAccess.wireless() && AdbTcp.shell("echo 1") == null) AdbState.set(false)
                val ws = WirelessState.value
                if (!XLabsAccess.wireless() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    ws != "wait" && ws != "pairing" && ws != "connecting" &&
                    WirelessAdb.wasPaired(app) && WirelessAdb.systemEnabled(app) && WirelessAdb.reconnectOnce(app)) {
                    PerfMonitorService.shell = ShellHub
                    AdbState.set(true)
                    WirelessState.set("ok")
                }
                if (!XLabsAccess.unlocked() && PerfMonitorService.running)
                    runCatching { app.startService(Intent(app, PerfMonitorService::class.java).setAction(PerfMonitorService.ACTION_STOP)) }
                runOnUiThread { if (::web.isInitialized) web.evaluateJavascript("window.PXACT&&PXACT.sync()", null) }
            }
            if (::web.isInitialized) web.evaluateJavascript("window.PXACT&&PXACT.sync()", null)
            ui.postDelayed(this, 2000)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Layar penuh (edge-to-edge): konten menggambar sampai di bawah status bar / navigation bar / poni.
        // Batas aman dikirim ke halaman web sebagai --sat/--sar/--sab/--sal sehingga tidak ada elemen terpotong.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.decorView.setBackgroundColor(Color.parseColor("#0b0c0f"))

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0b0c0f"))
            settings.javaScriptEnabled = true
            // Wajib agar <meta viewport width=360> dihormati: halaman diskalakan turun saat DPI besar membuat layar < 360dp (lihat pxFitVp di index.html)
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = false
            settings.domStorageEnabled = true          // localStorage (pengaturan tersimpan)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (r.url.scheme == "file") return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, r.url)) }   // tautan luar -> browser
                    return true
                }
                // Halaman web sudah tampil: mulai hitung mundur memudarnya logo native.
                override fun onPageCommitVisible(v: WebView, url: String) { splash?.start() }
                override fun onPageFinished(v: WebView, url: String) { pushInsets(); push(); pushMotion(); splash?.start(); pageReady = true; openWirelessIfRequested() }
                // Renderer WebView dimatikan sistem (RAM tipis): bangun ulang layar, jangan ikut menutup aplikasi.
                override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
                    ui.post { if (!isFinishing) recreate() }
                    return true
                }
            }
            addJavascriptInterface(BlazeBridge(this@MainActivity), "BlazeCore")
        }
        setContentView(web)

        // Logo native di atas WebView selama halaman dimuat (menggantikan splash logo versi web).
        // Harus terpasang sebelum loadUrl: halaman menanyakan BlazeCore.nativeSplash() saat dibuka.
        if (!BlazeBridge.isMotionReduced(this) && BlazeBridge.introEnabled(this)) splash = LogoSplash(this).also { it.attach() }

        ViewCompat.setOnApplyWindowInsetsListener(web) { v, wi ->
            val bars = wi.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or
                WindowInsetsCompat.Type.ime()
            )
            val d = resources.displayMetrics.density
            insets = floatArrayOf(bars.top / d, bars.right / d, bars.bottom / d, bars.left / d)
            pushInsets()
            WindowInsetsCompat.CONSUMED
        }

        AdbState.listener = { s -> runOnUiThread { web.evaluateJavascript("window.pxAdb&&pxAdb('$s')", null) } }
        ShizukuHelper.listener = { on -> runOnUiThread { web.evaluateJavascript("window.pxShz&&pxShz($on)", null) } }
        // Smart DPI Custom: hasil baca/terapkan resolusi + DPI dikirim ke halaman (JSON = literal objek JS)
        DisplayCtl.listener = { json -> runOnUiThread { if (::web.isInitialized) web.evaluateJavascript("window.pxDisp&&pxDisp($json)", null) } }
        // Status proses Wireless Debugging (menunggu kode / memasangkan / tersambung / gagal / dibatalkan) -> label di halaman
        WirelessState.listener = { s -> runOnUiThread { if (::web.isInitialized) web.evaluateJavascript("window.pxWl&&pxWl('$s')", null) } }
        // Hasil fitur X-Labs (Go Phone, Bersihkan Cache, ...) -> toast + toggle halaman
        Feature.listener = { json -> runOnUiThread { if (::web.isInitialized) web.evaluateJavascript("window.pxFeat&&pxFeat($json)", null) } }
        pendingOpenWireless = intent?.getStringExtra(WirelessPairingService.EXTRA_OPEN) == WirelessPairingService.OPEN_WIRELESS
        ShizukuHelper.register()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        web.loadUrl("file:///android_asset/index.html")
    }

    /** Aksi "Buka Blaze Core" pada notifikasi Wireless Debugging saat aplikasi sudah berjalan. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getStringExtra(WirelessPairingService.EXTRA_OPEN) == WirelessPairingService.OPEN_WIRELESS) {
            pendingOpenWireless = true
            openWirelessIfRequested()
        }
    }

    private fun openWirelessIfRequested() {
        if (!pendingOpenWireless || !pageReady || !::web.isInitialized) return
        pendingOpenWireless = false
        intent?.removeExtra(WirelessPairingService.EXTRA_OPEN)          // jangan terulang saat Activity dibuat ulang
        ui.postDelayed({ if (::web.isInitialized) web.evaluateJavascript("window.pxOpenWireless&&pxOpenWireless()", null) }, 350)
    }

    /** Izin notifikasi Android 13+ untuk fitur Wireless Debugging (diminta saat tombolnya ditekan). */
    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), WirelessDebug.REQ_NOTIF)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == WirelessDebug.REQ_NOTIF)
            WirelessDebug.onPermissionResult(this, grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
    }

    /** Dipakai BlazeBridge.nativeSplash(): true bila logo native yang menangani layar pembuka. */
    fun hasNativeSplash(): Boolean = splash != null

    /** Dipanggil dari BlazeBridge saat Game Space dibuka/ditutup. */
    fun setGameImmersive(on: Boolean) {
        isGameSpaceActive = on
        if (on) enterGameSpaceFullscreen() else exitGameSpaceFullscreen()
    }

    private fun enterGameSpaceFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun exitGameSpaceFullscreen() {
        WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    // Sistem bisa memunculkan bar lagi setelah dialog/notifikasi: sembunyikan kembali.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isGameSpaceActive) enterGameSpaceFullscreen()
    }

    private fun pushInsets() {
        if (!::web.isInitialized) return
        val (t, r, b, l) = insets.toList()
        // Lebar layar dalam dp (berubah saat DPI diganti): halaman menskalakan diri bila < 360dp
        val d = resources.displayMetrics.density
        val wdp = if (web.width > 0) web.width / d else resources.configuration.screenWidthDp.toFloat()
        web.evaluateJavascript("window.pxFitVp&&pxFitVp($wdp);window.pxInsets&&pxInsets($t,$r,$b,$l)", null)
    }

    /** Kirim status "Hapus animasi" Android ke halaman (Reduce Motion). */
    private fun pushMotion() {
        if (!::web.isInitialized) return
        web.evaluateJavascript("window.pxReduce&&pxReduce(${BlazeBridge.isMotionReduced(this)})", null)
    }

    private fun push() {
        web.evaluateJavascript("window.pxShz&&pxShz(BlazeCore.shizukuActive());window.pxAdb&&pxAdb(BlazeCore.adbStatus());window.pxPerm&&pxPerm(BlazeCore.perms());window.pxWl&&pxWl(BlazeCore.wlState());window.pxDpiSync&&pxDpiSync()", null)
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)      // rotasi / lipat-buka / split-screen: WebView otomatis menyesuaikan ukuran
        if (::web.isInitialized) ViewCompat.requestApplyInsets(web)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (isGameSpaceActive) enterGameSpaceFullscreen()
        ShizukuHelper.refresh()
        if (::web.isInitialized) { push(); pushMotion(); ViewCompat.requestApplyInsets(web) }
        ui.removeCallbacks(shizukuPoll); ui.postDelayed(shizukuPoll, 2000)
    }

    override fun onPause() { resumed = false; ui.removeCallbacks(shizukuPoll); super.onPause() }

    // Layar tidak terlihat: hentikan timer/animasi WebView supaya tidak memakai CPU & baterai di latar belakang.
    // Memakai onStop/onStart (bukan onPause) agar mode split-screen Android 8-9 tetap berjalan.
    override fun onStart() {
        super.onStart()
        if (::web.isInitialized) { web.onResume(); web.resumeTimers() }
    }

    override fun onStop() {
        // bar sistem dipulihkan saat aplikasi ditinggalkan (flag immersive dipertahankan; onWindowFocusChanged menyembunyikannya lagi saat kembali)
        if (isGameSpaceActive) WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        if (::web.isInitialized) { web.onPause(); web.pauseTimers() }
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("(window.pxBack&&pxBack())===true") { r -> if (r != "true") finish() }
    }

    override fun onDestroy() {
        ShizukuHelper.unregister()
        // lepas referensi ke Activity & bebaskan WebView (hindari memory leak)
        AdbState.listener = null
        ShizukuHelper.listener = null
        DisplayCtl.listener = null
        WirelessState.listener = null
        Feature.listener = null
        ui.removeCallbacksAndMessages(null)
        splash?.release(); splash = null
        if (::web.isInitialized) {
            web.stopLoading()
            (web.parent as? android.view.ViewGroup)?.removeView(web)
            web.removeJavascriptInterface("BlazeCore")
            web.destroy()
        }
        super.onDestroy()
    }
}
