package dev.adbox.toolkit

import dev.adbox.fina.ui.theme.LookConfig
import android.content.Intent
import android.graphics.Color
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Density
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.adbox.fina.ui.theme.FontConfig
import dev.adbox.toolkit.model.deviceAttached
import dev.adbox.toolkit.ui.ADBoxShell

class MainActivity : ComponentActivity() {
    private val model get() = (application as ADBoxApplication).model

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        var contentReady = false
        val started = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { !contentReady || SystemClock.uptimeMillis() - started < SPLASH_MILLIS }

        FontConfig.load()
        if (savedInstanceState == null) openAttached(intent)

        setContent {
            val dark = LookConfig.isDark
            DisposableEffect(dark) {
                val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(clear, clear)
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }
            val density = LocalDensity.current
            val scale = LookConfig.pageScale
            CompositionLocalProvider(
                LocalUriHandler provides safeUriHandler(),
                LocalDensity provides remember(density, scale) { Density(density.density * scale, density.fontScale) },
            ) {
                ADBoxShell(model)
                SideEffect { contentReady = true }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openAttached(intent)
    }

    /** Android opens ADBox with this when a device is plugged in, and has already given it access to the device. */
    private fun openAttached(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)?.let { model.deviceAttached(it) }
    }

    override fun onResume() { super.onResume(); model.uiResumed = true }
    override fun onPause() { model.uiResumed = false; super.onPause() }
    override fun onStart() { super.onStart(); model.setUiVisible(true) }
    override fun onStop() { model.setUiVisible(false); super.onStop() }

    private companion object { const val SPLASH_MILLIS = 500L }
}

/** Opens links, and says so when nothing on the phone can. */
@Composable private fun safeUriHandler(): UriHandler {
    val context = LocalContext.current
    val system = LocalUriHandler.current
    return remember(context, system) {
        object : UriHandler {
            override fun openUri(uri: String) {
                try { system.openUri(uri) } catch (_: IllegalArgumentException) { Toast.makeText(context, R.string.external_link_open_failed, Toast.LENGTH_SHORT).show() }
            }
        }
    }
}
