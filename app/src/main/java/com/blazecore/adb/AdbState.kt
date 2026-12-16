package com.blazecore.adb

/** Status akses: "limited" (Terbatas) atau "ok" (Penuh). Activity memasang listener untuk memberi tahu halaman web. */
object AdbState {
    @Volatile var ok = false
    var listener: ((String) -> Unit)? = null
    fun set(v: Boolean) { ok = v; listener?.invoke(if (v) "ok" else "limited") }
}
