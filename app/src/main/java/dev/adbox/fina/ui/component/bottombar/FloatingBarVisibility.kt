package dev.adbox.fina.ui.component.bottombar

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Stable
class FloatingBarVisibilityState internal constructor(
    private val scope: CoroutineScope,
) {

    /** Whether the content is currently being scrolled downwards. */
    var isScrollingDown by mutableStateOf(false)
        private set

    /** Whether the bar should currently be shown when the auto-hide timer is armed. */
    var visible by mutableStateOf(true)
        private set

    private var hideJob: Job? = null
    private var hideAtUptime = 0L
    private var autoHideArmed = false

    private var scrollOffset by mutableFloatStateOf(0f)
    private var previousScrollOffset by mutableFloatStateOf(0f)

    /** Watches content scrolling to flip [isScrollingDown] and restart the auto-hide timer. */
    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val delta = available.y
            if (delta != 0f) {
                onUserInteraction()
                val newOffset = scrollOffset + delta
                scrollOffset = newOffset
                val scrollDelta = previousScrollOffset - newOffset
                if (abs(scrollDelta) > THRESHOLD) {
                    isScrollingDown = scrollDelta > 0
                    previousScrollOffset = newOffset
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            previousScrollOffset = scrollOffset
            return super.onPostFling(consumed, available)
        }
    }

    /** The user touched the bar or scrolled the content: show the bar and re-arm the timer. */
    fun onUserInteraction() {
        visible = true
        armAutoHide()
    }

    /** Force a fully visible idle state, e.g. when the app returns to the foreground. */
    fun reset() {
        onUserInteraction()
        isScrollingDown = false
        scrollOffset = 0f
        previousScrollOffset = 0f
    }

    internal fun applyConfig(autoHide: Boolean) {
        if (autoHide == autoHideArmed) return
        autoHideArmed = autoHide
        if (autoHide) {
            armAutoHide()
        } else {
            hideJob?.cancel()
            hideJob = null
        }
    }

    private fun armAutoHide() {
        if (!autoHideArmed) return
        hideAtUptime = SystemClock.uptimeMillis() + AUTO_HIDE_DELAY_MS
        if (hideJob?.isActive == true) return
        hideJob = scope.launch {
            while (true) {
                val remaining = hideAtUptime - SystemClock.uptimeMillis()
                if (remaining <= 0L) break
                delay(remaining)
            }
            visible = false
        }
    }

    private companion object {
        const val THRESHOLD = 50f
    }
}

@Composable
fun rememberFloatingBarVisibilityState(): FloatingBarVisibilityState {
    val autoHide = FloatingBarConfig.autoHide
    val scope = rememberCoroutineScope()
    val state = remember(scope) { FloatingBarVisibilityState(scope) }
    SideEffect { state.applyConfig(autoHide) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (autoHide || FloatingBarConfig.swipeHide) {
            state.reset()
        }
    }
    return state
}

private const val AUTO_HIDE_DELAY_MS = 3_000L
