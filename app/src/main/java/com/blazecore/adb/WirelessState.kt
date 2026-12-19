package com.blazecore.adb

/**
 * Status proses Wireless Debugging yang sedang berjalan (dikirim ke halaman web lewat window.pxWl):
 * idle, wait (menunggu kode), pairing, connecting, ok (tersambung), fail, cancel.
 * Hanya diubah oleh [WirelessPairingService] dan pemeriksa koneksi di MainActivity.
 */
object WirelessState {
    @Volatile var value: String = "idle"
        private set
    @Volatile var listener: ((String) -> Unit)? = null
    fun set(v: String) { value = v; listener?.invoke(v) }
}
