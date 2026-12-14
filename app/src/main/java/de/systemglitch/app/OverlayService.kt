package de.systemglitch.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random

/** Beobachtbarer Zustand für die Oberfläche. */
object OverlayState {
    var running by mutableStateOf(false)
}

/**
 * Overlay-Modus: zeigt die Simulation über allen Apps (TYPE_APPLICATION_OVERLAY).
 * Läuft als sichtbarer Vordergrunddienst mit Benachrichtigung und BEENDEN-Knopf.
 * Keine Accessibility-/Geräteadmin-Rechte, Home/Zurück/Notruf werden nie blockiert.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "de.systemglitch.app.ACTION_STOP"
        private const val CHANNEL = "glitch_sim"
        private const val NOTIF_ID = 666

        private val RED = Color.parseColor("#FF1A1A")
        private val GREEN = Color.parseColor("#00FF41")
        private val GREY = Color.parseColor("#BBBBBB")
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        fun start(ctx: Context) {
            androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fullHandler = Handler(Looper.getMainLooper())
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val sound = SoundEngine()
    private val windows = ArrayList<View>()

    private var images: List<MediaItem> = emptyList()
    private var videos: List<MediaItem> = emptyList()
    private var imgPool = ArrayList<MediaItem>()
    private var vidPool = ArrayList<MediaItem>()

    private var alive = false
    @Volatile private var wallpaperTouched = false
    private var fullView: View? = null
    private var videoActive = false
    private var activeVideo: VideoView? = null
    private var videoRoot: View? = null

    // =====================================================================
    //  Lebenszyklus
    // =====================================================================

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        sound.volume = prefs.volume
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), type)
        alive = true
        OverlayState.running = true

        val uri = prefs.folderUri?.let { android.net.Uri.parse(it) }
        io.execute {
            if (uri != null) {
                val res = MediaScanner.scan(applicationContext, uri)
                images = res.images
                videos = res.videos
            }
            handler.post { if (alive) begin() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        alive = false
        OverlayState.running = false
        handler.removeCallbacksAndMessages(null)
        fullHandler.removeCallbacksAndMessages(null)
        try { activeVideo?.stopPlayback() } catch (_: Throwable) {}
        for (v in windows.toList()) {
            try { wm.removeViewImmediate(v) } catch (_: Throwable) {}
        }
        windows.clear()
        fullView = null
        videoActive = false
        sound.shutdown()

        // Aufräumen: Hintergrundbild wiederherstellen, falls dieser Modus es geändert hat
        val app = applicationContext
        io.execute {
            if (wallpaperTouched) {
                WallpaperHelper.restore(app, prefs)
            }
        }
        io.shutdown()
        super.onDestroy()
    }

    // =====================================================================
    //  Benachrichtigung (immer sichtbar, mit BEENDEN)
    // =====================================================================

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Simulation", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("SYSTEM_GLITCH läuft (Simulation)")
            .setContentText("Alles ist Fiktion. Tippe auf BEENDEN, um sofort zu stoppen.")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "BEENDEN", stopPi)
            .build()
    }

    // =====================================================================
    //  Hilfen: Fenster, Views
    // =====================================================================

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private val screenW get() = resources.displayMetrics.widthPixels
    private val screenH get() = resources.displayMetrics.heightPixels

    private fun params(
        w: Int, h: Int,
        gravity: Int = Gravity.TOP or Gravity.START,
        touchable: Boolean = true,
        focusable: Boolean = false
    ): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).also {
            it.gravity = gravity
            if (focusable) it.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    private fun addWindow(v: View, p: WindowManager.LayoutParams): Boolean = try {
        wm.addView(v, p)
        windows.add(v)
        true
    } catch (e: Throwable) {
        false
    }

    private fun removeWindow(v: View) {
        if (windows.remove(v)) {
            try { wm.removeView(v) } catch (_: Throwable) {}
        }
    }

    private fun later(ms: Long, block: () -> Unit) {
        handler.postDelayed({ if (alive) block() }, ms)
    }

    private fun label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(color)
            textSize = sizeSp
            typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun button(text: String, color: Int, onClick: () -> Unit): TextView =
        label(text, 14f, color, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                setStroke(dp(1), color)
                cornerRadius = dp(4).toFloat()
            }
            setOnClickListener { onClick() }
        }

    private fun LinearLayout.addV(v: View, top: Int = 0, w: Int = MATCH) {
        addView(v, LinearLayout.LayoutParams(w, WRAP).apply { topMargin = dp(top) })
    }

    private fun nextImage(): MediaItem? {
        if (images.isEmpty()) return null
        if (imgPool.isEmpty()) imgPool = ArrayList(images.shuffled())
        return imgPool.removeAt(imgPool.lastIndex)
    }

    private fun nextVideo(): MediaItem? {
        if (videos.isEmpty()) return null
        if (vidPool.isEmpty()) vidPool = ArrayList(videos.shuffled())
        return vidPool.removeAt(vidPool.lastIndex)
    }

    // =====================================================================
    //  Ereignis-Schleife
    // =====================================================================

    private val loop = object : Runnable {
        override fun run() {
            if (!alive) return
            try { triggerEvent() } catch (_: Throwable) {}
            handler.postDelayed(this, nextDelayMs())
        }
    }

    private fun nextDelayMs(): Long {
        val (lo, hi) = when (prefs.frequency) {
            1 -> 14000L to 28000L
            2 -> 9000L to 18000L
            3 -> 5000L to 11000L
            4 -> 3000L to 7000L
            else -> 1500L to 4000L
        }
        return Random.nextLong(lo, hi)
    }

    private fun begin() {
        sound.play(Snd.DRONE_HIT, 0.8f)
        handler.postDelayed(loop, 2500)
        if (prefs.autoWallpaper && images.isNotEmpty()) handler.postDelayed(wallpaperLoop, 4000)
    }

    private fun triggerEvent() {
        val fullFree = fullView == null && !videoActive
        val effects = prefs.effectsEnabled
        val opts = ArrayList<Pair<Int, () -> Unit>>()
        if (prefs.imagesEnabled && images.isNotEmpty()) opts.add(30 to { showImage() })
        if (prefs.videosEnabled && videos.isNotEmpty() && fullFree) opts.add(10 to { showVideo() })
        opts.add(22 to { showAlert() })
        opts.add(22 to { showMessage() })
        if (effects) {
            opts.add(25 to { glitchBurst() })
            opts.add(12 to { flicker() })
            opts.add(8 to { scarySound() })
            opts.add(8 to { terminalBurst() })
        }
        if (fullFree) {
            opts.add(5 to { showLoading() })
            opts.add(3 to { showReboot() })
            opts.add(4 to { showLock() })
        }
        val total = opts.sumOf { it.first }
        var r = Random.nextInt(total)
        for ((w, action) in opts) {
            if (r < w) { action(); return }
            r -= w
        }
    }

    // =====================================================================
    //  Hintergrundbild (nur wenn in den Einstellungen aktiviert)
    // =====================================================================

    private val wallpaperLoop = object : Runnable {
        override fun run() {
            if (!alive) return
            val item = nextImage()
            if (item != null) {
                io.execute {
                    if (!WallpaperHelper.ensureBackup(applicationContext, prefs)) {
                        handler.post {
                            Toast.makeText(
                                this@OverlayService,
                                "Hintergrund bleibt unverändert: Das Original lässt sich nicht sichern. " +
                                    "Erteile den Alle-Dateien-Zugriff in der App.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        return@execute
                    }
                    val r = WallpaperHelper.setFromUri(applicationContext, item.uri, WallTarget.BOTH, prefs)
                    if (r.ok) wallpaperTouched = true
                }
                handler.postDelayed(this, Random.nextLong(120_000, 240_000))
            }
        }
    }

    // =====================================================================
    //  Pop-ups
    // =====================================================================

    private fun showImage() {
        val item = nextImage() ?: return
        val full = prefs.effectsEnabled && Random.nextInt(100) < 25
        io.execute {
            val bmp = ImageUtil.decode(applicationContext, item.uri, if (full) 1600 else 1000) ?: return@execute
            handler.post { if (alive) presentImage(item, bmp, full) }
        }
    }

    private fun presentImage(item: MediaItem, bmp: android.graphics.Bitmap, full: Boolean) {
        val iv = ImageView(this).apply { setImageBitmap(bmp) }
        if (full) {
            if (fullView != null || videoActive) return
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            if (!addWindow(iv, params(MATCH, MATCH))) return
            sound.play(Snd.NOISE_BURST)
            iv.setOnClickListener { removeWindow(iv) }
            later(Random.nextLong(250, 700)) { removeWindow(iv) }
        } else {
            val w = (screenW * (0.45f + Random.nextFloat() * 0.3f)).toInt()
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.adjustViewBounds = true
            iv.maxHeight = (screenH * 0.5f).toInt()
            iv.setPadding(dp(2), dp(2), dp(2), dp(2))
            iv.background = GradientDrawable().apply { setColor(Color.BLACK); setStroke(dp(2), RED) }
            val p = params(w, WRAP)
            p.x = Random.nextInt(maxOf(1, screenW - w))
            p.y = (screenH * 0.08f).toInt() + Random.nextInt((screenH * 0.5f).toInt())
            if (!addWindow(iv, p)) return
            sound.play(Snd.GLITCH)
            iv.setOnClickListener { removeWindow(iv) }
            later(Random.nextLong(2000, 5500)) { removeWindow(iv) }
        }
    }

    private fun showAlert() {
        val (title, body) = FakeData.alerts.random()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1B1B1B")); setStroke(dp(1), RED); cornerRadius = dp(12).toFloat()
            }
        }
        box.addV(label(title, 16f, RED, true))
        box.addV(label(body, 14f, Color.parseColor("#DDDDDD")).apply { typeface = Typeface.DEFAULT }, 10)
        val ok = label("OK", 15f, RED, true).apply {
            gravity = Gravity.END
            setPadding(dp(16), dp(14), dp(8), dp(8))
        }
        box.addV(ok, 6)
        val w = minOf(screenW - dp(48), dp(340))
        val p = params(w, WRAP, Gravity.CENTER)
        if (!addWindow(box, p)) return
        ok.setOnClickListener { removeWindow(box) }
        sound.play(if (Random.nextBoolean()) Snd.ERROR_TONE else Snd.BEEP)
        later(Random.nextLong(3000, 7000)) { removeWindow(box) }
    }

    private fun showMessage() {
        val (sender, text) = FakeData.messages.random()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply { setColor(Color.parseColor("#232323")); cornerRadius = dp(16).toFloat() }
        }
        row.addV(label(sender, 12f, GREY, true))
        row.addV(label(text, 15f, Color.WHITE).apply { typeface = Typeface.DEFAULT }, 2)
        val p = params(screenW - dp(24), WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL, touchable = false)
        p.y = dp(60)
        if (!addWindow(row, p)) return
        sound.play(if (prefs.effectsEnabled && Random.nextInt(3) == 0) Snd.WHISPER else Snd.BLIP)
        later(Random.nextLong(2500, 5000)) { removeWindow(row) }
    }

    // =====================================================================
    //  Glitch, Flackern, Sounds, Terminal
    // =====================================================================

    private class GlitchView(ctx: Context) : View(ctx) {
        private val paint = Paint()
        private val colors = intArrayOf(
            Color.parseColor("#FF1A1A"), Color.parseColor("#00FF41"), Color.CYAN, Color.WHITE, Color.MAGENTA
        )
        private var bars = listOf<FloatArray>()

        fun reroll() {
            bars = List(Random.nextInt(4, 12)) {
                floatArrayOf(
                    Random.nextFloat(), 0.005f + Random.nextFloat() * 0.06f,
                    Random.nextFloat() * 0.5f, 0.3f + Random.nextFloat() * 0.7f,
                    Random.nextInt(colors.size).toFloat()
                )
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            for (b in bars) {
                paint.color = colors[b[4].toInt()]
                paint.alpha = 90
                canvas.drawRect(b[2] * w, b[0] * h, b[2] * w + b[3] * w, b[0] * h + b[1] * h, paint)
            }
        }
    }

    private fun glitchBurst(silent: Boolean = false) {
        val v = GlitchView(this)
        if (!addWindow(v, params(MATCH, MATCH, touchable = false))) return
        if (!silent) sound.play(Snd.GLITCH)
        var n = Random.nextInt(3, 7)
        val step = object : Runnable {
            override fun run() {
                if (!alive || n-- <= 0) { removeWindow(v); return }
                v.reroll()
                handler.postDelayed(this, Random.nextLong(60, 150))
            }
        }
        handler.post(step)
    }

    private fun flicker() {
        val v = View(this).apply { setBackgroundColor(Color.parseColor("#DD000000")) }
        if (!addWindow(v, params(MATCH, MATCH, touchable = false))) return
        later(Random.nextLong(40, 100)) {
            removeWindow(v)
            if (Random.nextBoolean()) later(Random.nextLong(60, 160)) { flicker() }
        }
    }

    private fun scarySound() {
        sound.play(listOf(Snd.HEARTBEAT, Snd.SWEEP, Snd.WHISPER, Snd.DRONE_HIT).random())
        if (Random.nextBoolean()) glitchBurst(silent = true)
    }

    private fun terminalBurst() {
        val tv = label("", 10f, GREEN).apply {
            setBackgroundColor(Color.parseColor("#B3000000"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val p = params(MATCH, WRAP, Gravity.BOTTOM, touchable = false)
        p.y = dp(24)
        if (!addWindow(tv, p)) return
        val lines = ArrayList<String>()
        for (i in 0 until 12) {
            later(i * 350L) {
                lines.add((FakeData.randomTerminalLine()?.text ?: "…"))
                if (lines.size > 9) lines.removeAt(0)
                tv.text = lines.joinToString("\n")
                if (Random.nextInt(4) == 0) sound.play(Snd.BLIP, 0.4f)
            }
        }
        later(12 * 350L + 1500) { removeWindow(tv) }
    }

    // =====================================================================
    //  Video (mit Ton)
    // =====================================================================

    private fun showVideo() {
        if (videoActive || fullView != null) return
        val item = nextVideo() ?: return
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#E6000000")); isClickable = true }
        val vv = VideoView(this)
        root.addView(vv, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))

        fun finish() {
            if (!videoActive) return
            videoActive = false
            try { vv.stopPlayback() } catch (_: Throwable) {}
            removeWindow(root)
            activeVideo = null
            videoRoot = null
            sound.duck(false)
        }

        val close = button("✕ SCHLIESSEN", RED) { finish() }
        root.addView(close, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(12), dp(12), dp(12), dp(24))
        })
        vv.setOnPreparedListener { mp ->
            val v = prefs.volume
            mp.setVolume(v, v)
            mp.start()
        }
        vv.setOnCompletionListener { finish() }
        vv.setOnErrorListener { _, _, _ -> finish(); true }

        if (!addWindow(root, params(MATCH, MATCH))) return
        videoActive = true
        activeVideo = vv
        videoRoot = root
        sound.duck(true)
        vv.setVideoURI(item.uri)
        later(10 * 60_000L) { finish() }
    }

    // =====================================================================
    //  Vollbild-Ereignisse (immer mit ✕-Knopf, Zurück-Taste schließt)
    // =====================================================================

    private fun openFull(bg: Int, focusable: Boolean, build: (FrameLayout) -> Unit): Boolean {
        if (fullView != null || videoActive) return false
        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (e.action == KeyEvent.ACTION_UP) closeFull()
                    return true
                }
                return super.dispatchKeyEvent(e)
            }
        }
        root.setBackgroundColor(bg)
        root.isClickable = true
        build(root)
        val close = button("✕ SCHLIESSEN", RED) { closeFull() }
        root.addView(close, LayoutParamsEnd())
        if (!addWindow(root, params(MATCH, MATCH, focusable = focusable))) return false
        fullView = root
        return true
    }

    @Suppress("FunctionName")
    private fun LayoutParamsEnd() = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
        setMargins(dp(12), dp(12), dp(12), dp(24))
    }

    private fun closeFull() {
        fullHandler.removeCallbacksAndMessages(null)
        fullView?.let { removeWindow(it) }
        fullView = null
    }

    private fun showLock() {
        val phrase = FakeData.lockPhrases.random()
        var left = 75
        val opened = openFull(Color.parseColor("#F5000000"), true) { root ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(24), dp(72), dp(24), dp(96))
            }
            val sv = ScrollView(this)
            sv.addView(col)
            root.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))

            col.addV(label("GERÄT GESPERRT", 26f, RED, true).apply { gravity = Gravity.CENTER })
            col.addV(label("glitchd hat die Kontrolle übernommen.", 13f, RED).apply { gravity = Gravity.CENTER }, 6)
            val cd = label("01:15", 46f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
            col.addV(cd, 16)
            col.addV(label("bis zur vollständigen Übernahme", 11f, GREY).apply { gravity = Gravity.CENTER })
            val errs = label("", 11f, RED)
            col.addV(errs, 16)
            col.addV(label("Tippe exakt diesen Satz ab, um fortzufahren:", 12f, GREY).apply { gravity = Gravity.CENTER }, 16)
            col.addV(label(phrase, 18f, GREEN, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply { setColor(Color.BLACK); setStroke(dp(1), GREEN) }
            }, 8)
            val et = EditText(this).apply {
                setTextColor(GREEN)
                typeface = Typeface.MONOSPACE
                textSize = 16f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setSingleLine(true)
                imeOptions = EditorInfo.IME_ACTION_DONE
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply { setColor(Color.BLACK); setStroke(dp(1), GREEN) }
            }
            col.addV(et, 12)
            val err = label("FALSCHE EINGABE – ZUGRIFF VERWEIGERT", 12f, RED, true).apply { visibility = View.GONE }
            col.addV(err, 6)

            fun submit() {
                if (et.text.toString().trim().uppercase() == phrase) {
                    sound.play(Snd.BLIP)
                    closeFull()
                } else {
                    err.visibility = View.VISIBLE
                    sound.play(Snd.ERROR_TONE)
                }
            }
            et.setOnEditorActionListener { _, _, _ -> submit(); true }
            col.addV(button("BESTÄTIGEN", RED) { submit() }, 12)
            col.addV(
                label("Simulation – keine echte Sperre. ✕ und Zurück-Taste schließen jederzeit.", 10f, Color.parseColor("#1F9E3C"))
                    .apply { gravity = Gravity.CENTER }, 16
            )

            val errLines = ArrayList<String>()
            val tick = object : Runnable {
                override fun run() {
                    left--
                    if (left <= 0) { closeFull(); return }
                    cd.text = "%02d:%02d".format(left / 60, left % 60)
                    cd.setTextColor(if (left < 15) RED else Color.WHITE)
                    errLines.add(FakeData.errorLine())
                    if (errLines.size > 5) errLines.removeAt(0)
                    errs.text = errLines.joinToString("\n")
                    if (Random.nextInt(3) == 0) sound.play(Snd.BLIP, 0.5f)
                    fullHandler.postDelayed(this, 1000)
                }
            }
            fullHandler.postDelayed(tick, 1000)
        }
        if (opened) sound.play(Snd.ERROR_TONE)
    }

    private fun showReboot() {
        openFull(Color.BLACK, false) { root ->
            val center = label("Gerät wird neu gestartet …", 16f, Color.WHITE).apply { gravity = Gravity.CENTER }
            root.addView(center, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
            val log = label("", 12f, GREEN).apply {
                visibility = View.GONE
                setPadding(dp(16), dp(72), dp(16), dp(16))
            }
            root.addView(log, FrameLayout.LayoutParams(MATCH, MATCH))

            sound.play(Snd.SWEEP)
            var t = 1800L
            fullHandler.postDelayed({ center.visibility = View.GONE; log.visibility = View.VISIBLE }, t)
            for (l in FakeData.bootLog) {
                t += Random.nextLong(350, 750)
                fullHandler.postDelayed({
                    log.setTextColor(
                        when {
                            l.startsWith("[ OK") -> GREEN
                            l.startsWith("[WARN") -> Color.parseColor("#FFC107")
                            else -> RED
                        }
                    )
                    log.append(l + "\n")
                    if (l.startsWith("[FAIL]") || l.startsWith("[!!!]")) sound.play(Snd.ERROR_TONE, 0.6f)
                }, t)
            }
            t += 700
            fullHandler.postDelayed({
                log.visibility = View.GONE
                center.visibility = View.VISIBLE
                center.textSize = 40f
                center.text = "android\n\n.  .  ."
                sound.play(Snd.DRONE_HIT)
            }, t)
            t += 3000
            fullHandler.postDelayed({ closeFull() }, t)
        }
    }

    private fun showLoading() {
        val labelText = FakeData.loadingLabels.random()
        openFull(Color.parseColor("#EE000000"), false) { root ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(32), dp(32), dp(32), dp(32))
            }
            root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
            col.addV(label(labelText, 15f, GREEN).apply { gravity = Gravity.CENTER })
            val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progressTintList = ColorStateList.valueOf(GREEN)
            }
            col.addV(pb, 16)
            val pct = label("0 %", 12f, GREY).apply { gravity = Gravity.CENTER }
            col.addV(pct, 8)
            val errTv = label("", 12f, RED, true).apply { gravity = Gravity.CENTER; visibility = View.GONE }
            col.addV(errTv, 14)

            var p = 0
            val step = object : Runnable {
                override fun run() {
                    if (p < 97) {
                        p = minOf(97, p + Random.nextInt(1, 8))
                        pb.progress = p
                        pct.text = "$p %"
                        fullHandler.postDelayed(this, Random.nextLong(80, 450))
                    } else {
                        pb.progress = 99
                        pct.text = "99 %"
                        fullHandler.postDelayed({
                            pb.progressTintList = ColorStateList.valueOf(RED)
                            errTv.text = "FEHLER 0x80${Random.nextInt(1000, 9999)}: VORGANG ABGEBROCHEN"
                            errTv.visibility = View.VISIBLE
                            sound.play(Snd.ERROR_TONE)
                            fullHandler.postDelayed({ closeFull() }, 2200)
                        }, 1200)
                    }
                }
            }
            fullHandler.post(step)
        }
    }
}
