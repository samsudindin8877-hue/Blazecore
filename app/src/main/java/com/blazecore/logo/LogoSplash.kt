package com.blazecore.logo

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import com.blazecore.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Layar pembuka native: animasi logo BLAZE CORE (res/raw/blaze_intro.mp4) diputar sekali di tengah layar HITAM.
 * Berada di atas WebView (tidak menerima sentuhan). Setelah animasi selesai DAN halaman web sudah tampil,
 * layar bertahan sebentar di frame terakhir (logo lengkap), lalu seluruh layar memudar dan dilepas dari tampilan.
 *
 * Video sudah berlatar hitam murni (hasil chroma key dari video hijau, tanpa audio) dan dipotong rapat di sekitar logo,
 * jadi menyatu dengan layar hitam. Dipasang lewat TextureView supaya fade-out (alpha/scale) berjalan halus.
 * Dilewati bila "Hapus animasi" Android aktif (diatur di MainActivity, sama seperti splash web).
 * Bila video gagal diputar (codec/berkas bermasalah) layar hitam langsung dianggap selesai: aplikasi tetap terbuka normal.
 */
class LogoSplash(private val activity: Activity) {

    private companion object {
        const val HOLD_MS = 350L            // jeda di frame terakhir sebelum memudar
        const val OUT_MS = 413L
        const val SAFETY_MS = 8000L         // jaring pengaman bila halaman/video tak kunjung selesai

        // Ukuran video (px) hasil encode: dipakai untuk menjaga rasio tampilan.
        const val VIDEO_W = 1250f
        const val VIDEO_H = 480f

        // Ukuran logo di layar: lebar area video = 70% sisi terpendek layar (logo sendiri ±96% dari area itu), maks 440dp.
        // Ubah SIZE_FRACTION untuk memperbesar / memperkecil (0,60 lebih kecil, 0,80 lebih besar).
        const val SIZE_FRACTION = 0.70f
        const val MAX_DP = 440f
    }

    private val ui = Handler(Looper.getMainLooper())
    private val layout = SplashLayout(activity) { onVideoEnded() }
    private var pageShown = false
    private var videoEnded = false
    private var fadeScheduled = false
    private var done = false
    private val safety = Runnable { pageShown = true; videoEnded = true; maybeFade() }
    private val fade = Runnable { fadeOut() }

    /** Pasang di atas konten. Panggil setelah setContentView() dan sebelum memuat halaman web. */
    fun attach() {
        activity.addContentView(layout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        ui.postDelayed(safety, SAFETY_MS)
    }

    /** Dipanggil saat halaman web sudah tampil (onPageCommitVisible / onPageFinished). Aman dipanggil berulang. */
    fun start() {
        if (done) return
        pageShown = true
        maybeFade()
    }

    private fun onVideoEnded() {
        if (done) return
        videoEnded = true
        maybeFade()
    }

    /** Memudar hanya setelah KEDUANYA siap: animasi selesai dan halaman web tampil. */
    private fun maybeFade() {
        if (done || fadeScheduled || !pageShown || !videoEnded) return
        fadeScheduled = true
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
        layout.stopVideo()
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

    private class SplashLayout(ctx: Context, private val onEnded: () -> Unit) :
        FrameLayout(ctx), TextureView.SurfaceTextureListener {

        private val video = TextureView(ctx)
        private val easeOut = PathInterpolator(0.4f, 0f, 0.2f, 1f)
        private val easeIn = PathInterpolator(0.22f, 1f, 0.36f, 1f)
        private var player: MediaPlayer? = null
        private var surface: Surface? = null
        private var ended = false

        init {
            setBackgroundColor(Color.BLACK)
            // overlay murni: tidak mengambil sentuhan / fokus, tidak dibaca TalkBack
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            video.surfaceTextureListener = this
            addView(video, LayoutParams(1, 1, Gravity.CENTER))
        }

        /** Area video di tengah layar: lebar = SIZE_FRACTION x sisi terpendek (maks MAX_DP), tinggi mengikuti rasio video. */
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = MeasureSpec.getSize(heightMeasureSpec)
            val vw = min(min(w, h) * SIZE_FRACTION, MAX_DP * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
            val vh = (vw * VIDEO_H / VIDEO_W).roundToInt().coerceAtLeast(1)
            val lp = video.layoutParams
            lp.width = vw
            lp.height = vh
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        // ---- pemutaran video ----

        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
            if (ended || player != null) return
            try {
                val mp = MediaPlayer()
                player = mp
                resources.openRawResourceFd(R.raw.blaze_intro).use { afd ->
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                val s = Surface(st)
                surface = s
                mp.setSurface(s)
                mp.setVolume(0f, 0f)                 // video memang tanpa audio
                mp.isLooping = false
                mp.setOnPreparedListener { it.start() }
                mp.setOnCompletionListener { finishVideo() }
                mp.setOnErrorListener { _, _, _ -> finishVideo(); true }
                mp.prepareAsync()
            } catch (e: Exception) {
                finishVideo()
            }
        }

        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            stopVideo()
            finishVideo()
            return true
        }

        private fun finishVideo() {
            if (ended) return
            ended = true
            onEnded()
        }

        /** Bebaskan MediaPlayer + Surface. Aman dipanggil berulang. */
        fun stopVideo() {
            val mp = player
            player = null
            if (mp != null) {
                try {
                    mp.setOnPreparedListener(null)
                    mp.setOnCompletionListener(null)
                    mp.setOnErrorListener(null)
                    mp.release()
                } catch (e: Exception) {}
            }
            surface?.release()
            surface = null
        }

        // ---- animasi keluar ----

        fun playOut(ms: Long, end: () -> Unit) {
            animate().cancel()
            video.animate().cancel()
            video.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(ms).setInterpolator(easeIn).start()
            animate().alpha(0f).setDuration(ms).setInterpolator(easeOut).withLayer().withEndAction(Runnable { end() }).start()
        }

        fun cancel() {
            animate().cancel()
            video.animate().cancel()
            ended = true
            stopVideo()
        }
    }
}
