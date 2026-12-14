package dev.adbox.fina.ui.screen.home

import androidx.compose.runtime.Immutable
import dev.adbox.fina.ui.component.rebootlistpopup.RebootOption

enum class HomeStatus { Connected, Found, None }

/** Everything the home page shows about the connected device, whichever layout draws it. */
@Immutable
data class HomeState(
    val status: HomeStatus,
    val title: String,
    val summary: String,
    /** How the device is connected, such as "ADB" or "FASTBOOT". Blank without one. */
    val mode: String,
    /** Empty without a device. The first ones matter most. */
    val facts: List<HomeFact>,
    val canCapture: Boolean,
    val enabled: Boolean,
) {
    val connected: Boolean get() = status == HomeStatus.Connected
}

@Immutable
data class HomeFact(val label: String, val value: String)

@Immutable
data class HomeActions(
    val onConnections: () -> Unit,
    val onScreenshot: () -> Unit,
    val onReboot: (RebootOption) -> Unit,
)
