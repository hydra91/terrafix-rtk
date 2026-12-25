package id.terrafix.rtk

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import id.terrafix.rtk.ui.shell.MainShellScreen
import id.terrafix.rtk.ui.theme.TerraFixTheme
import id.terrafix.rtk.ui.theme.ThemeStyle

class MainActivity : ComponentActivity() {
    private val container get() = (application as TerraFixApp).container

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()

        setContent {
            val settings by container.activeSettings.collectAsState()
            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            TerraFixTheme(
                themeMode = settings.themeMode,
                themePreset = settings.themePreset,
                highContrast = settings.themeStyle == ThemeStyle.OUTDOOR_HIGH_CONTRAST
            ) {
                MainShellScreen(container = container)
            }
        }
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_CONNECT
            perms += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        permLauncher.launch(perms.toTypedArray())
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && container.activeSettings.value.volumeKeyMeasure) {
            container.volumeKeyMeasure.tryEmit(Unit)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
