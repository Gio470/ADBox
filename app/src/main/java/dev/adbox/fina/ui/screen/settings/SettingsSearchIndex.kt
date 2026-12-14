package dev.adbox.fina.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.adbox.fina.ui.component.settings.SettingsCategory
import dev.adbox.fina.ui.navigation3.Route
import dev.adbox.toolkit.R

/** A page settings live on, and the names of the settings on it. */
private class SearchPage(@param:StringRes val title: Int, val icon: ImageVector, val route: Route, vararg val settings: Int)

private fun page(category: SettingsCategory, vararg settings: Int) =
    SearchPage(category.titleRes, category.icon, Route.SettingsCategory(category.key), *settings)

private val pages = listOf(
    page(
        SettingsCategory.GENERAL,
        R.string.settings_usb_reconnect,
        R.string.settings_usb_background,
        R.string.settings_usb_engine,
        R.string.settings_clear_history,
    ),
    page(SettingsCategory.APPEARANCE, R.string.settings_home_layout, R.string.font_title, R.string.settings_page_scale),
    page(
        SettingsCategory.NAVIGATION,
        R.string.settings_navigation_badge,
        R.string.settings_nav_custom_icons,
        R.string.settings_nav_layout_title,
        R.string.settings_swipe_switch_pages,
        R.string.settings_nav_icon_animation,
        R.string.settings_floating_bar_glass,
        R.string.settings_floating_auto_hide,
        R.string.settings_floating_swipe_hide,
    ),
    SearchPage(
        R.string.settings_theme, Icons.Filled.Palette, Route.ColorPalette,
        R.string.settings_theme,
        R.string.settings_monet,
        R.string.settings_key_color,
        R.string.settings_color_style,
        R.string.settings_color_spec,
    ),
    SearchPage(R.string.about, Icons.Filled.Info, Route.About, R.string.about, R.string.about_licenses),
)

/** [match] is where the query is in [title]. */
internal class SettingsSearchResult(val title: String, val match: IntRange, val page: String, val icon: ImageVector, val route: Route)

@Composable
internal fun settingsSearchResults(query: String): List<SettingsSearchResult> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return emptyList()
    return pages.flatMap { page ->
        val pageTitle = stringResource(page.title)
        page.settings.toList().mapNotNull { titleRes ->
            val title = stringResource(titleRes)
            val at = title.indexOf(wanted, ignoreCase = true)
            if (at < 0) null else SettingsSearchResult(title, at until at + wanted.length, pageTitle, page.icon, page.route)
        }
    }
}
