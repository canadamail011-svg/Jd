package de.systemglitch.app

import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlin.random.Random

private fun kindColor(k: LineKind): Color = when (k) {
    LineKind.GREEN -> GC.Green
    LineKind.RED -> GC.Red
    LineKind.DIM -> GC.DimGreen
    LineKind.WHITE -> Color(0xFFE8E8E8)
}

// =====================================================================
//  SIMULATION – Hauptbildschirm
// =====================================================================

@Composable
fun SimScreen(vm: SimViewModel) {
    // Bildschirm anlassen, solange die Simulation sichtbar ist – wird beim Verlassen zurückgesetzt
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // ----- Inhalt (wird beim Glitch verschoben) -----
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val g = vm.glitch
                    translationX = if (g > 0f) (Random.nextFloat() - 0.5f) * 70f * g else 0f
                }
                .pointerInput(Unit) { detectTapGestures { vm.onSimTap() } }
        ) {
            BackgroundLayer(vm)

            // Terminal
            val listState = rememberLazyListState()
            LaunchedEffect(vm.terminal.size) {
                if (vm.terminal.isNotEmpty()) listState.scrollToItem(vm.terminal.lastIndex)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                items(vm.terminal, key = { it.id }) { line ->
                    Text(line.text, color = kindColor(line.kind), fontFamily = Mono, fontSize = 11.sp, lineHeight = 14.sp)
                }
            }

            // Pop-ups
            for (p in vm.popups) {
                key(p.id) {
                    when (p) {
                        is Popup.Img -> ImagePopup(p) { vm.dismissPopup(p.id) }
                        is Popup.Vid -> VideoPopup(p, vm.volume) { vm.dismissPopup(p.id) }
                        is Popup.Alert -> FakeAlert(p, Modifier.align(Alignment.Center)) { vm.dismissPopup(p.id) }
                        is Popup.Msg -> FakeMessage(p, Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
                    }
                }
            }

            // Vollbild-Ereignisse
            vm.fullScreen?.let { fs ->
                key(fs.id) {
                    when (fs) {
                        is FullScreen.Lock -> LockOverlay(fs, vm)
                        is FullScreen.Reboot -> RebootOverlay(fs, vm)
                        is FullScreen.Loading -> LoadingOverlay(fs, vm)
                        is FullScreen.Processes -> ProcessOverlay(fs, vm)
                    }
                }
            }
        }

        // ----- Glitch- und Flacker-Overlays -----
        if (vm.effectsEnabled) GlitchOverlay { vm.glitch }
        if (vm.flicker) Box(Modifier.fillMaxSize().background(Color(0xDD000000)))

        // ----- Immer erreichbare Statusleiste mit BEENDEN -----
        TopBar(vm, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun TopBar(vm: SimViewModel, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "rec").animateFloat(
        initialValue = 1f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recAlpha"
    )
    Row(
        modifier.fillMaxWidth().background(Color(0xCC000000)).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(10.dp).height(10.dp).alpha(t).background(GC.Red, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text("SYSTEM_GLITCH // ROOT", color = GC.Red, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { vm.stopSimulation() }) {
            Text("■ BEENDEN", color = GC.Green, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// =====================================================================
//  Hintergrund-Effekte
// =====================================================================

@Composable
private fun BackgroundLayer(vm: SimViewModel) {
    when (vm.bgMode) {
        BgMode.MATRIX -> MatrixRain()
        BgMode.STATIC -> StaticNoise()
        BgMode.RED_PULSE -> RedPulse()
        BgMode.SCAN -> ScanLines()
        BgMode.EYES -> Eyes()
        BgMode.GHOST_IMAGE -> {
            val item = vm.ghostItem
            if (item != null) GhostImage(item) else MatrixRain()
        }
    }
}

@Composable
private fun MatrixRain() {
    val t by rememberFrameMillis()
    val chars = remember { "01ABCDEF#\$%&@<>/\\|=+*".toCharArray() }
    val seeds = remember { List(64) { Random.nextFloat() } }
    val paint = remember {
        Paint().apply {
            color = 0xFF00FF41.toInt(); textSize = 30f; typeface = Typeface.MONOSPACE; isAntiAlias = true
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val now = t
        val colW = 28f
        val cols = (size.width / colW).toInt() + 1
        val canvas = drawContext.canvas.nativeCanvas
        for (c in 0 until cols) {
            val seed = seeds[c % seeds.size]
            val speed = 120f + seed * 280f
            val travel = size.height + 500f
            val head = ((now / 1000f) * speed + seed * travel * 3f) % travel
            for (k in 0 until 14) {
                val y = head - k * 30f
                if (y < 0f || y > size.height) continue
                paint.alpha = (255 * (1f - k / 14f) * 0.45f).toInt()
                val ch = chars[((now / 130 + c * 7 + k * 3) % chars.size).toInt()]
                canvas.drawText(ch.toString(), c * colW, y, paint)
            }
        }
    }
}

@Composable
private fun StaticNoise() {
    val t by rememberFrameMillis()
    Canvas(Modifier.fillMaxSize()) {
        @Suppress("UNUSED_VARIABLE") val tick = t
        repeat(350) {
            drawRect(
                Color.White.copy(alpha = Random.nextFloat() * 0.3f),
                Offset(Random.nextFloat() * size.width, Random.nextFloat() * size.height),
                Size(Random.nextFloat() * 40f + 2f, Random.nextFloat() * 4f + 1f)
            )
        }
    }
}

@Composable
private fun RedPulse() {
    val a by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.05f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseA"
    )
    Box(Modifier.fillMaxSize().background(GC.Red.copy(alpha = a)), contentAlignment = Alignment.TopCenter) {
        Text(
            "⚠ WARNING ⚠", color = Color.White.copy(alpha = a + 0.2f), fontFamily = Mono, fontSize = 34.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 120.dp)
        )
    }
}

@Composable
private fun ScanLines() {
    val t by rememberFrameMillis()
    Canvas(Modifier.fillMaxSize()) {
        val now = t
        var y = 0f
        while (y < size.height) {
            drawRect(GC.Green.copy(alpha = 0.06f), Offset(0f, y), Size(size.width, 1.5f))
            y += 48f
        }
        var x = 0f
        while (x < size.width) {
            drawRect(GC.Green.copy(alpha = 0.06f), Offset(x, 0f), Size(1.5f, size.height))
            x += 48f
        }
        val sy = (now / 6f) % size.height
        drawRect(GC.Green.copy(alpha = 0.28f), Offset(0f, sy), Size(size.width, 8f))
        drawRect(GC.Green.copy(alpha = 0.08f), Offset(0f, sy - 40f), Size(size.width, 40f))
    }
}

@Composable
private fun Eyes() {
    var eyes by remember { mutableStateOf(listOf<Offset>()) }
    LaunchedEffect(Unit) {
        while (true) {
            eyes = List(Random.nextInt(2, 6)) { Offset(0.1f + Random.nextFloat() * 0.8f, 0.1f + Random.nextFloat() * 0.5f) }
            delay(Random.nextLong(500, 1400))
            eyes = emptyList()
            delay(Random.nextLong(150, 600))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        for (e in eyes) {
            val cx = e.x * size.width
            val cy = e.y * size.height
            for (dx in listOf(0f, 38f)) {
                drawCircle(GC.Red.copy(alpha = 0.25f), 16f, Offset(cx + dx, cy))
                drawCircle(GC.Red, 7f, Offset(cx + dx, cy))
                drawCircle(Color.White, 2.5f, Offset(cx + dx, cy))
            }
        }
    }
}

@Composable
private fun GhostImage(item: MediaItem) {
    val bmp by rememberBitmap(item.uri, 900)
    Box(Modifier.fillMaxSize()) {
        bmp?.let {
            Image(
                bitmap = it, contentDescription = null, contentScale = ContentScale.Crop,
                alpha = 0.28f,
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(Modifier.fillMaxSize().background(GC.Red.copy(alpha = 0.12f)))
    }
}

@Composable
private fun GlitchOverlay(glitch: () -> Float) {
    Canvas(Modifier.fillMaxSize()) {
        val g = glitch()
        if (g <= 0f) return@Canvas
        val colors = listOf(GC.Red, GC.Green, Color.Cyan, Color.White, Color.Magenta)
        repeat((3 + g * 10).toInt()) {
            val y = Random.nextFloat() * size.height
            val h = 3f + Random.nextFloat() * 70f * g
            val x = Random.nextFloat() * size.width * 0.5f
            val w = size.width * (0.3f + Random.nextFloat() * 0.7f)
            drawRect(colors.random().copy(alpha = 0.18f + 0.3f * g), Offset(x, y), Size(w, h))
        }
    }
}

// =====================================================================
//  Pop-ups
// =====================================================================

@Composable
private fun ImagePopup(p: Popup.Img, onClose: () -> Unit) {
    val bmp by rememberBitmap(p.item.uri, if (p.full) 1600 else 1000)
    val img = bmp ?: return
    if (p.full) {
        Image(
            bitmap = img, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clickable(onClick = onClose)
        )
    } else {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth * p.sizeFrac
            Image(
                bitmap = img, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = (maxWidth - w) * p.xFrac, y = 60.dp + (maxHeight * 0.45f) * p.yFrac)
                    .width(w)
                    .heightIn(max = maxHeight * 0.5f)
                    .border(2.dp, GC.Red)
                    .clickable(onClick = onClose)
            )
        }
    }
}

@Composable
private fun VideoPopup(p: Popup.Vid, volume: Float, onClose: () -> Unit) {
    val done by rememberUpdatedState(onClose)
    Box(
        Modifier.fillMaxSize().background(Color(0xE6000000))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        AndroidView(
            factory = { c ->
                val frame = FrameLayout(c)
                val vv = VideoView(c)
                vv.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER
                )
                frame.addView(vv)
                vv.setOnPreparedListener { mp ->
                    mp.setVolume(volume, volume)
                    mp.start()
                }
                vv.setOnCompletionListener { done() }
                vv.setOnErrorListener { _, _, _ -> done(); true }
                vv.setVideoURI(p.item.uri as Uri)
                frame.tag = vv
                frame
            },
            onRelease = { f -> (f.tag as? VideoView)?.stopPlayback() },
            modifier = Modifier.fillMaxSize().padding(top = 44.dp)
        )
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(top = 44.dp)) {
            Text("✕ SCHLIESSEN", color = GC.Red, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
private fun FakeAlert(p: Popup.Alert, modifier: Modifier, onClose: () -> Unit) {
    Column(
        modifier
            .padding(24.dp)
            .widthIn(max = 340.dp)
            .background(Color(0xFF1B1B1B), RoundedCornerShape(12.dp))
            .border(1.dp, GC.Red, RoundedCornerShape(12.dp))
            .padding(20.dp)
    ) {
        Text(p.title, color = GC.Red, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(10.dp))
        Text(p.body, color = Color(0xFFDDDDDD), fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onClose) { Text("OK", color = GC.Red, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun FakeMessage(p: Popup.Msg, modifier: Modifier) {
    Row(
        modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .background(Color(0xFF232323), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(34.dp).height(34.dp).background(GC.Red, CircleShape), contentAlignment = Alignment.Center) {
            Text("!", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(p.sender, color = Color(0xFFAAAAAA), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(p.text, color = Color.White, fontSize = 15.sp)
        }
    }
}

// =====================================================================
//  Vollbild-Ereignisse
// =====================================================================

@Composable
private fun LockOverlay(fs: FullScreen.Lock, vm: SimViewModel) {
    var left by remember { mutableIntStateOf(fs.seconds) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val errors = remember { mutableStateListOf<String>() }

    LaunchedEffect(fs.id) {
        while (left > 0) {
            delay(1000)
            left--
        }
        vm.finishFullScreen(fs.id, solved = false)
    }
    LaunchedEffect(fs.id) {
        while (true) {
            errors.add(FakeData.errorLine())
            if (errors.size > 5) errors.removeAt(0)
            if (Random.nextInt(3) == 0) vm.sound.play(Snd.BLIP, 0.5f)
            delay(Random.nextLong(500, 1100))
        }
    }

    fun submit() {
        if (input.trim().uppercase() == fs.phrase) {
            vm.sound.play(Snd.BLIP)
            vm.finishFullScreen(fs.id, solved = true)
        } else {
            wrong = true
            vm.sound.play(Snd.ERROR_TONE)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xF5000000))
            .pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 64.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlitchText("GERÄT GESPERRT", 28.sp)
        Spacer(Modifier.height(6.dp))
        Text("glitchd hat die Kontrolle übernommen.", color = GC.Red, fontFamily = Mono, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Text(
            "%02d:%02d".format(left / 60, left % 60),
            color = if (left < 15) GC.Red else Color.White, fontFamily = Mono, fontSize = 48.sp, fontWeight = FontWeight.Bold
        )
        Text("bis zur vollständigen Übernahme", color = GC.Grey, fontFamily = Mono, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))

        Column(Modifier.fillMaxWidth()) {
            for (e in errors) Text(e, color = GC.Red, fontFamily = Mono, fontSize = 11.sp)
        }
        Spacer(Modifier.height(18.dp))

        Text("Tippe exakt diesen Satz ab, um fortzufahren:", color = GC.Grey, fontFamily = Mono, fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            fs.phrase, color = GC.Green, fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.border(1.dp, GC.DimGreen).padding(horizontal = 14.dp, vertical = 8.dp)
        )
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = input,
            onValueChange = { input = it; wrong = false },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = GC.Green, fontFamily = Mono, fontSize = 16.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(GC.Green),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, if (wrong) GC.Red else GC.DimGreen)
                .padding(12.dp)
        )
        if (wrong) {
            Spacer(Modifier.height(6.dp))
            Text("FALSCHE EINGABE – ZUGRIFF VERWEIGERT", color = GC.Red, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        GButton("BESTÄTIGEN", { submit() }, Modifier.fillMaxWidth(), GC.Red)
        Spacer(Modifier.height(16.dp))
        Text(
            "Simulation – keine echte Sperre. Zurück-Taste und BEENDEN funktionieren jederzeit.",
            color = GC.DimGreen, fontFamily = Mono, fontSize = 10.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RebootOverlay(fs: FullScreen.Reboot, vm: SimViewModel) {
    var stage by remember { mutableIntStateOf(0) }
    val lines = remember { mutableStateListOf<String>() }
    var dots by remember { mutableIntStateOf(0) }

    LaunchedEffect(fs.id) {
        vm.sound.play(Snd.SWEEP)
        stage = 0
        delay(1800)
        stage = 1
        for (l in FakeData.bootLog) {
            lines.add(l)
            if (l.startsWith("[FAIL]") || l.startsWith("[!!!]")) vm.sound.play(Snd.ERROR_TONE, 0.6f)
            delay(Random.nextLong(350, 750))
        }
        delay(600)
        stage = 2
        vm.sound.play(Snd.DRONE_HIT)
        repeat(12) { dots = it % 4; delay(250) }
        vm.finishFullScreen(fs.id)
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        when (stage) {
            0 -> Text("Gerät wird neu gestartet …", color = Color.White, fontFamily = Mono, fontSize = 16.sp)
            1 -> Column(Modifier.fillMaxSize().padding(16.dp).padding(top = 52.dp)) {
                for (l in lines) {
                    val c = when {
                        l.startsWith("[ OK") -> GC.Green
                        l.startsWith("[WARN") -> Color(0xFFFFC107)
                        else -> GC.Red
                    }
                    Text(l, color = c, fontFamily = Mono, fontSize = 12.sp)
                }
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlitchText("android", 40.sp, color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text(".".repeat(dots + 1), color = GC.Red, fontFamily = Mono, fontSize = 30.sp)
                Spacer(Modifier.height(10.dp))
                Text("it is watching", color = GC.Red.copy(alpha = 0.7f), fontFamily = Mono, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun LoadingOverlay(fs: FullScreen.Loading, vm: SimViewModel) {
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(fs.id) {
        while (progress < 0.97f) {
            progress = (progress + Random.nextFloat() * 0.07f).coerceAtMost(0.97f)
            delay(Random.nextLong(80, 450))
        }
        progress = 0.99f
        delay(1200)
        failed = true
        vm.sound.play(Snd.ERROR_TONE)
        delay(2200)
        vm.finishFullScreen(fs.id)
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xEE000000)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fs.label, color = GC.Green, fontFamily = Mono, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = if (failed) GC.Red else GC.Green,
                trackColor = Color(0xFF1A1A1A)
            )
            Spacer(Modifier.height(8.dp))
            Text("${(progress * 100).toInt()} %", color = GC.Grey, fontFamily = Mono, fontSize = 12.sp)
            if (failed) {
                Spacer(Modifier.height(14.dp))
                Text("FEHLER 0x80${Random.nextInt(1000, 9999)}: VORGANG ABGEBROCHEN", color = GC.Red, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

private data class ProcRow(val name: String, val pid: Int, val cpu: Float)

@Composable
private fun ProcessOverlay(fs: FullScreen.Processes, vm: SimViewModel) {
    var rows by remember {
        mutableStateOf(FakeData.processes.map { ProcRow(it, Random.nextInt(200, 9999), Random.nextFloat() * 6f) })
    }
    var denied by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fs.id) {
        while (true) {
            rows = rows.map {
                val sus = it.name in FakeData.suspicious
                it.copy(cpu = if (sus) 20f + Random.nextFloat() * 75f else Random.nextFloat() * 8f)
            }
            delay(500)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xF0050505)).pointerInput(Unit) { detectTapGestures { } }
            .padding(16.dp).padding(top = 48.dp)
    ) {
        Text("Aufgabenmanager", color = GC.Green, fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Aktive Prozesse (simuliert)", color = GC.DimGreen, fontFamily = Mono, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        for (r in rows) {
            val sus = r.name in FakeData.suspicious
            Row(
                Modifier.fillMaxWidth().clickable { if (sus) { denied = r.name; vm.sound.play(Snd.ERROR_TONE, 0.6f) } }
                    .padding(vertical = 4.dp)
            ) {
                Text(r.name, color = if (sus) GC.Red else GC.Green, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("${r.pid}", color = GC.Grey, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                Text("%.1f%%".format(r.cpu), color = if (sus) GC.Red else GC.Grey, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.width(60.dp), textAlign = TextAlign.End)
            }
        }
        denied?.let {
            Spacer(Modifier.height(10.dp))
            Text("KILL $it: ZUGRIFF VERWEIGERT", color = GC.Red, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        GButton("SCHLIESSEN", { vm.finishFullScreen(fs.id) }, Modifier.fillMaxWidth())
    }
}
