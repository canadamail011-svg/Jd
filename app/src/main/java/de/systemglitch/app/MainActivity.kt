package de.systemglitch.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat

/** Aktionen, die nur die Activity ausführen kann (Berechtigungen, Dienst, Ordnerauswahl). */
class HostActions(
    val pickFolder: () -> Unit,
    val startOverlay: () -> Unit,
    val stopOverlay: () -> Unit,
    val openOverlaySettings: () -> Unit,
    val requestAllFiles: () -> Unit,
    val hasOverlay: () -> Boolean,
    val hasAllFiles: () -> Boolean
) {
    /** Wird bei onResume erhöht, damit Berechtigungsstatus neu gelesen wird. */
    var tick by mutableIntStateOf(0)
}

class MainActivity : ComponentActivity() {

    private val vm: SimViewModel by viewModels()

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) vm.onFolderPicked(uri)
        }

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { launchOverlayService() }

    private val host by lazy {
        HostActions(
            pickFolder = { folderPicker.launch(null) },
            startOverlay = { startOverlayMode() },
            stopOverlay = { OverlayService.stop(this) },
            openOverlaySettings = { openOverlaySettings() },
            requestAllFiles = { requestAllFiles() },
            hasOverlay = { Settings.canDrawOverlays(this) },
            hasAllFiles = { Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager() }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GlitchTheme {
                Root(vm, host)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        host.tick++
    }

    /** Sobald die App nicht mehr sichtbar ist, wird die In-App-Simulation vollständig beendet. */
    override fun onStop() {
        super.onStop()
        if (vm.running) vm.stopSimulation()
    }

    // ---------- Overlay-Modus ----------

    private fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun requestAllFiles() {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun startOverlayMode() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Bitte „Über anderen Apps einblenden“ erlauben und danach erneut starten.", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        launchOverlayService()
    }

    private fun launchOverlayService() {
        if (!Settings.canDrawOverlays(this)) return
        OverlayService.start(this)
        Toast.makeText(this, "Läuft. Beenden: Benachrichtigung → BEENDEN.", Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }
}

@Composable
private fun Root(vm: SimViewModel, host: HostActions) {
    // Beim allerersten Start direkt die Ordnerauswahl öffnen
    LaunchedEffect(Unit) {
        if (vm.folderUri == null && !vm.askedFolderOnce) {
            vm.markAsked()
            host.pickFolder()
        }
    }

    // Zurück-Taste funktioniert immer: Simulation beenden bzw. zum Hauptmenü
    BackHandler(enabled = vm.screen != Screen.HOME) {
        if (vm.screen == Screen.SIM) vm.stopSimulation() else vm.screen = Screen.HOME
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (vm.screen) {
            Screen.HOME -> HomeScreen(vm, host)
            Screen.SETTINGS -> SettingsScreen(vm, host)
            Screen.WALLPAPER -> WallpaperScreen(vm)
            Screen.SIM -> SimScreen(vm)
        }
    }
}
