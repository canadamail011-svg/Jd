package de.systemglitch.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(GC.Panel, RoundedCornerShape(6.dp))
            .border(BorderStroke(1.dp, GC.DimGreen), RoundedCornerShape(6.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun Label(text: String, color: Color = GC.Green, size: Int = 14, bold: Boolean = false) {
    Text(
        text, color = color, fontSize = size.sp, fontFamily = Mono,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
    )
}

@Composable
private fun TopBack(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Label("‹ ZURÜCK", GC.Red, 14, true) }
        Spacer(Modifier.width(8.dp))
        Label(title, GC.Green, 16, true)
    }
}

private fun folderInfo(vm: SimViewModel): String = when {
    vm.folderUri == null -> "Kein Ordner gewählt"
    vm.scanning -> "Scanne Ordner …"
    else -> "${vm.images.size} Bilder · ${vm.videos.size} Videos gefunden"
}

// =====================================================================
//  HOME
// =====================================================================

@Composable
fun HomeScreen(vm: SimViewModel, host: HostActions) {
    val pickFolder = host.pickFolder
    @Suppress("UNUSED_VARIABLE") val tick = host.tick
    val hasOverlay = host.hasOverlay()
    val hasAll = host.hasAllFiles()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        GlitchText("SYSTEM_GLITCH", 32.sp)
        Spacer(Modifier.height(4.dp))
        Label("v6.6.6 · FIKTIVE HORROR-SIMULATION", GC.DimGreen, 12)
        Spacer(Modifier.height(24.dp))

        Panel {
            Label("MEDIENORDNER", GC.Green, 13, true)
            Spacer(Modifier.height(6.dp))
            Label(if (vm.folderUri == null) "—" else vm.folderLabel, GC.Grey, 13)
            Spacer(Modifier.height(4.dp))
            Label(folderInfo(vm), if (vm.folderUri == null) GC.Red else GC.Green, 14, true)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton(if (vm.folderUri == null) "ORDNER WÄHLEN" else "ORDNER WECHSELN", pickFolder)
                if (vm.folderUri != null) GButton("NEU SCANNEN", { vm.rescan() }, enabled = !vm.scanning)
            }
        }

        Spacer(Modifier.height(20.dp))
        Panel {
            Label("ÜBER ALLE APPS (OVERLAY-MODUS)", GC.Red, 13, true)
            Spacer(Modifier.height(6.dp))
            Label(
                "Pop-ups, Bilder, Videos mit Ton, Glitch, Fake-Sperrbildschirm und Neustart erscheinen über allen " +
                    "anderen Apps und dem Startbildschirm. Eine Benachrichtigung mit BEENDEN-Knopf bleibt immer sichtbar; " +
                    "jedes Vollbild-Overlay hat ein ✕, die Zurück-Taste schließt es.",
                GC.Grey, 12
            )
            Spacer(Modifier.height(10.dp))
            Label(
                if (hasOverlay) "✔ Einblenden über anderen Apps erlaubt" else "✘ Einblenden über anderen Apps fehlt",
                if (hasOverlay) GC.Green else GC.Red, 12, true
            )
            if (!hasOverlay) {
                Spacer(Modifier.height(6.dp))
                GButton("ERLAUBEN", host.openOverlaySettings)
            }
            Spacer(Modifier.height(8.dp))
            Label(
                if (hasAll) "✔ Alle-Dateien-Zugriff (für Hintergrund-Sicherung)" else "✘ Alle-Dateien-Zugriff nicht erteilt (optional)",
                if (hasAll) GC.Green else GC.DimGreen, 12, true
            )
            if (!hasAll) {
                Spacer(Modifier.height(6.dp))
                GButton("ERLAUBEN", host.requestAllFiles)
            }
            Spacer(Modifier.height(12.dp))
            if (OverlayState.running) {
                GButton("■ OVERLAY BEENDEN", host.stopOverlay, Modifier.fillMaxWidth(), GC.Red)
            } else {
                GButton("⚡ ÜBER ALLE APPS STARTEN", host.startOverlay, Modifier.fillMaxWidth(), GC.Red)
            }
        }

        Spacer(Modifier.height(20.dp))
        GButton("▶  SIMULATION NUR IN DER APP", { vm.startSimulation() }, Modifier.fillMaxWidth(), GC.Red)
        Spacer(Modifier.height(10.dp))
        GButton("HINTERGRUNDBILD", { vm.screen = Screen.WALLPAPER }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        GButton("EINSTELLUNGEN", { vm.screen = Screen.SETTINGS }, Modifier.fillMaxWidth())

        Spacer(Modifier.height(24.dp))
        Label(
            "Alles hier ist Fiktion. Es wird nichts gesperrt, gelöscht oder gesendet. " +
                "Deine Medien werden nur gelesen. Die Simulation lässt sich jederzeit mit der " +
                "Zurück-Taste oder dem BEENDEN-Knopf stoppen; Navigation und Notruf bleiben aktiv.",
            GC.DimGreen, 11
        )
        if (vm.images.isEmpty() && vm.videos.isEmpty() && vm.folderUri != null && !vm.scanning) {
            Spacer(Modifier.height(10.dp))
            Label("Im Ordner wurden keine Bilder/Videos gefunden – es laufen dann nur Text- und Soundeffekte.", GC.Red, 11)
        }
    }
}

