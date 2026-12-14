package dev.adbox.fina.ui.screen.settings

import dev.adbox.fina.ui.theme.LookConfig
import dev.adbox.fina.ui.theme.HomeLayout
import dev.adbox.fina.data.app
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.SegmentedDropdownItem
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.coui.SegmentedSliderItem
import dev.adbox.fina.ui.component.coui.SegmentedSwitchItem
import dev.adbox.fina.ui.component.dialog.ConfirmDialog
import dev.adbox.fina.ui.theme.FontConfig
import dev.adbox.fina.ui.theme.FontMode
import dev.adbox.toolkit.R
import dev.adbox.toolkit.model.changeBackground
import dev.adbox.toolkit.model.changeReconnect
import dev.adbox.toolkit.model.changeUsbEngine
import dev.adbox.toolkit.model.clearHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val GroupModifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp)

/** How ADBox treats its USB connections, and the command history it keeps. */
@Composable
internal fun GeneralCategoryContent() {
    val model = app.model
    SegmentedColumn(modifier = GroupModifier, title = stringResource(R.string.settings_section_usb)) {
        item {
            SegmentedSwitchItem(
                icon = Icons.Filled.Usb,
                title = stringResource(R.string.settings_usb_reconnect),
                checked = model.autoReconnect,
                onCheckedChange = { model.changeReconnect(it) },
            )
        }
        item {
            SegmentedSwitchItem(
                icon = Icons.Filled.CloudSync,
                title = stringResource(R.string.settings_usb_background),
                checked = model.backgroundConnections,
                onCheckedChange = { model.changeBackground(it) },
            )
        }
        item {
            SegmentedSwitchItem(
                icon = Icons.Filled.Speed,
                title = stringResource(R.string.settings_usb_engine),
                summary = stringResource(R.string.settings_usb_engine_summary),
                checked = model.queuedUsb,
                enabled = !model.busy && model.connections.isEmpty(),
                onCheckedChange = { model.changeUsbEngine(it) },
            )
        }
    }

    var confirming by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.settings_clear_history)
    ConfirmDialog(
        visible = confirming,
        title = title,
        message = stringResource(R.string.settings_clear_history_confirm),
        confirm = stringResource(R.string.settings_clear),
        onConfirm = { confirming = false; model.clearHistory() },
        onDismiss = { confirming = false },
    )
    SegmentedColumn(modifier = GroupModifier) {
        item {
            CouiListItem(
                onClick = { confirming = true },
                enabled = model.history.isNotEmpty() || model.fastbootHistory.isNotEmpty(),
                headlineContent = { Text(title) },
                leadingContent = { Icon(Icons.Filled.History, null) },
            )
        }
    }
}

@Composable
internal fun AppearanceCategoryContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { FontConfig.saveFontFile(uri) }
            if (!saved) Toast.makeText(context, R.string.font_apply_failed, Toast.LENGTH_SHORT).show()
        }
    }
    SegmentedColumn(modifier = GroupModifier) {
        item {
            SegmentedDropdownItem(
                icon = Icons.Filled.GridView,
                title = stringResource(R.string.settings_home_layout),
                items = HomeLayout.entries.map { stringResource(it.label) },
                selectedIndex = LookConfig.homeLayout.ordinal,
                onItemSelected = { LookConfig.homeLayout = HomeLayout.entries[it] },
            )
        }
        item {
            SegmentedDropdownItem(
                icon = Icons.Filled.FontDownload,
                title = stringResource(R.string.font_title),
                items = FontMode.entries.map { stringResource(it.label) },
                selectedIndex = FontConfig.fontMode.ordinal,
                onItemSelected = { index ->
                    if (FontMode.entries[index] == FontMode.CUSTOM && FontConfig.customFontFilename == null) pickFont.launch("*/*")
                    else FontConfig.use(FontMode.entries[index])
                },
            )
        }
        item(visible = FontConfig.fontMode == FontMode.CUSTOM) {
            CouiListItem(
                onClick = { pickFont.launch("*/*") },
                headlineContent = { Text(stringResource(R.string.font_select_file)) },
                leadingContent = { Icon(Icons.Filled.FolderOpen, null) },
            )
        }
        item {
            SegmentedSliderItem(
                icon = Icons.Rounded.AspectRatio,
                title = stringResource(R.string.settings_page_scale),
                value = LookConfig.pageScale,
                valueRange = 0.8f..1.1f,
                steps = 14,
                onValueChangeFinished = { LookConfig.pageScale = it },
            )
        }
    }
}
