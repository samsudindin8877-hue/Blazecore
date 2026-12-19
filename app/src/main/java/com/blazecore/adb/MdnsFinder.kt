package com.blazecore.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper

/**
 * Mencari layanan Wireless Debugging lewat mDNS (mis. "_adb-tls-pairing._tcp": hanya ada selama layar kode pairing tampil).
 * Semua callback dikirim di thread utama. Satu instance = satu sesi pencarian (buat baru setelah [stop]).
 */
class MdnsFinder(
    ctx: Context,
    private val type: String,
    private val onFound: (host: String?, port: Int) -> Unit,
    private val onLost: () -> Unit = {},
    private val onError: (code: Int) -> Unit = {}
) {
    private val nsd = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private var running = false
    private var resolving = false
    private val queue = ArrayDeque<NsdServiceInfo>()

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(si: NsdServiceInfo) {
            main.post { if (running) { queue.addLast(si); pump() } }
        }
        override fun onServiceLost(si: NsdServiceInfo) { main.post { if (running) onLost() } }
        override fun onDiscoveryStarted(t: String) {}
        override fun onDiscoveryStopped(t: String) {}
        override fun onStartDiscoveryFailed(t: String, c: Int) { main.post { running = false; onError(c) } }
        override fun onStopDiscoveryFailed(t: String, c: Int) {}
    }

    // NsdManager hanya boleh me-resolve satu layanan sekali waktu.
    private fun pump() {
        if (!running || resolving) return
        val si = queue.removeFirstOrNull() ?: return
        resolving = true
        resolve(si, 0)
    }

    @Suppress("DEPRECATION")
    private fun resolve(si: NsdServiceInfo, attempt: Int) {
        try {
            nsd.resolveService(si, object : NsdManager.ResolveListener {
                override fun onServiceResolved(s: NsdServiceInfo) {
                    main.post { resolving = false; if (running) onFound(s.host?.hostAddress, s.port); pump() }
                }
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) {
                    main.post {
                        if (code == NsdManager.FAILURE_ALREADY_ACTIVE && attempt < 5 && running) {
                            main.postDelayed({ if (running) resolve(si, attempt + 1) }, 300)
                        } else { resolving = false; pump() }
                    }
                }
            })
        } catch (e: Exception) { resolving = false }
    }

    fun start() {
        if (running) return
        running = true
        try { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
        catch (e: Exception) { running = false; onError(-1) }
    }

    fun stop() {
        if (!running) return
        running = false
        queue.clear(); resolving = false
        main.removeCallbacksAndMessages(null)
        try { nsd.stopServiceDiscovery(listener) } catch (e: Exception) { }
    }
}