// =====================================================================
//  EINSTELLUNGEN
// =====================================================================

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Label(title, GC.Green, 14) }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GC.Green, checkedTrackColor = Color(0xFF0B3D17),
                uncheckedThumbColor = GC.Grey, uncheckedTrackColor = Color(0xFF222222)
            )
        )
    }
}

@Composable
fun SettingsScreen(vm: SimViewModel, host: HostActions) {
    val pickFolder = host.pickFolder
    val sliderColors = SliderDefaults.colors(
        thumbColor = GC.Red, activeTrackColor = GC.Red, inactiveTrackColor = Color(0xFF330000)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TopBack("EINSTELLUNGEN") { vm.screen = Screen.HOME }
        Spacer(Modifier.height(12.dp))

        Panel {
            Label("MEDIENORDNER", GC.Green, 13, true)
            Spacer(Modifier.height(6.dp))
            Label(if (vm.folderUri == null) "Kein Ordner gewählt" else vm.folderLabel, GC.Grey, 13)
            Label(folderInfo(vm), GC.Green, 13, true)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton(if (vm.folderUri == null) "WÄHLEN" else "WECHSELN", pickFolder)
                if (vm.folderUri != null) GButton("NEU SCANNEN", { vm.rescan() }, enabled = !vm.scanning)
            }
        }

        Spacer(Modifier.height(14.dp))
        Panel {
            Label("MEDIEN", GC.Green, 13, true)
            SwitchRow("Bilder als Pop-ups", vm.imagesEnabled) { vm.updateImagesEnabled(it) }
            SwitchRow("Videos abspielen (mit Ton)", vm.videosEnabled) { vm.updateVideosEnabled(it) }
            SwitchRow("Horror-Effekte (Glitch, Flackern, Schock-Sounds)", vm.effectsEnabled) { vm.updateEffectsEnabled(it) }
            SwitchRow("Overlay-Modus: Hintergrundbild zufällig ändern (wird am Ende wiederhergestellt)", vm.autoWallpaper) { vm.updateAutoWallpaper(it) }
        }

        Spacer(Modifier.height(14.dp))
        Panel {
            Label("SOUNDLAUTSTÄRKE · ${(vm.volume * 100).roundToInt()} %", GC.Green, 13, true)
            Slider(value = vm.volume, onValueChange = { vm.updateVolume(it) }, colors = sliderColors)
            Spacer(Modifier.height(8.dp))
            val freqName = listOf("sehr selten", "selten", "mittel", "oft", "sehr oft")[vm.frequency - 1]
            Label("HÄUFIGKEIT DER EREIGNISSE · $freqName", GC.Green, 13, true)
            Slider(
                value = vm.frequency.toFloat(), onValueChange = { vm.updateFrequency(it.roundToInt().coerceIn(1, 5)) },
                valueRange = 1f..5f, steps = 3, colors = sliderColors
            )
        }

        Spacer(Modifier.height(14.dp))
        Panel {
            Label("SIMULATION", GC.Green, 13, true)
            Label(if (vm.running) "Status: läuft" else "Status: gestoppt", if (vm.running) GC.Red else GC.Grey, 13)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("▶ STARTEN", { vm.startSimulation() }, color = GC.Red, enabled = !vm.running)
                GButton("■ BEENDEN", { vm.stopSimulation() }, color = GC.Red, enabled = vm.running)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// =====================================================================
//  HINTERGRUNDBILD
// =====================================================================

@Composable
fun WallpaperScreen(vm: SimViewModel) {
    var selected by remember { mutableStateOf<MediaItem?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TopBack("HINTERGRUNDBILD") { vm.screen = Screen.HOME }
        Spacer(Modifier.height(8.dp))
        Label(
            "Wähle ein Bild aus deinem Ordner. Das aktuelle Hintergrundbild wird vorher – soweit Android " +
                "es erlaubt – gesichert und kann wiederhergestellt werden.",
            GC.Grey, 12
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GButton("ORIGINAL WIEDERHERSTELLEN", { confirmRestore = true }, color = GC.Red,
                enabled = vm.wallpaperChanged && !vm.wallpaperBusy)
        }
        Spacer(Modifier.height(4.dp))
        Label(
            if (vm.wallpaperChanged) "Hintergrund wurde von dieser App geändert." else "Hintergrund ist unverändert.",
            if (vm.wallpaperChanged) GC.Red else GC.DimGreen, 11
        )
        Spacer(Modifier.height(10.dp))

        if (vm.images.isEmpty()) {
            Label("Keine Bilder vorhanden. Wähle zuerst einen Medienordner.", GC.Red, 13)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(vm.images, key = { it.uri.toString() }) { item ->
                    val bmp by rememberBitmap(item.uri, 256)
                    Column(
                        Modifier.aspectRatio(1f)
                            .background(GC.Panel)
                            .border(1.dp, GC.DimGreen)
                            .clickable { selected = item }
                    ) {
                        bmp?.let {
                            Image(
                                bitmap = it, contentDescription = item.name,
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    selected?.let { item ->
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = Color(0xFF111111),
            title = { Label("Als Hintergrund setzen?", GC.Red, 16, true) },
            text = {
                Column {
                    val bmp by rememberBitmap(item.uri, 600)
                    bmp?.let {
                        Image(
                            bitmap = it, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(200.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Label(item.name, GC.Grey, 11)
                    Spacer(Modifier.height(10.dp))
                    GButton("STARTBILDSCHIRM", { vm.setWallpaper(item, WallTarget.HOME); selected = null }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    GButton("SPERRBILDSCHIRM", { vm.setWallpaper(item, WallTarget.LOCK); selected = null }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    GButton("BEIDE", { vm.setWallpaper(item, WallTarget.BOTH); selected = null }, Modifier.fillMaxWidth(), GC.Red)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { selected = null }) { Label("ABBRECHEN", GC.Grey, 13, true) } }
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            containerColor = Color(0xFF111111),
            title = { Label("Original wiederherstellen?", GC.Red, 16, true) },
            text = {
                Label(
                    if (vm.hasWallpaperBackup()) "Das gesicherte Original wird als Hintergrund gesetzt."
                    else "Es gibt keine Sicherung – der Hintergrund wird auf den System-Standard zurückgesetzt.",
                    GC.Grey, 13
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmRestore = false; vm.restoreWallpaper() }) { Label("JA", GC.Red, 14, true) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Label("NEIN", GC.Grey, 14, true) } }
        )
    }
}
