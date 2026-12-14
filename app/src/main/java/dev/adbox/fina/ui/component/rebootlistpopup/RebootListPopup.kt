package dev.adbox.fina.ui.component.rebootlistpopup

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.itos.coui.menu.CouiMenuItem
import dev.adbox.fina.ui.component.coui.ManagerTopBarMenu
import dev.adbox.toolkit.R

/** What the connected device can restart into. `mode` is ADBox's name for it. */
enum class RebootOption(@StringRes val labelRes: Int, val mode: String) {
    ANDROID(R.string.reboot_android, ""),
    RECOVERY(R.string.reboot_recovery, "recovery"),
    BOOTLOADER(R.string.reboot_bootloader, "bootloader"),
    FASTBOOTD(R.string.reboot_fastbootd, "fastboot"),
}

@Composable
fun RebootListPopup(onReboot: (RebootOption) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    ManagerTopBarMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        items = RebootOption.entries.map { option ->
            CouiMenuItem(value = option, text = stringResource(option.labelRes))
        },
        onItemClick = { option ->
            expanded = false
            onReboot(option)
        },
    ) {
        Icon(
            imageVector = Icons.Filled.PowerSettingsNew,
            contentDescription = stringResource(id = R.string.reboot),
        )
    }
}
