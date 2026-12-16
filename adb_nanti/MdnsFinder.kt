package com.blazecore.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/** Mencari layanan pairing Wireless Debugging di jaringan Wi-Fi (mDNS: _adb-tls-pairing._tcp). */
class MdnsFinder(ctx: Context, private val type: String, private val onFound: (host: String, port: Int) -> Unit) {
    private val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var running = false

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(si: NsdServiceInfo) {
            @Suppress("DEPRECATION")
            nsd.resolveService(si, object : NsdManager.ResolveListener {
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val h = s.host?.hostAddress ?: return
                    onFound(h, s.port)
                }
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) {}
            })
        }
        override fun onServiceLost(si: NsdServiceInfo) {}
        override fun onDiscoveryStarted(t: String) {}
        override fun onDiscoveryStopped(t: String) {}
        override fun onStartDiscoveryFailed(t: String, c: Int) { running = false }
        override fun onStopDiscoveryFailed(t: String, c: Int) {}
    }

    fun start() { if (!running) { running = true; nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) } }
    fun stop() { if (running) { running = false; runCatching { nsd.stopServiceDiscovery(listener) } } }
}
