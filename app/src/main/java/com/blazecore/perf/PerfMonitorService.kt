package com.blazecore.perf

import android.animation.ValueAnimator
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.util.TypedValue
import android.view.*
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.blazecore.R   // <- ganti dengan package R aplikasimu
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class PerfMonitorService : Service() {
    companion object {
        const val ACTION_START = "px.START"; const val ACTION_TOGGLE = "px.TOGGLE"; const val ACTION_STOP = "px.STOP"
        const val EXTRA_JSON = "json"
        private const val CH = "px_perf"; private const val NID = 71
        /** Isi untuk mengaktifkan FPS: PerfMonitorService.shell = RootShell() / implementasi Shizuku */
        @Volatile var shell: ShellRunner? = null
    }

    private lateinit var wm: WindowManager
    private lateinit var cfg: PerfConfig
    private lateinit var reader: PerfReader
    private val h = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val vals = HashMap<String, TextView>()
    private var bar: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var visible = true

    private val tick = object : Runnable {
        override fun run() { update(); h.postDelayed(this, cfg.refreshMs) }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        cfg = PerfConfig.load(this)
        reader = PerfReader(this) { shell }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            ACTION_STOP -> { shutdown(); return START_NOT_STICKY }
            ACTION_TOGGLE -> { visible = !visible; rebuild(); goForeground() }
            else -> {
                i?.getStringExtra(EXTRA_JSON)?.let { runCatching { cfg.merge(JSONObject(it)); cfg.save(this) } }
                visible = true; goForeground(); rebuild()
            }
        }
        return START_STICKY
    }

    private fun goForeground() {
        val n = notif()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NID, n)
    }

    private fun notif(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel(CH, "Performance Monitor", NotificationManager.IMPORTANCE_LOW))
        fun pi(a: String, rc: Int) = PendingIntent.getService(this, rc,
            Intent(this, PerfMonitorService::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_pm_cpu)
            .setContentTitle("Performance Monitor")
            .setContentText(if (visible) "Monitor tampil" else "Monitor disembunyikan")
            .setOngoing(true)
            .addAction(0, if (visible) "Sembunyikan" else "Tampilkan", pi(ACTION_TOGGLE, 1))
            .addAction(0, "Matikan", pi(ACTION_STOP, 2)).build()
    }

    private fun shutdown() {
        h.removeCallbacks(tick); detach()
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() { h.removeCallbacks(tick); detach(); io.shutdownNow(); super.onDestroy() }

    private fun detach() { bar?.let { runCatching { wm.removeView(it) } }; bar = null }

    private fun rebuild() {
        h.removeCallbacks(tick); detach()
        if (!visible) return
        val v = build(); bar = v
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (cfg.locked) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE  // sentuhan tembus ke game
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = cfg.x; y = cfg.y
        }
        params = lp
        wm.addView(v, lp)
        h.post(tick)
    }

    private fun build(): LinearLayout {
        vals.clear()
        val s = cfg.scalePct / 100f
        fun dp(v: Float) = (v * s * resources.displayMetrics.density).toInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8f), dp(6f), dp(14f), dp(6f))
            background = GradientDrawable().apply {            // hitam, 64% (bisa diatur)
                setColor(Color.argb(cfg.opacityPct * 255 / 100, 0, 0, 0)); cornerRadius = dp(14f).toFloat()
            }
        }
        if (!cfg.locked) row.addView(ImageView(this).apply {   // pegangan geser
            setImageResource(R.drawable.ic_pm_move); setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
            background = GradientDrawable().apply {
                setColor(0xFF5A1010.toInt()); cornerRadius = dp(8f).toFloat(); setStroke(dp(1.5f).coerceAtLeast(1), 0x99FFFFFF.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
        })
        fun item(key: String, icon: Int, sample: String) {
            row.addView(ImageView(this).apply {
                setImageResource(icon)
                layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginStart = dp(12f) }
            })
            vals[key] = TextView(this).apply {
                setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; text = "--"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * s); minWidth = paint.measureText(sample).toInt()
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5f) }
            }.also { row.addView(it) }
        }
        if (cfg.cpu) item("cpu", R.drawable.ic_pm_cpu, "100%")
        if (cfg.ram) item("ram", R.drawable.ic_pm_ram, "100%")
        if (cfg.battery) item("bat", R.drawable.ic_pm_bat, "100%")
        if (cfg.temp) item("tmp", R.drawable.ic_pm_temp, "00°C")
        if (cfg.fps) item("fps", R.drawable.ic_pm_fps, "000")
        if (cfg.time) item("time", R.drawable.ic_pm_clock, "00:00:00")

        if (!cfg.locked) row.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val p = params ?: return false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = p.x; oy = p.y }
                    MotionEvent.ACTION_MOVE -> {
                        val dm = resources.displayMetrics
                        p.x = (ox + (e.rawX - sx)).toInt().coerceIn(0, (dm.widthPixels - v.width).coerceAtLeast(0))
                        p.y = (oy + (e.rawY - sy)).toInt().coerceIn(0, (dm.heightPixels - v.height).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                    MotionEvent.ACTION_UP -> { cfg.x = p.x; cfg.y = p.y; cfg.save(this@PerfMonitorService) }
                }
                return true
            }
        })
        return row
    }

    private fun setNum(key: String, v: Int?, suffix: String) {
        val tv = vals[key] ?: return
        if (v == null) { tv.text = "N/A"; tv.tag = null; return }
        val from = (tv.tag as? Int) ?: v
        tv.tag = v
        if (from == v) { tv.text = "$v$suffix"; return }
        ValueAnimator.ofInt(from, v).apply {
            duration = 250
            addUpdateListener { tv.text = "${it.animatedValue}$suffix" }
        }.start()
    }

    private fun update() {
        if (!visible || bar == null) return
        val bi = reader.batteryIntent()
        if (cfg.cpu) setNum("cpu", reader.cpu(), "%")
        if (cfg.ram) setNum("ram", reader.ram(), "%")
        if (cfg.battery) setNum("bat", reader.battery(bi), "%")
        if (cfg.temp) setNum("tmp", reader.tempC(bi), "°C")
        if (cfg.fps) { io.execute { reader.pollFps() }; setNum("fps", reader.fps, "") }
        if (cfg.time) vals["time"]?.text =
            SimpleDateFormat(if (cfg.refreshMs >= 2000) "HH:mm" else "HH:mm:ss", Locale.getDefault()).format(Date())
    }
}
