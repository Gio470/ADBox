package dev.adbox.fina.ui.screen.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.Brightness7
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.R
import dev.adbox.fina.ui.component.bottombar.isRealTimeBlurAvailable
import dev.adbox.fina.ui.component.bottombar.BottomBarDestination
import dev.adbox.fina.ui.component.bottombar.BottomBarIconConfig
import dev.adbox.fina.ui.component.bottombar.CustomNavIcon
import dev.adbox.fina.ui.component.bottombar.FloatingBarConfig
import dev.adbox.fina.ui.component.bottombar.NavBarVisibilityConfig
import dev.adbox.fina.ui.component.bottombar.NavIconAnimation
import dev.adbox.fina.ui.component.bottombar.FloatingBarStyle
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.SegmentedDropdownItem
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.coui.SegmentedSliderItem
import dev.adbox.fina.ui.component.coui.SegmentedSwitchItem
import dev.adbox.fina.ui.component.material.FolkIconButton

/** Navigation settings: the badges, custom tab icons, which tabs show, and how the floating bar behaves. */
@Composable
internal fun NavigationSettingsSection() {
    SegmentedColumn(
        modifier = GroupModifier,
        content = listOf {
            SegmentedSwitchItem(
                icon = Icons.Rounded.Pin,
                title = stringResource(R.string.settings_navigation_badge),
                checked = FloatingBarConfig.badges,
                onCheckedChange = { FloatingBarConfig.badges = it },
            )
        },
    )
    NavCustomIconsSection()
    NavLayoutSection()
    NavModeSection()
}

