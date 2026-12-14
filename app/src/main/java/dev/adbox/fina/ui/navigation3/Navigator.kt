package dev.adbox.fina.ui.navigation3

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/**
 * Simple navigation helper that owns a navigation3 back stack.
 * Supports push/pop/popUntil over the shared [NavBackStack].
 */
class Navigator(
    val backStack: NavBackStack<NavKey>,
) {

    private var lastPopAt by mutableStateOf(0L)

    fun wasJustPopped(): Boolean = lastPopAt > 0L && SystemClock.elapsedRealtime() - lastPopAt < 600L

    /**
     * Push a key onto the back stack, idempotently: a double tap pushing the same route value
     * twice is a duplicate contentKey (rejected by the runtime), so skip keys already present.
     * Routes needing multiple live instances carry unique values instead.
     */
    fun push(key: NavKey) {
        if (key !in backStack) {
            backStack.add(key)
        }
    }

    /**
     * Pop the top key if present.
     */
    fun pop() {
        if (backStack.size > 1) {
            lastPopAt = SystemClock.elapsedRealtime()
            backStack.removeLastOrNull()
        }
    }

    /**
     * Pop until predicate matches the top key.
     */
    fun popUntil(predicate: (NavKey) -> Boolean) {
        var changed = false
        while (backStack.size > 1 && !predicate(backStack.last())) {
            backStack.removeAt(backStack.lastIndex)
            changed = true
        }
        if (changed) lastPopAt = SystemClock.elapsedRealtime()
    }

    /**
     * Get current NavKey on the back stack.
     */
    fun current() = backStack.lastOrNull()

    /**
     * Get current size of back stack.
     */
    fun backStackSize() = backStack.size
}

@Composable
fun rememberNavigator(startRoute: Route): Navigator {
    val backStack = rememberNavBackStack(startRoute)
    return remember(backStack) { Navigator(backStack) }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> {
    error("LocalNavigator not provided")
}
