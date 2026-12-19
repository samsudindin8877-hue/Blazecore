package com.blazecore.perf

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/** Lama main game (menit) dari UsageStats Android. Butuh izin "Akses Penggunaan" yang diaktifkan pengguna. */
object PlayTime {
    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** -1 = izin belum diberikan; selain itu total menit (0 jika belum pernah main). */
    fun minutes(ctx: Context, pkgs: List<String>): Int {
        if (!hasAccess(ctx)) return -1
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val map = usm.queryAndAggregateUsageStats(end - 365L * 86_400_000L, end)
        return (pkgs.sumOf { map[it]?.totalTimeInForeground ?: 0L } / 60_000L).toInt()
    }

    /** Satu kali query untuk semua aplikasi: paket -> total ms di foreground (365 hari). Kosong bila izin belum ada. */
    fun minutesMap(ctx: Context): Map<String, Long> {
        if (!hasAccess(ctx)) return emptyMap()
        return try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            usm.queryAndAggregateUsageStats(end - 365L * 86_400_000L, end).mapValues { it.value.totalTimeInForeground }
        } catch (e: Exception) { emptyMap() }
    }

    /** Waktu terakhir (ms epoch) salah satu paket dipakai; 0 bila belum pernah / izin belum ada. Dipakai mengurutkan "Baru Dimainkan". */
    fun lastUsed(ctx: Context, pkgs: List<String>): Long {
        if (!hasAccess(ctx)) return 0L
        return try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val map = usm.queryAndAggregateUsageStats(end - 365L * 86_400_000L, end)
            pkgs.maxOfOrNull { map[it]?.lastTimeUsed ?: 0L } ?: 0L
        } catch (e: Exception) { 0L }
    }
}