@Composable
private fun NavCustomIconsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customEnabled = BottomBarIconConfig.isEnabled
    var iconPickTarget by remember { mutableStateOf<BottomBarDestination?>(null) }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val destination = iconPickTarget
        iconPickTarget = null
        if (uri != null && destination != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    BottomBarIconConfig.saveCustomIcon(destination.name, uri)
                }
                if (!saved) Toast.makeText(context, R.string.nav_icon_set_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    SegmentedColumn(
        modifier = GroupModifier,
        content = buildList<@Composable () -> Unit> {
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.Apps,
                    title = stringResource(R.string.settings_nav_custom_icons),
                    checked = customEnabled,
                    onCheckedChange = { BottomBarIconConfig.isEnabled = it },
                )
            }
            if (customEnabled) {
                BottomBarDestination.entries.forEach { destination ->
                    add {
                        NavIconItemRow(
                            destination = destination,
                            onPick = {
                                iconPickTarget = destination
                                iconPicker.launch("image/*")
                            },
                            onClear = { BottomBarIconConfig.clearCustomIcon(destination.name) },
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun NavLayoutSection() {
    SegmentedColumn(
        modifier = GroupModifier,
        title = stringResource(R.string.settings_nav_layout_title),
        content = NavBarVisibilityConfig.hideable.map { destination ->
            {
                SegmentedSwitchItem(
                    icon = destination.iconNotSelected,
                    title = stringResource(destination.label),
                    checked = NavBarVisibilityConfig.isVisible(destination),
                    onCheckedChange = { NavBarVisibilityConfig.setVisible(destination, it) },
                )
            }
        },
    )
}

@Composable
private fun NavModeSection() {
    SegmentedColumn(
        modifier = GroupModifier,
        content = buildList<@Composable () -> Unit> {
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.SwipeLeft,
                    title = stringResource(R.string.settings_swipe_switch_pages),
                    checked = FloatingBarConfig.pageSwipe,
                    onCheckedChange = { FloatingBarConfig.pageSwipe = it },
                )
            }
            add {
                SegmentedDropdownItem(
                    icon = Icons.Rounded.Animation,
                    title = stringResource(R.string.settings_nav_icon_animation),
                    items = NavIconAnimation.entries.map { stringResource(it.label) },
                    selectedIndex = FloatingBarConfig.iconAnimation.ordinal,
                    onItemSelected = { FloatingBarConfig.iconAnimation = NavIconAnimation.entries[it] },
                )
            }
            // Without it the bar is COUI's own, which has a fixed material.
            if (isRealTimeBlurAvailable()) {
                add {
                    SegmentedSwitchItem(
                        icon = Icons.Rounded.BlurOn,
                        title = stringResource(R.string.settings_floating_bar_glass),
                        checked = FloatingBarConfig.glass,
                        onCheckedChange = { FloatingBarConfig.glass = it },
                    )
                }
                if (FloatingBarConfig.glass) {
                    add {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Style,
                            title = stringResource(R.string.settings_floating_bar_style),
                            items = FloatingBarStyle.entries.map { stringResource(it.label) },
                            selectedIndex = FloatingBarConfig.style.ordinal,
                            onItemSelected = { FloatingBarConfig.style = FloatingBarStyle.entries[it] },
                        )
                    }
                    add {
                        SegmentedSliderItem(
                            icon = Icons.Rounded.BlurCircular,
                            title = stringResource(R.string.settings_navbar_glass_blur_strength),
                            value = FloatingBarConfig.glassBlurStrength,
                            onValueChangeFinished = { FloatingBarConfig.glassBlurStrength = it },
                        )
                    }
                    add {
                        SegmentedSliderItem(
                            icon = Icons.Rounded.Opacity,
                            title = stringResource(R.string.settings_navbar_glass_transparency),
                            value = FloatingBarConfig.glassTransparency,
                            onValueChangeFinished = { FloatingBarConfig.glassTransparency = it },
                        )
                    }
                    add {
                        SegmentedSliderItem(
                            icon = Icons.Rounded.Brightness7,
                            title = stringResource(R.string.settings_navbar_glass_highlight_strength),
                            value = FloatingBarConfig.glassHighlightStrength,
                            onValueChangeFinished = { FloatingBarConfig.glassHighlightStrength = it },
                        )
                    }
                    add {
                        SegmentedSwitchItem(
                            icon = Icons.Rounded.FlashOn,
                            title = stringResource(R.string.settings_navbar_glass_specular),
                            checked = FloatingBarConfig.glassSpecular,
                            onCheckedChange = { FloatingBarConfig.glassSpecular = it },
                        )
                    }
                    add {
                        SegmentedSwitchItem(
                            icon = Icons.Rounded.WbTwilight,
                            title = stringResource(R.string.settings_navbar_glass_inner_glow),
                            checked = FloatingBarConfig.glassInnerGlow,
                            onCheckedChange = { FloatingBarConfig.glassInnerGlow = it },
                        )
                    }
                    add {
                        SegmentedSwitchItem(
                            icon = Icons.Rounded.BorderOuter,
                            title = stringResource(R.string.settings_navbar_glass_border),
                            checked = FloatingBarConfig.glassBorder,
                            onCheckedChange = { FloatingBarConfig.glassBorder = it },
                        )
                    }
                }
            }
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(R.string.settings_floating_auto_hide),
                    checked = FloatingBarConfig.autoHide,
                    onCheckedChange = { FloatingBarConfig.autoHide = it },
                )
            }
            add {
                SegmentedSwitchItem(
                    icon = Icons.Rounded.SwipeUp,
                    title = stringResource(R.string.settings_floating_swipe_hide),
                    checked = FloatingBarConfig.swipeHide,
                    onCheckedChange = { FloatingBarConfig.swipeHide = it },
                )
            }
        }
    )
}

@Composable
private fun NavIconItemRow(
    destination: BottomBarDestination,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val revision = BottomBarIconConfig.revision
    val uri = remember(revision, destination) { BottomBarIconConfig.getCustomIconUri(destination.name) }
    CouiListItem(
        onClick = onPick,
        headlineContent = { Text(stringResource(destination.label)) },
        leadingContent = {
            if (!CustomNavIcon(uri, revision, Modifier.size(36.dp))) {
                Icon(
                    imageVector = destination.iconSelected,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                )
            }
        },
        trailingContent = if (uri != null) {
            {
                FolkIconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.nav_icon_clear),
                    )
                }
            }
        } else {
            null
        },
    )
}
