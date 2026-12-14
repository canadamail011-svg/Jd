package de.systemglitch.app

import android.os.Bundle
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {

    private val vm: SimViewModel by viewModels()

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) vm.onFolderPicked(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GlitchTheme {
                Root(vm) { folderPicker.launch(null) }
            }
        }
    }

    /** Sobald die App nicht mehr sichtbar ist, wird die Simulation vollständig beendet. */
    override fun onStop() {
        super.onStop()
        if (vm.running) vm.stopSimulation()
    }
}

@Composable
private fun Root(vm: SimViewModel, pickFolder: () -> Unit) {
    // Beim allerersten Start direkt die Ordnerauswahl öffnen
    LaunchedEffect(Unit) {
        if (vm.folderUri == null && !vm.askedFolderOnce) {
            vm.markAsked()
            pickFolder()
        }
    }

    // Zurück-Taste funktioniert immer: Simulation beenden bzw. zum Hauptmenü
    BackHandler(enabled = vm.screen != Screen.HOME) {
        if (vm.screen == Screen.SIM) vm.stopSimulation() else vm.screen = Screen.HOME
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (vm.screen) {
            Screen.HOME -> HomeScreen(vm, pickFolder)
            Screen.SETTINGS -> SettingsScreen(vm, pickFolder)
            Screen.WALLPAPER -> WallpaperScreen(vm)
            Screen.SIM -> SimScreen(vm)
        }
    }
}
