package dev.adbox.toolkit.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itos.coui.button.CouiButtonColors
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import dev.adbox.fina.ui.component.coui.ManagerActionButton

@Composable private fun Labeled(content: @Composable RowScope.() -> Unit) = ProvideTextStyle(CouiButtonDefaults.textStyle()) {
    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable private fun CouiButtonColors.destructive() = copy(content = MaterialTheme.colorScheme.error)

@Composable internal fun ToolkitButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    ManagerActionButton(onClick, modifier, enabled, style = CouiButtonStyle.Primary, colors = CouiButtonDefaults.primaryColors()) { Labeled(content) }

@Composable internal fun ToolkitTonalButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, destructive: Boolean = false, content: @Composable RowScope.() -> Unit
) {
    val colors = CouiButtonDefaults.secondaryColors()
    ManagerActionButton(onClick, modifier, enabled, colors = if (destructive) colors.destructive() else colors) { Labeled(content) }
}

@Composable internal fun ToolkitTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    ManagerActionButton(onClick, modifier, style = CouiButtonStyle.Transparent, colors = CouiButtonDefaults.transparentColors()) { Labeled(content) }

@Composable internal fun ToolkitIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    ManagerActionButton(onClick, modifier.size(44.dp), enabled, contentPadding = PaddingValues(0.dp), content = content)
