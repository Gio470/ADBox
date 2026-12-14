package dev.adbox.fina.ui.component.bottombar

import androidx.annotation.StringRes
import dev.adbox.fina.data.amount
import dev.adbox.fina.data.choice
import dev.adbox.fina.data.switch
import dev.adbox.toolkit.R

/** The two forms of the glass bar: a compact capsule, or a drawer whose selected item expands. */
enum class FloatingBarStyle(@get:StringRes val label: Int) {
    Standard(R.string.settings_floating_bar_style_standard),
    Drawer(R.string.settings_floating_bar_style_drawer),
}

/**
 * How the selected navigation icon changes.
 *
 * [Morph] keeps the outlined glyph and collapses its enclosed contours, which reads as the icon
 * filling in. [Fade] cross-fades into the real filled Material glyph with a slight scale.
 */
enum class NavIconAnimation(@get:StringRes val label: Int) {
    Morph(R.string.settings_nav_icon_animation_morph),
    Fade(R.string.settings_nav_icon_animation_fade),
}

/** The look and behavior of the floating navigation bar. */
object FloatingBarConfig {
    /** Show on the tabs how many devices wait there. */
    var badges by switch("enable_navigation_badge", true)

    var iconAnimation by choice("nav_icon_animation", NavIconAnimation.entries, NavIconAnimation.Morph)

    /** Whether swiping the content switches tabs. Off leaves the bar as the only way. */
    var pageSwipe by switch("nav_page_swipe", false)

    /** Hide the bar three seconds after the last interaction, until the user touches it again. */
    var autoHide by switch("floating_auto_hide", false)

    /** Hide the bar while the content scrolls down and reveal it while it scrolls up. */
    var swipeHide by switch("floating_swipe_hide", false)

    /** Draw a frosted-glass (real-time blur) surface behind the bar on Android 13+. The rest is for this glass only. */
    var glass by switch("floating_bar_glass", false)

    var style by choice("floating_bar_style", FloatingBarStyle.entries, FloatingBarStyle.Drawer)

    /** Blur radius behind the bar, from 0 (crisp) to 1 (heavy). */
    var glassBlurStrength by amount("floating_glass_blur", 0.7f)

    /** Background transparency, from 0 (opaque) to 1 (fully transparent). */
    var glassTransparency by amount("floating_glass_transparency", 0.3f)

    /** Specular highlight intensity, from 0 to 1. */
    var glassHighlightStrength by amount("floating_glass_highlight", 0.5f)

    /** Mirror-like highlight at the top edge. */
    var glassSpecular by switch("floating_glass_specular", true)

    /** Subtle glow along the bottom edge. */
    var glassInnerGlow by switch("floating_glass_inner_glow", true)

    /** Thin outline stroke around the bar. */
    var glassBorder by switch("floating_glass_border", true)
}
