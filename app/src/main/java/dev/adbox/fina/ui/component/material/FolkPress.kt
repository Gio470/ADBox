package dev.adbox.fina.ui.component.material

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Scale on press instead of a ripple. Pair it with `indication = null` on the clickable and the
 * same [MutableInteractionSource]; a press must still feel like something, so callers should also
 * fire a haptic.
 */
@Composable
fun Modifier.folkPressScale(
    interactionSource: MutableInteractionSource,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        // Squeeze in fast so even a quick tap reads; release uses the spring.
        animationSpec = if (pressed) tween(durationMillis = 80) else spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "folkPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
