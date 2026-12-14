package dev.adbox.fina.ui.theme

import com.materialkolor.rememberDynamicColorScheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.theme.CouiTheme
import dev.adbox.fina.ui.coui.CouiShapes
import dev.adbox.fina.ui.coui.folkCouiColorScheme
import dev.adbox.fina.ui.coui.nativeCouiColorScheme

// Default dark ripple alpha (~10% pressed) is nearly invisible on near-black surfaces, so boost
// it for a clear press feedback at night. Light mode keeps Compose's default.
private val DarkRippleAlpha = RippleAlpha(
    draggedAlpha = 0.32f,
    focusedAlpha = 0.24f,
    hoveredAlpha = 0.16f,
    pressedAlpha = 0.24f,
)

/** FinaSU's COUI look. Its colors are COUI's own until a key color is chosen. */
@Composable
fun FinaTheme(content: @Composable () -> Unit) {
    val darkTheme = LookConfig.isDark
    val keyColor = LookConfig.keyColor

    val colorScheme = if (keyColor == 0) {
        remember(darkTheme) { nativeCouiColorScheme(darkTheme) }
    } else {
        rememberDynamicColorScheme(
            seedColor = Color(keyColor),
            isDark = darkTheme,
            isAmoled = false,
            style = LookConfig.paletteStyle,
            specVersion = LookConfig.colorSpec.effectiveFor(LookConfig.paletteStyle),
        ).withSemanticError(darkTheme).animateAsState()
    }

    val fontFamily = remember(FontConfig.fontMode, FontConfig.customFontFilename) { FontConfig.fontFamily }

    // The two COUI themes below are separate calls. Moving the pages between them keeps their state;
    // composing them anew would stop whatever they were doing.
    val pages = remember { movableContentOf<@Composable () -> Unit> { it() } }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = remember(fontFamily) { getTypography(fontFamily) },
        shapes = CouiShapes,
        content = {
            // alpha28 has no non-deprecated way to override the ripple alpha, so the constructor is
            // suppressed rather than the alpha left at a value that disappears on near-black.
            @Suppress("DEPRECATION")
            val rippleConfiguration = if (darkTheme) {
                RippleConfiguration(rippleAlpha = DarkRippleAlpha)
            } else {
                LocalRippleConfiguration.current
            }
            CompositionLocalProvider(LocalRippleConfiguration provides rippleConfiguration) {
                ProvideCouiMenuBackdrop { windowSource ->
                    Box(Modifier.fillMaxSize().then(windowSource).background(colorScheme.background)) {
                        if (keyColor == 0) {
                            CouiTheme(darkTheme = darkTheme) { pages(content) }
                        } else {
                            val couiScheme = remember(colorScheme, darkTheme) { folkCouiColorScheme(colorScheme, darkTheme) }
                            CouiTheme(darkTheme = darkTheme, colorScheme = couiScheme) { pages(content) }
                        }
                    }
                }
            }
        }
    )
}
