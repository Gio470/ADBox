package dev.adbox.fina.ui.screen.settings

import dev.adbox.fina.ui.component.coui.CouiListSurface
import androidx.annotation.StringRes
import androidx.compose.material.icons.filled.Palette
import androidx.compose.ui.graphics.vector.ImageVector
import dev.adbox.fina.ui.navigation3.Route
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme
import com.itos.coui.text.CouiTextKind
import kotlinx.coroutines.flow.first
import dev.adbox.toolkit.R
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.ManagerNextIcon
import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.coui.rememberCouiTextStyle
import dev.adbox.fina.ui.component.settings.SettingsCategory
import dev.adbox.fina.ui.navigation3.LocalNavigator

/** Where the hub's grid leads: the categories, and the theme page. */
private class HubEntry(val icon: ImageVector, @param:StringRes val title: Int, val route: Route)

private val hubEntries = SettingsCategory.entries.map { HubEntry(it.icon, it.titleRes, Route.SettingsCategory(it.key)) } +
    HubEntry(Icons.Filled.Palette, R.string.settings_theme, Route.ColorPalette)

@Composable
fun SettingPagerCoui(bottomInnerPadding: Dp) {
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var pendingRoute by remember { mutableStateOf<Route?>(null) }
    val navigator = LocalNavigator.current
    val windowInfo = LocalWindowInfo.current

    // The page opens once the search window is gone, so its transition is not hidden behind it.
    LaunchedEffect(pendingRoute, windowInfo) {
        val route = pendingRoute ?: return@LaunchedEffect
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        pendingRoute = null
        navigator.push(route)
    }

    ManagerPageScaffold(
        title = stringResource(R.string.settings),
        actions = {
            ManagerTopBarButton(onClick = { searchOpen = true }) {
                Icon(CouiIcons.Outlined.Search, contentDescription = stringResource(R.string.settings_search_hint))
            }
        },
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            SettingsCategoryGridCoui(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 13.dp),
                onOpen = navigator::push,
            )

            SegmentedColumn(modifier = GroupModifier) {
                item {
                    CouiListItem(
                        onClick = { navigator.push(Route.About) },
                        headlineContent = { Text(stringResource(R.string.about)) },
                        leadingContent = { Icon(CouiIcons.Outlined.Info, null) },
                        trailingContent = { ManagerNextIcon() },
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Spacer(modifier = Modifier.height(bottomInnerPadding))
        }
    }

    if (searchOpen) {
        SettingsSearchDialog(
            onDismiss = { searchOpen = false },
            onOpen = { route ->
                searchOpen = false
                pendingRoute = route
            },
        )
    }
}

private const val GRID_COLUMNS = 4

@Composable
private fun SettingsCategoryGridCoui(
    modifier: Modifier = Modifier,
    onOpen: (Route) -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(CouiTheme.isDark)
    CouiListSurface(modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            hubEntries.chunked(GRID_COLUMNS).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { entry ->
                        CategoryCell(entry, colors, Modifier.weight(1f)) { onOpen(entry.route) }
                    }
                    repeat(GRID_COLUMNS - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCell(
    entry: HubEntry,
    colors: com.itos.coui.layout.CouiPageColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .couiButtonFeedback(
                interactionSource = interactionSource,
                enabled = true,
                list = true,
            )
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = null,
            tint = colors.title,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(entry.title),
            style = rememberCouiTextStyle(CouiTextKind.ItemSummary),
            color = colors.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
