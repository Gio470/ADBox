package dev.adbox.fina.ui.navigation3

import androidx.navigation3.runtime.NavKey
import dev.adbox.toolkit.model.Screen
import kotlinx.serialization.Serializable

/** Every page the back stack can hold. The tabs all live inside [Main]. */
@Serializable
sealed interface Route : NavKey {
    @Serializable data object Main : Route

    /** One of ADBox's tools, opened from a tab. */
    @Serializable data class Page(val screen: Screen) : Route

    /** One settings category. `key` matches [dev.adbox.fina.ui.component.settings.SettingsCategory.key]. */
    @Serializable data class SettingsCategory(val key: String) : Route
    @Serializable data object ColorPalette : Route
    @Serializable data object About : Route
    @Serializable data object Licenses : Route

    /** One license text. `file` is its name in `assets/licenses`. */
    @Serializable data class LicenseText(val file: String) : Route
}
