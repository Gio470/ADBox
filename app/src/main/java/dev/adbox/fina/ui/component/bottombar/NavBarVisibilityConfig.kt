package dev.adbox.fina.ui.component.bottombar

import dev.adbox.fina.data.switch

/** Which tabs the navigation bar offers. Home and settings always stay, so it can never end up empty. */
object NavBarVisibilityConfig {
    private var tools by switch("show_nav_kpm", true)
    private var fastboot by switch("show_nav_superuser", true)
    private var sideload by switch("show_nav_apm", true)

    /** The tabs the user may hide, in bar order. */
    val hideable = listOf(BottomBarDestination.Tools, BottomBarDestination.Fastboot, BottomBarDestination.Sideload)

    fun isVisible(destination: BottomBarDestination): Boolean = when (destination) {
        BottomBarDestination.Tools -> tools
        BottomBarDestination.Fastboot -> fastboot
        BottomBarDestination.Sideload -> sideload
        else -> true
    }

    fun setVisible(destination: BottomBarDestination, visible: Boolean) {
        when (destination) {
            BottomBarDestination.Tools -> tools = visible
            BottomBarDestination.Fastboot -> fastboot = visible
            BottomBarDestination.Sideload -> sideload = visible
            else -> Unit
        }
    }

    fun visibleDestinations(): List<BottomBarDestination> = BottomBarDestination.entries.filter(::isVisible)
}
