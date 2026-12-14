package dev.adbox.toolkit.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.theme.CouiTheme
import dev.adbox.toolkit.ui.theme.LocalOnCard
import dev.adbox.toolkit.ui.theme.ToolkitText
import dev.adbox.toolkit.ui.theme.toolkitColors

/** The button that does what a dialog asks about. */
@Composable internal fun confirmAction(text: String, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit): CouiDialogAction {
    val error = MaterialTheme.colorScheme.error
    return if (destructive) CouiDialogAction(text, onClick, enabled, CouiButtonStyle.Secondary, CouiButtonDefaults.secondaryColors().copy(content = error))
    else CouiDialogAction(text, onClick, enabled, CouiButtonStyle.Primary)
}

/** The button that only closes a dialog. */
internal fun dismissAction(text: String, enabled: Boolean = true, onClick: () -> Unit) = CouiDialogAction(text = text, onClick = onClick, enabled = enabled)

/** FinaSU's dialog. It scrolls by itself, so [content] needs its own limit only for a list inside it. */
@Composable internal fun ToolkitDialog(
    onDismissRequest: () -> Unit, title: String, confirm: CouiDialogAction, dismiss: CouiDialogAction? = null, content: @Composable ColumnScope.() -> Unit
) {
    val backdrop = rememberCouiWindowBackdrop()
    Dialog(
        visible = true, onDismissRequest = onDismissRequest, title = title, confirmAction = confirm, dismissAction = dismiss, dark = CouiTheme.isDark,
        backdrop = backdrop, material = if (backdrop != null && CouiDialogDefaults.isMaterialSupported()) CouiDialogDefaults.material(CouiTheme.isDark) else null
    ) {
        ToolkitText {
            CompositionLocalProvider(LocalContentColor provides toolkitColors.text, LocalOnCard provides true) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
            }
        }
    }
}
