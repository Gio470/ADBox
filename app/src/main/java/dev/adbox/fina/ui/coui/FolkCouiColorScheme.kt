package dev.adbox.fina.ui.coui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.itos.coui.theme.CouiColorScheme

fun cardStep(scheme: ColorScheme, dark: Boolean): Color =
    if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainer

fun folkCouiColorScheme(scheme: ColorScheme, dark: Boolean): CouiColorScheme = CouiColorScheme(
    accent = scheme.primary,
    onAccent = scheme.onPrimary,
    surface = scheme.surface,
    container = scheme.surfaceContainerHigh,
    onSurface = scheme.onSurface,
    onSurfaceVariant = scheme.onSurfaceVariant,
    outlineVariant = scheme.outlineVariant,
    accentOnSurface = scheme.primary,
    menuSurface = scheme.surfaceContainerHigh,
    checkboxAccent = scheme.primary,
    menuCheckboxAccent = scheme.primary,
    background = scheme.background,
    card = cardStep(scheme, dark),
    controlAccentOverride = scheme.primary,
)
