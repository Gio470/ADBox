package dev.adbox.fina.ui.component.bottombar

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.annotation.StringRes
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import dev.adbox.toolkit.R

/** How the pager settles on a tab. */
val PagerNavigationSpringSpec: SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

class MainPagerState(
    val pagerState: PagerState,
    private val coroutineScope: CoroutineScope,
    destinations: List<BottomBarDestination>,
) {
    /** The destinations the pager holds right now, in the order the bar shows them. */
    var destinations by mutableStateOf(destinations)
        internal set

    /**
     * The destination the user is on. It is the source of truth rather than the pager index: a
     * hidden destination shifts the index of every destination after it, so the index alone would
     * lose the user's place when the visible list changes.
     */
    var selectedDestination by mutableStateOf(
        destinations.getOrElse(pagerState.currentPage) { BottomBarDestination.Home }
    )
        private set

    /** Position of [selectedDestination] in the visible destinations, for the selection indicator. */
    val selectedPage: Int get() = destinations.indexOf(selectedDestination).coerceAtLeast(0)

    var isNavigating by mutableStateOf(false)
        private set

    /** While set, only the app itself changes tabs. [onLocked] tells the user why theirs did not change. */
    internal var locked = false
    internal var onLocked: () -> Unit = {}

    private var navJob: Job? = null

    fun animateToDestination(destination: BottomBarDestination, force: Boolean = false) {
        val targetIndex = destinations.indexOf(destination)
        if (targetIndex < 0 || destination == selectedDestination) return
        if (locked && !force) {
            onLocked()
            return
        }

        navJob?.cancel()

        selectedDestination = destination
        isNavigating = true

        navJob = coroutineScope.launch {
            val myJob = coroutineContext.job
            try {
                pagerState.animateScrollToPage(targetIndex, animationSpec = PagerNavigationSpringSpec)
            } finally {
                if (navJob == myJob) {
                    isNavigating = false
                    syncPage()
                }
            }
        }
    }

    fun syncPage() {
        if (isNavigating) return
        val settled = destinations.getOrNull(pagerState.settledPage) ?: return
        if (settled != selectedDestination) {
            selectedDestination = settled
        }
    }

    /**
     * Follow a change of the visible destinations: the selected destination keeps its place, and
     * only a destination that was itself hidden falls back to home.
     */
    suspend fun syncToDestinations() {
        navJob?.cancel()
        val index = destinations.indexOf(selectedDestination).coerceAtLeast(0)
        if (index != pagerState.currentPage) {
            pagerState.scrollToPage(index)
        }
        selectedDestination = destinations[index]
    }
}

@Composable
fun rememberMainPagerState(pagerState: PagerState, destinations: List<BottomBarDestination>): MainPagerState {
    val coroutineScope = rememberCoroutineScope()
    val state = remember(pagerState, coroutineScope) { MainPagerState(pagerState, coroutineScope, destinations) }
    state.destinations = destinations
    return state
}

val LocalMainPagerState = staticCompositionLocalOf<MainPagerState> { error("LocalMainPagerState not provided") }

/** How many targets wait on each tab: connected ADB devices on Tools, a Fastboot device, a recovery asking for a ZIP. */
@Immutable
data class NavigationBadgeState(
    val adb: Int = 0,
    val fastboot: Int = 0,
    val sideload: Int = 0,
)

enum class BottomBarDestination(
    @get:StringRes val label: Int,
    val iconSelected: ImageVector,
    val iconNotSelected: ImageVector,
) {
    Home(R.string.home, Icons.Filled.Home, Icons.Outlined.Home),
    Tools(R.string.tools, Icons.Filled.Build, Icons.Outlined.Build),
    Fastboot(R.string.fastboot, Icons.Filled.DeveloperBoard, Icons.Outlined.DeveloperBoard),
    Sideload(R.string.sideload, Icons.Filled.SystemUpdate, Icons.Outlined.SystemUpdate),
    Setting(R.string.settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

/** The number on a tab, or null for none. */
internal fun badgeFor(destination: BottomBarDestination, state: NavigationBadgeState): Int? = when (destination) {
    BottomBarDestination.Tools -> state.adb
    BottomBarDestination.Fastboot -> state.fastboot
    BottomBarDestination.Sideload -> state.sideload
    else -> 0
}.takeIf { it > 0 }
