package dev.adbox.fina.ui.screen.colorpalette

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Style
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import dev.adbox.fina.ui.component.coui.CouiSegmentedBar
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.SegmentedDropdownItem
import dev.adbox.fina.ui.component.coui.SegmentedSwitchItem
import dev.adbox.fina.ui.component.coui.TopBarBackButton
import dev.adbox.fina.ui.navigation3.LocalNavigator
import dev.adbox.fina.ui.theme.ColorMode
import dev.adbox.fina.ui.theme.LookConfig
import dev.adbox.fina.ui.theme.keyColorOptions
import dev.adbox.toolkit.R

private val modes = listOf(ColorMode.LIGHT, ColorMode.DARK, ColorMode.SYSTEM)

@Composable
fun ColorPaletteScreen() {
    val navigator = LocalNavigator.current
    val custom = LookConfig.keyColor != 0

    ManagerPageScaffold(
        title = stringResource(R.string.settings_theme),
        navigationIcon = { TopBarBackButton(onClick = dropUnlessResumed { navigator.pop() }) },
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            CouiSegmentedBar(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                labels = modes.map { stringResource(it.label) },
                selectedIndex = modes.indexOf(LookConfig.colorMode),
                onSelected = { LookConfig.colorMode = modes[it] },
            )
            SegmentedColumn(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            ) {
                item {
                    SegmentedSwitchItem(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.settings_monet),
                        checked = custom,
                        onCheckedChange = { enabled ->
                            LookConfig.keyColor = if (enabled) keyColorOptions.first { it.labelRes == R.string.color_blue }.argb else 0
                        },
                    )
                }
                item(visible = custom) {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Colorize,
                        title = stringResource(R.string.settings_key_color),
                        items = keyColorOptions.map { stringResource(it.labelRes) },
                        selectedIndex = keyColorOptions.indexOfFirst { it.argb == LookConfig.keyColor }.coerceAtLeast(0),
                        onItemSelected = { LookConfig.keyColor = keyColorOptions[it].argb },
                    )
                }
                item(visible = custom) {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Style,
                        title = stringResource(R.string.settings_color_style),
                        items = PaletteStyle.entries.map { it.name },
                        selectedIndex = LookConfig.paletteStyle.ordinal,
                        onItemSelected = { LookConfig.paletteStyle = PaletteStyle.entries[it] },
                    )
                }
                item(visible = custom) {
                    val specs = ColorSpec.SpecVersion.entries
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.DesignServices,
                        title = stringResource(R.string.settings_color_spec),
                        items = specs.map { spec ->
                            when (spec) {
                                ColorSpec.SpecVersion.SPEC_2021 -> stringResource(R.string.color_standard_md3_2021)
                                ColorSpec.SpecVersion.SPEC_2025 -> stringResource(R.string.color_standard_m3e_2025)
                            }
                        },
                        selectedIndex = LookConfig.colorSpec.ordinal,
                        onItemSelected = { LookConfig.colorSpec = specs[it] },
                    )
                }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp))
        }
    }
}
