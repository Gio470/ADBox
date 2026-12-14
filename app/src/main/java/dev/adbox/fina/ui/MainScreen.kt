package dev.adbox.fina.ui

import dev.adbox.fina.ui.component.bottombar.PagerNavigationSpringSpec
import dev.adbox.fina.ui.component.bottombar.LocalMainPagerState
import io.github.fletchmckee.liquid.rememberLiquidState
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults.flingBehavior
import androidx.compose.foundation.pager.PagerDefaults.pageNestedScrollConnection
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import dev.adbox.fina.ui.component.bottombar.BottomBarDestination
import dev.adbox.fina.ui.component.bottombar.FloatingBar
import dev.adbox.fina.ui.component.bottombar.FloatingBarConfig
import dev.adbox.fina.ui.component.bottombar.FloatingBarVisibilityState
import dev.adbox.fina.ui.component.bottombar.MainPagerState
import dev.adbox.fina.ui.component.bottombar.NavBarVisibilityConfig
import dev.adbox.fina.ui.component.bottombar.NavigationBadgeState
import dev.adbox.fina.ui.component.bottombar.coui.CouiFloatingBarReservedHeight
import dev.adbox.fina.ui.component.bottombar.isRealTimeBlurAvailable
import dev.adbox.fina.ui.component.bottombar.navBarLiquefiable
import dev.adbox.fina.ui.component.bottombar.rememberFloatingBarVisibilityState
import dev.adbox.fina.ui.component.bottombar.rememberMainPagerState
import dev.adbox.fina.ui.navigation3.LocalNavigator
import dev.adbox.fina.ui.navigation3.Route
import dev.adbox.fina.ui.util.rememberContentReady
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

/**
 * The tabs and the floating bar over them.
 *
 * [tab] is owned by the caller, because it has to outlive this screen while a page covers it.
 * [locked] keeps the user on the current tab, and [onLocked] says why when they try to leave.
 */
@Composable
fun MainScreen(
    tab: BottomBarDestination,
    onTabChange: (BottomBarDestination) -> Unit,
    badges: NavigationBadgeState,
    locked: Boolean,
    onLocked: () -> Unit,
    page: @Composable (BottomBarDestination, bottomPadding: Dp) -> Unit,
) {
    val destinations = NavBarVisibilityConfig.visibleDestinations()
    // [tab] may change while a page covers this screen, so the pager starts from it each time instead
    // of restoring the page it was left on.
    val currentDestinations by rememberUpdatedState(destinations)
    val pagerState = remember {
        PagerState(currentPage = destinations.indexOf(tab).coerceAtLeast(0)) { currentDestinations.size }
    }
    val mainPagerState = rememberMainPagerState(pagerState = pagerState, destinations = destinations)
    SideEffect {
        mainPagerState.locked = locked
        mainPagerState.onLocked = onLocked
    }

    val currentOnTabChange by rememberUpdatedState(onTabChange)
    LaunchedEffect(mainPagerState, destinations) {
        mainPagerState.syncToDestinations()
        snapshotFlow { mainPagerState.pagerState.settledPage }.collect { mainPagerState.syncPage() }
    }
    LaunchedEffect(mainPagerState) {
        // The first value is the tab this screen was opened with.
        snapshotFlow { mainPagerState.selectedDestination }.drop(1).collect { currentOnTabChange(it) }
    }
    LaunchedEffect(mainPagerState, tab) {
        if (tab in destinations) mainPagerState.animateToDestination(tab, force = true) else currentOnTabChange(mainPagerState.selectedDestination)
    }
    MainScreenBackHandler(mainPagerState)

    CompositionLocalProvider(LocalMainPagerState provides mainPagerState) {
        val contentReady = rememberContentReady()
        val renderPagerPages = contentReady || mainPagerState.isNavigating
        var pagerWarmed by remember { mutableStateOf(false) }
        LaunchedEffect(contentReady) {
            if (contentReady) delay(250)
            pagerWarmed = contentReady
        }
        // FinaSU's adjustable glass bar; without it the bar is COUI's own.
        val liquidState = if (FloatingBarConfig.glass && isRealTimeBlurAvailable()) rememberLiquidState() else null
        val barVisibility = rememberFloatingBarVisibilityState()
        FloatingNavHost(
            visibility = barVisibility,
            bar = { backdrop ->
                FloatingBar(
                    navigationBadge = if (FloatingBarConfig.badges) badges else NavigationBadgeState(),
                    liquidState = liquidState,
                    backdrop = backdrop,
                    onUserInteraction = { barVisibility.onUserInteraction() },
                )
            },
        ) { bottomPadding ->
            Box(modifier = Modifier.navBarLiquefiable(liquidState)) {
                HorizontalPager(
                    state = mainPagerState.pagerState,
                    beyondViewportPageCount = when {
                        pagerWarmed -> destinations.lastIndex
                        renderPagerPages -> 1
                        else -> 0
                    },
                    overscrollEffect = null,
                    userScrollEnabled = FloatingBarConfig.pageSwipe && !locked,
                    pageNestedScrollConnection = pageNestedScrollConnection(
                        state = mainPagerState.pagerState,
                        orientation = Orientation.Horizontal,
                    ),
                    flingBehavior = flingBehavior(
                        state = mainPagerState.pagerState,
                        snapAnimationSpec = PagerNavigationSpringSpec,
                    ),
                ) { index ->
                    val destination = destinations.getOrNull(index)
                    if (destination != null && (renderPagerPages || index == mainPagerState.pagerState.settledPage)) {
                        // Keyboard focus that loses its place must not land on a tab that is not shown:
                        // the pager would scroll there.
                        Box(
                            Modifier
                                .focusProperties { onEnter = { if (index != mainPagerState.selectedPage) cancelFocusChange() } }
                                .focusGroup()
                        ) { page(destination, bottomPadding) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavHost(
    visibility: FloatingBarVisibilityState,
    bar: @Composable (com.itos.coui.backdrop.CouiBackdrop?) -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    val barVisible = (!FloatingBarConfig.autoHide || visibility.visible) && (!FloatingBarConfig.swipeHide || !visibility.isScrollingDown)
    val couiBackdrop = if (Build.VERSION.SDK_INT >= 34) {
        rememberCouiBackdrop()
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(visibility.connection)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (couiBackdrop != null) Modifier.couiBackdrop(couiBackdrop) else Modifier),
        ) {
            content(CouiFloatingBarReservedHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
        }
        AnimatedVisibility(
            visible = barVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            bar(couiBackdrop)
        }
    }
}

/** Back returns to the first tab before it leaves the app. */
@Composable
private fun MainScreenBackHandler(mainState: MainPagerState) {
    val navigator = LocalNavigator.current
    val enabled by remember(navigator, mainState) {
        derivedStateOf {
            navigator.current() is Route.Main && mainState.selectedDestination != BottomBarDestination.Home
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = {
            // A second back right after a page closed was meant for that page.
            if (!navigator.wasJustPopped()) mainState.animateToDestination(BottomBarDestination.Home)
        },
    )
}
