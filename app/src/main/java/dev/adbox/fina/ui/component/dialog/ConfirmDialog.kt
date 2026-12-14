package dev.adbox.fina.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.theme.CouiTheme

@Composable
internal fun ConfirmDialog(visible: Boolean, title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val backdrop = rememberCouiWindowBackdrop()
    CouiDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        confirmAction = CouiDialogAction(text = confirm, onClick = onConfirm, enabled = visible, style = CouiButtonStyle.Primary),
        dismissAction = CouiDialogAction(stringResource(android.R.string.cancel), onDismiss, enabled = visible),
        backdrop = backdrop,
        material = if (backdrop != null && CouiDialogDefaults.isMaterialSupported()) CouiDialogDefaults.material(CouiTheme.isDark) else null,
    ) {}
}
