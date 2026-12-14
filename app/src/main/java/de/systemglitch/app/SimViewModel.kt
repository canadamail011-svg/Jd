package de.systemglitch.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

enum class Screen { HOME, SETTINGS, WALLPAPER, SIM }
enum class BgMode { MATRIX, STATIC, RED_PULSE, SCAN, EYES, GHOST_IMAGE }
enum class LineKind { GREEN, RED, DIM, WHITE }
enum class WallTarget { HOME, LOCK, BOTH }

data class TermLine(val id: Long, val text: String, val kind: LineKind)

sealed class Popup {
    abstract val id: Long

    data class Img(
        override val id: Long, val item: MediaItem,
        val xFrac: Float, val yFrac: Float, val sizeFrac: Float, val full: Boolean
    ) : Popup()

    data class Vid(override val id: Long, val item: MediaItem) : Popup()
    data class Alert(override val id: Long, val title: String, val body: String) : Popup()
    data class Msg(override val id: Long, val sender: String, val text: String) : Popup()
}

sealed class FullScreen {
    abstract val id: Long

    data class Lock(override val id: Long, val phrase: String, val seconds: Int) : FullScreen()
    data class Reboot(override val id: Long) : FullScreen()
    data class Loading(override val id: Long, val label: String) : FullScreen()
    data class Processes(override val id: Long) : FullScreen()
}

private class Bag {
    private var pool = ArrayList<MediaItem>()
    fun next(src: List<MediaItem>): MediaItem {
        if (pool.isEmpty()) pool = ArrayList(src.shuffled())
        return pool.removeAt(pool.lastIndex)
    }
    fun reset() { pool = ArrayList() }
}

class SimViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val prefs = Prefs(ctx)
    val sound = SoundEngine()

    // ---------- Navigation ----------
    var screen by mutableStateOf(Screen.HOME)

    // ---------- Medienordner ----------
    var folderUri by mutableStateOf<Uri?>(null)
        private set
    var folderLabel by mutableStateOf("")
        private set
    var images by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var videos by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    private val imageBag = Bag()
    private val videoBag = Bag()

    // ---------- Einstellungen ----------
    var imagesEnabled by mutableStateOf(prefs.imagesEnabled)
        private set
    var videosEnabled by mutableStateOf(prefs.videosEnabled)
        private set
    var effectsEnabled by mutableStateOf(prefs.effectsEnabled)
        private set
    var volume by mutableStateOf(prefs.volume)
        private set
    var frequency by mutableIntStateOf(prefs.frequency)
        private set
    var autoWallpaper by mutableStateOf(prefs.autoWallpaper)
        private set
    fun updateAutoWallpaper(v: Boolean) { autoWallpaper = v; prefs.autoWallpaper = v }

    var wallpaperChanged by mutableStateOf(prefs.wallpaperChanged)
        private set
    var wallpaperBusy by mutableStateOf(false)
        private set

    // ---------- Simulation ----------
    var running by mutableStateOf(false)
        private set
    val terminal = mutableStateListOf<TermLine>()
    val popups = mutableStateListOf<Popup>()
    var fullScreen by mutableStateOf<FullScreen?>(null)
        private set
    var glitch by mutableStateOf(0f)
        private set
    var flicker by mutableStateOf(false)
        private set
    var bgMode by mutableStateOf(BgMode.MATRIX)
        private set
    var ghostItem by mutableStateOf<MediaItem?>(null)
        private set

    private var simJob: Job? = null
    private var idGen = 0L
    private fun nid() = ++idGen

    val askedFolderOnce: Boolean get() = prefs.askedFolderOnce
    fun markAsked() { prefs.askedFolderOnce = true }

    init {
        sound.volume = volume
        prefs.folderUri?.let { s ->
            val uri = Uri.parse(s)
            val stillGranted = ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            if (stillGranted) {
                folderUri = uri
                folderLabel = labelFor(uri)
                rescan()
            } else {
                prefs.folderUri = null
            }
        }
    }

    // =====================================================================
    //  Medienordner
    // =====================================================================

    fun onFolderPicked(uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            toast("Dauerhafte Berechtigung konnte nicht gespeichert werden.")
        }
        val old = folderUri
        if (old != null && old != uri) {
            try {
                ctx.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
        folderUri = uri
        folderLabel = labelFor(uri)
        prefs.folderUri = uri.toString()
        BitmapCache.clear()
        rescan()
    }

    fun rescan() {
        val uri = folderUri ?: return
        scanning = true
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { MediaScanner.scan(ctx, uri) }
            images = res.images
            videos = res.videos
            imageBag.reset()
            videoBag.reset()
            scanning = false
        }
    }

    private fun labelFor(uri: Uri): String = try {
        DocumentsContract.getTreeDocumentId(uri).replace(":", " › ")
    } catch (e: Exception) {
        uri.lastPathSegment ?: "?"
    }

    // =====================================================================
    //  Einstellungen
    // =====================================================================

    fun updateImagesEnabled(v: Boolean) { imagesEnabled = v; prefs.imagesEnabled = v }
    fun updateVideosEnabled(v: Boolean) { videosEnabled = v; prefs.videosEnabled = v }
    fun updateEffectsEnabled(v: Boolean) { effectsEnabled = v; prefs.effectsEnabled = v }
    fun updateVolume(v: Float) { volume = v; prefs.volume = v; sound.volume = v }
    fun updateFrequency(v: Int) { frequency = v; prefs.frequency = v }

    // =====================================================================
    //  Hintergrundbild (nur auf Nutzeraktion)
    // =====================================================================

    fun setWallpaper(item: MediaItem, target: WallTarget) {
        if (wallpaperBusy) return
        wallpaperBusy = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { WallpaperHelper.setFromUri(ctx, item.uri, target, prefs) }
            wallpaperChanged = prefs.wallpaperChanged
            wallpaperBusy = false
            toast(r.message)
        }
    }

    fun restoreWallpaper() {
        if (wallpaperBusy) return
        wallpaperBusy = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { WallpaperHelper.restore(ctx, prefs) }
            wallpaperChanged = prefs.wallpaperChanged
            wallpaperBusy = false
            toast(r.message)
        }
    }

    fun hasWallpaperBackup(): Boolean = WallpaperHelper.hasBackup(ctx)

    private fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    // =====================================================================
    //  Simulation: Start / Stop
    // =====================================================================

    fun startSimulation() {
        if (running) return
        running = true
        screen = Screen.SIM
        sound.volume = volume
        sound.startAmbient()
        bgMode = BgMode.MATRIX
        simJob = viewModelScope.launch {
            launch { terminalLoop() }
            launch { eventLoop() }
            launch { flickerLoop() }
            launch { backgroundLoop() }
        }
    }

    /** Beendet alles und räumt vollständig auf (Coroutines, Sounds, Overlays, Texte). */
    fun stopSimulation() {
        simJob?.cancel()
        simJob = null
        running = false
        popups.clear()
        fullScreen = null
        terminal.clear()
        glitch = 0f
        flicker = false
        ghostItem = null
        sound.stopAll()
        if (screen == Screen.SIM) screen = Screen.HOME
    }

    override fun onCleared() {
        stopSimulation()
        sound.shutdown()
        super.onCleared()
    }

    // =====================================================================
    //  Schleifen
    // =====================================================================

    private suspend fun terminalLoop() {
        for (l in FakeData.bootLines) {
            say(l, LineKind.GREEN)
            delay(Random.nextLong(80, 260))
        }
        while (true) {
            FakeData.randomTerminalLine()?.let { say(it.text, it.kind) }
            delay(Random.nextLong(120, 900))
        }
    }

    private suspend fun eventLoop() {
        delay(2500)
        while (true) {
            if (fullScreen == null) triggerRandomEvent()
            delay(nextDelayMs())
        }
    }

    private fun nextDelayMs(): Long {
        val (lo, hi) = when (frequency) {
            1 -> 14000L to 28000L
            2 -> 9000L to 18000L
            3 -> 5000L to 11000L
            4 -> 3000L to 7000L
            else -> 1500L to 4000L
        }
        return Random.nextLong(lo, hi)
    }

    private suspend fun flickerLoop() {
        while (true) {
            delay(Random.nextLong(2500, 9000))
            if (effectsEnabled) {
                repeat(Random.nextInt(1, 4)) {
                    flicker = true
                    delay(Random.nextLong(30, 90))
                    flicker = false
                    delay(Random.nextLong(40, 160))
                }
            }
        }
    }

    private suspend fun backgroundLoop() {
        while (true) {
            delay(Random.nextLong(12000, 25000))
            val options = BgMode.values().filter { m ->
                m != bgMode && (m != BgMode.GHOST_IMAGE || (imagesEnabled && images.isNotEmpty()))
            }
            val next = options.random()
            if (next == BgMode.GHOST_IMAGE) ghostItem = imageBag.next(images)
            bgMode = next
            say("[~] display driver: mode ${next.name.lowercase()}", LineKind.DIM)
        }
    }

    // =====================================================================
    //  Ereignisse
    // =====================================================================

    private fun triggerRandomEvent() {
        val options = ArrayList<Pair<Int, () -> Unit>>()
        if (imagesEnabled && images.isNotEmpty()) options.add(30 to { showImage() })
        if (videosEnabled && videos.isNotEmpty() && popups.none { it is Popup.Vid }) options.add(10 to { showVideo() })
        options.add(22 to { showAlert() })
        options.add(22 to { showMessage() })
        if (effectsEnabled) {
            options.add(25 to { glitchBurst() })
            options.add(8 to { scarySound() })
        }
        options.add(6 to { showLoading() })
        options.add(5 to { showProcesses() })
        options.add(3 to { showReboot() })
        options.add(4 to { showLock() })

        val total = options.sumOf { it.first }
        var r = Random.nextInt(total)
        for ((w, action) in options) {
            if (r < w) {
                action()
                return
            }
            r -= w
        }
    }

    private fun showImage() {
        val item = imageBag.next(images)
        val full = effectsEnabled && Random.nextInt(100) < 25
        val p = Popup.Img(
            nid(), item,
            Random.nextFloat(), Random.nextFloat(),
            if (full) 1f else 0.45f + Random.nextFloat() * 0.3f,
            full
        )
        popups.add(p)
        sound.play(if (full) Snd.NOISE_BURST else Snd.GLITCH)
        say("[!] unknown media injected: ${item.name}", LineKind.RED)
        if (full && effectsEnabled) glitchBurst(silent = true)
        dismissLater(p.id, if (full) Random.nextLong(250, 700) else Random.nextLong(2000, 5500))
    }

    private fun showVideo() {
        val item = videoBag.next(videos)
        val p = Popup.Vid(nid(), item)
        popups.add(p)
        sound.duck(true)
        say("[!] stream opened: ${item.name}", LineKind.RED)
        // Das Entfernen übernimmt der Player (Ende/Fehler/Schließen) – Sicherheitsnetz nach 10 Minuten:
        dismissLater(p.id, 10 * 60_000L)
    }

    private fun showAlert() {
        val (title, body) = FakeData.alerts.random()
        val p = Popup.Alert(nid(), title, body)
        popups.add(p)
        sound.play(if (Random.nextBoolean()) Snd.ERROR_TONE else Snd.BEEP)
        say("[ALERT] $title", LineKind.RED)
        dismissLater(p.id, Random.nextLong(3000, 7000))
    }

    private fun showMessage() {
        val (sender, text) = FakeData.messages.random()
        val p = Popup.Msg(nid(), sender, text)
        popups.add(p)
        sound.play(if (effectsEnabled && Random.nextInt(3) == 0) Snd.WHISPER else Snd.BLIP)
        say("[MSG] <$sender> $text", LineKind.WHITE)
        dismissLater(p.id, Random.nextLong(2500, 5000))
    }

    private fun glitchBurst(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) sound.play(Snd.GLITCH)
            repeat(Random.nextInt(3, 7)) {
                glitch = 0.3f + Random.nextFloat() * 0.7f
                delay(Random.nextLong(40, 140))
                glitch = 0f
                delay(Random.nextLong(30, 110))
            }
        }
    }

    private fun scarySound() {
        sound.play(listOf(Snd.HEARTBEAT, Snd.SWEEP, Snd.WHISPER, Snd.DRONE_HIT).random())
        if (Random.nextBoolean()) glitchBurst(silent = true)
    }

    private fun showLoading() {
        val id = nid()
        val label = FakeData.loadingLabels.random()
        fullScreen = FullScreen.Loading(id, label)
        say("[*] $label", LineKind.RED)
    }

    private fun showProcesses() {
        val id = nid()
        fullScreen = FullScreen.Processes(id)
        sound.play(Snd.BEEP, 0.6f)
        say("[*] task manager opened by unknown user", LineKind.RED)
        viewModelScope.launch {
            delay(8000)
            finishFullScreen(id)
        }
    }

    private fun showReboot() {
        val id = nid()
        fullScreen = FullScreen.Reboot(id)
        say("[!!!] REBOOT INITIATED", LineKind.RED)
    }

    private fun showLock() {
        val id = nid()
        fullScreen = FullScreen.Lock(id, FakeData.lockPhrases.random(), 75)
        sound.play(Snd.ERROR_TONE)
        say("[!!!] SCREEN LOCKED BY glitchd", LineKind.RED)
    }

    // =====================================================================
    //  Hilfsfunktionen für UI
    // =====================================================================

    fun finishFullScreen(id: Long, solved: Boolean = false) {
        val fs = fullScreen ?: return
        if (fs.id != id) return
        fullScreen = null
        when (fs) {
            is FullScreen.Lock -> say(
                if (solved) "[ OK ] lock released by user input" else "[!] lock timeout – released",
                if (solved) LineKind.GREEN else LineKind.RED
            )
            is FullScreen.Reboot -> say("[ OK ] system restored?", LineKind.RED)
            else -> {}
        }
    }

    fun dismissPopup(id: Long) {
        popups.removeAll { it.id == id }
        if (popups.none { it is Popup.Vid }) sound.duck(false)
    }

    private fun dismissLater(id: Long, ms: Long) {
        viewModelScope.launch {
            delay(ms)
            dismissPopup(id)
        }
    }

    /** Antwort der Simulation auf Berührungen: „eingeschränkte Bedienung“ – nur innerhalb der App. */
    fun onSimTap() {
        say("[!] INPUT DENIED – touchscreen locked by glitchd", LineKind.RED)
        sound.play(Snd.BLIP, 0.5f)
        if (effectsEnabled && Random.nextInt(4) == 0) glitchBurst(silent = true)
    }

    fun say(text: String, kind: LineKind = LineKind.GREEN) {
        terminal.add(TermLine(nid(), text, kind))
        if (terminal.size > 150) terminal.removeAt(0)
    }
}
