package com.blazecore.logo

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Layar pembuka native dengan logo BLAZE CORE, menggantikan splash logo di halaman web (#pxsplash).
 * Berada di atas WebView (tidak menerima sentuhan), memudar setelah halaman web tampil, lalu dilepas dari tampilan.
 *
 * Garis waktu meniru splash web lama (0,86 dtk): logo masuk (fade + scale .92 -> 1) saat aplikasi dibuka,
 * bertahan sampai ±0,45 dtk setelah halaman web tampil pertama kali, lalu seluruh layar memudar 0,41 dtk
 * sambil logo sedikit membesar. Hanya alpha/scale pada satu view, tanpa relayout.
 * Dilewati bila "Hapus animasi" Android aktif (sama seperti splash web).
 */
class LogoSplash(private val activity: Activity) {

    private companion object {
        const val BG = "#0D0F12"            // sama dengan --bg halaman web
        const val IN_MS = 258L
        const val HOLD_MS = 447L            // jeda setelah halaman web tampil
        const val OUT_MS = 413L
        const val SAFETY_MS = 3500L         // jaring pengaman bila halaman tak kunjung tampil
    }

    private val ui = Handler(Looper.getMainLooper())
    private val layout = SplashLayout(activity)
    private var started = false
    private var done = false
    private val safety = Runnable { start() }
    private val fade = Runnable { fadeOut() }

    /** Pasang di atas konten. Panggil setelah setContentView() dan sebelum memuat halaman web. */
    fun attach() {
        activity.addContentView(layout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        layout.playIn(IN_MS)
        ui.postDelayed(safety, SAFETY_MS)
    }

    /** Dipanggil saat halaman web sudah tampil (onPageCommitVisible / onPageFinished). Aman dipanggil berulang. */
    fun start() {
        if (started || done) return
        started = true
        ui.removeCallbacks(safety)
        ui.postDelayed(fade, HOLD_MS)
    }

    private fun fadeOut() {
        if (done) return
        layout.playOut(OUT_MS) { remove() }
    }

    private fun remove() {
        if (done) return
        done = true
        ui.removeCallbacksAndMessages(null)
        (layout.parent as? ViewGroup)?.removeView(layout)
    }

    /** Hentikan semua animasi/callback (dipanggil dari onDestroy). */
    fun release() {
        done = true
        ui.removeCallbacksAndMessages(null)
        layout.cancel()
        (layout.parent as? ViewGroup)?.removeView(layout)
    }

    // ---------------------------------------------------------------------------------------------------------

    private class SplashLayout(ctx: Context) : FrameLayout(ctx) {
        private val logo = BlazeLogoView(ctx)
        private val easeIn = PathInterpolator(0.22f, 1f, 0.36f, 1f)
        private val easeOut = PathInterpolator(0.4f, 0f, 0.2f, 1f)

        init {
            setBackgroundColor(Color.parseColor(BG))
            // overlay murni: tidak mengambil sentuhan / fokus, tidak dibaca TalkBack
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            logo.setColors(LogoStyle.read(ctx))
            logo.alpha = 0f
            logo.scaleX = 0.92f
            logo.scaleY = 0.92f
            addView(logo, LayoutParams(1, 1, Gravity.CENTER))
        }

        /** Lebar logo = min(74% lebar, 60% tinggi, 360dp), sama dengan CSS splash web; tinggi mengikuti rasio 1468:404. */
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            val lw = min(min(w * 0.74f, h * 0.60f), 360f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
            val lh = (lw * BlazeLogoView.VIEW_H / BlazeLogoView.VIEW_W).roundToInt().coerceAtLeast(1)
            val lp = logo.layoutParams
            lp.width = lw
            lp.height = lh
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        fun playIn(ms: Long) {
            logo.cacheAsLayer(true)
            logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(ms).setInterpolator(easeIn).start()
        }

        fun playOut(ms: Long, end: () -> Unit) {
            animate().cancel()
            logo.animate().cancel()
            logo.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(ms).setInterpolator(easeIn).start()
            animate().alpha(0f).setDuration(ms).setInterpolator(easeOut).withLayer().withEndAction(Runnable { end() }).start()
        }

        fun cancel() {
            animate().cancel()
            logo.animate().cancel()
        }
    }
}
