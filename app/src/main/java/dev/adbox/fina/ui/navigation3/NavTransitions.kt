package dev.adbox.fina.ui.navigation3

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.LayoutDirection

/** How a page comes in. */
internal fun pushTransform(layoutDirection: LayoutDirection): ContentTransform =
    ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        ) { width -> if (layoutDirection == LayoutDirection.Rtl) -width else width },
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        ) { width -> if (layoutDirection == LayoutDirection.Rtl) width / 4 else -width / 4 } + fadeOut(
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        ),
    )

internal fun popTransform(layoutDirection: LayoutDirection): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        ) { width -> if (layoutDirection == LayoutDirection.Rtl) -width else width } + fadeOut(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        ),
        targetContentZIndex = -1f,
    )
