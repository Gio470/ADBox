package dev.adbox.fina.ui.theme

import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import dev.adbox.fina.data.amount
import dev.adbox.fina.data.choice
import dev.adbox.fina.data.number
import dev.adbox.toolkit.R

/** Stored by position, so the order has to stay. */
enum class ColorMode(@get:StringRes val label: Int) {
    SYSTEM(R.string.settings_theme_mode_system),
    LIGHT(R.string.settings_theme_mode_light),
    DARK(R.string.settings_theme_mode_dark),
}

/** [key] is FinaSU's name for a layout. */
enum class HomeLayout(val key: String, @get:StringRes val label: Int) {
    LIST("circle", R.string.settings_home_layout_list),
    GRID("kernelsu", R.string.settings_home_layout_grid),
    DASHBOARD("dashboard_ui", R.string.settings_home_layout_dashboard),
}

/** How the app looks. */
object LookConfig {
    private var mode by number("color_mode", ColorMode.SYSTEM.ordinal)
    var colorMode: ColorMode
        get() = ColorMode.entries.getOrElse(mode) { ColorMode.SYSTEM }
        set(value) { mode = value.ordinal }

    /** 0 stands for no chosen color. */
    var keyColor by number("key_color", 0)
    var paletteStyle by choice("color_style", PaletteStyle.entries, PaletteStyle.TonalSpot)
    var colorSpec by choice("color_spec", ColorSpec.SpecVersion.entries, ColorSpec.SpecVersion.SPEC_2025)
    var pageScale by amount("page_scale", 1f)
    var homeLayout by choice("home_layout_style", HomeLayout.entries, HomeLayout.LIST, HomeLayout::key)

    val isDark: Boolean
        @Composable get() = when (colorMode) {
            ColorMode.SYSTEM -> isSystemInDarkTheme()
            ColorMode.LIGHT -> false
            ColorMode.DARK -> true
        }
}

private val stylesWithSpec2025 = setOf(PaletteStyle.TonalSpot, PaletteStyle.Neutral, PaletteStyle.Vibrant, PaletteStyle.Expressive)

/** The newer color rules only cover some styles. */
internal fun ColorSpec.SpecVersion.effectiveFor(style: PaletteStyle): ColorSpec.SpecVersion =
    if (style in stylesWithSpec2025) this else ColorSpec.SpecVersion.SPEC_2021
