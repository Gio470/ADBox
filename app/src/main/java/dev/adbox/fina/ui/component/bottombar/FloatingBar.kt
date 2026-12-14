package dev.adbox.fina.ui.component.bottombar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import io.github.fletchmckee.liquid.LiquidState
import dev.adbox.fina.ui.component.bottombar.coui.CouiFloatingBar
import dev.adbox.fina.ui.component.MorphDigits

/**
 * Floating bottom navigation bar rendered above the page content.
 *
 * It is COUI's bar, unless the adjustable glass ([FloatingBarConfig.glass]) is on: then [liquidState]
 * is set and the bar is FinaSU's own frosted panel, as a [Standard][FloatingBarStandard] capsule or
 * the expanding [Drawer][FloatingBarDrawer].
 */
@Composable
internal fun FloatingBar(
    navigationBadge: NavigationBadgeState,
    liquidState: LiquidState?,
    backdrop: CouiBackdrop?,
    onUserInteraction: () -> Unit,
) {
    if (liquidState == null) {
        CouiFloatingBar(navigationBadge, onUserInteraction, backdrop)
        return
    }
    val mainPagerState = LocalMainPagerState.current
    val destinations = mainPagerState.destinations
    val selectedIndex = mainPagerState.selectedPage

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        val horizontalPadding = when {
            maxWidth > 600.dp -> 32.dp
            maxWidth > 400.dp -> 24.dp
            else -> 16.dp
        }
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .wrapContentWidth()
                    .clip(CircleShape)
                    .navBarGlassEffect(liquidState),
                shape = CircleShape,
                color = Color.Transparent,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                if (FloatingBarConfig.style == FloatingBarStyle.Drawer) {
                    FloatingBarDrawer(
                        destinations = destinations,
                        selectedIndex = selectedIndex,
                        badge = { badgeFor(it, navigationBadge) },
                        onSelect = {
                            if (it == mainPagerState.selectedDestination) return@FloatingBarDrawer
                            onUserInteraction()
                            mainPagerState.animateToDestination(it)
                        },
                    )
                } else {
                    FloatingBarStandard(
                        destinations = destinations,
                        selectedIndex = selectedIndex,
                        badge = { badgeFor(it, navigationBadge) },
                        onSelect = {
                            onUserInteraction()
                            mainPagerState.animateToDestination(it)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FloatingBadge(count: Int) {
    Badge(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) { MorphDigits(value = count.toString()) }
}
