package com.blazecore.logo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Logo BLAZE CORE (combination mark) yang digambar native lewat Canvas, tanpa WebView dan tanpa bitmap.
 *
 * - Vektor murni: selalu tajam di semua resolusi / density / ukuran layar.
 * - 3 lapis warna terpisah (simbol B, tulisan GAME TOOLS, tulisan BLAZE CORE), sama seperti logo di halaman web.
 * - Tidak ada animasi di dalam view ini; path dihitung ulang hanya saat ukuran berubah, jadi onDraw tidak
 *   mengalokasikan objek. Animasi (fade / scale) dilakukan dari luar lewat properti view (alpha, scaleX/Y).
 */
class BlazeLogoView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    companion object {
        const val VIEW_W = 1468f
        const val VIEW_H = 404f
        /** lebar bawaan bila tidak dibatasi (dp), sama dengan logo_combination.xml */
        private const val DEFAULT_WIDTH_DP = 220f

        private val symSrc: Path by lazy(LazyThreadSafetyMode.PUBLICATION) { parse(LogoPaths.SYM) }
        private val tagSrc: Path by lazy(LazyThreadSafetyMode.PUBLICATION) { parse(LogoPaths.TAG) }
        private val nameSrc: Path by lazy(LazyThreadSafetyMode.PUBLICATION) { parse(LogoPaths.NAME) }

        /** Parser path SVG minimal: hanya M/Z (huruf besar) + pasangan koordinat, cukup untuk logo ini. */
        internal fun parse(d: String): Path {
            val p = Path()
            p.fillType = Path.FillType.EVEN_ODD
            var i = 0
            val n = d.length
            var first = true          // koordinat pertama setelah M = moveTo, berikutnya = lineTo implisit
            var haveX = false
            var x = 0f
            while (i < n) {
                val ch = d[i]
                when {
                    ch == 'M' -> { first = true; haveX = false; i++ }
                    ch == 'Z' || ch == 'z' -> { p.close(); i++ }
                    ch == ' ' || ch == ',' -> i++
                    else -> {
                        var j = i
                        while (j < n && (d[j].isDigit() || d[j] == '.' || d[j] == '-' || d[j] == '+')) j++
                        if (j == i) { i++; continue }       // karakter tak dikenal: lewati
                        val v = d.substring(i, j).toFloat()
                        i = j
                        if (!haveX) { x = v; haveX = true }
                        else {
                            if (first) { p.moveTo(x, v); first = false } else p.lineTo(x, v)
                            haveX = false
                        }
                    }
                }
            }
            return p
        }
    }

    private val symOut = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val tagOut = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val nameOut = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val matrix = Matrix()

    private val symPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init {
        setColors(LogoStyle.DEF_SYM, LogoStyle.DEF_TAG, LogoStyle.DEF_NAME)
        if (contentDescription == null) contentDescription = "Blaze Core"
    }

    /** Warna tiap lapis (ARGB). Tag boleh punya alpha (versi "otomatis" memakai putih 78%). */
    fun setColors(sym: Int, tag: Int, name: Int) {
        if (symPaint.color == sym && tagPaint.color == tag && namePaint.color == name) return
        symPaint.color = sym
        tagPaint.color = tag
        namePaint.color = name
        invalidate()
    }

    fun setColors(c: LogoColors): Unit = setColors(c.sym, c.tag, c.name)

    /** true = view dirender sekali ke layer GPU (dipakai selama animasi alpha/scale agar hanya compositor yang bekerja). */
    fun cacheAsLayer(on: Boolean) = setLayerType(if (on) LAYER_TYPE_HARDWARE else LAYER_TYPE_NONE, null)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val wSize = MeasureSpec.getSize(widthMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)
        val ratio = VIEW_H / VIEW_W
        val defW = DEFAULT_WIDTH_DP * resources.displayMetrics.density

        var w = when (wMode) {
            MeasureSpec.EXACTLY -> wSize.toFloat()
            MeasureSpec.AT_MOST -> min(defW, wSize.toFloat())
            else -> defW
        }
        var h = w * ratio
        if (hMode == MeasureSpec.EXACTLY) {
            h = hSize.toFloat()
            if (wMode != MeasureSpec.EXACTLY) w = h / ratio
        } else if (hMode == MeasureSpec.AT_MOST && h > hSize) {
            h = hSize.toFloat()
            if (wMode != MeasureSpec.EXACTLY) w = h / ratio
        }
        setMeasuredDimension(w.roundToInt(), h.roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val availW = (w - paddingLeft - paddingRight).coerceAtLeast(1).toFloat()
        val availH = (h - paddingTop - paddingBottom).coerceAtLeast(1).toFloat()
        val s = min(availW / VIEW_W, availH / VIEW_H)
        val dx = paddingLeft + (availW - VIEW_W * s) / 2f
        val dy = paddingTop + (availH - VIEW_H * s) / 2f
        matrix.setScale(s, s)
        matrix.postTranslate(dx, dy)
        build(symSrc, symOut)
        build(tagSrc, tagOut)
        build(nameSrc, nameOut)
    }

    private fun build(src: Path, dst: Path) {
        dst.reset()
        src.transform(matrix, dst)
        dst.fillType = Path.FillType.EVEN_ODD
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(symOut, symPaint)
        canvas.drawPath(tagOut, tagPaint)
        canvas.drawPath(nameOut, namePaint)
    }
}
