package dev.adbox.toolkit.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch
import com.itos.coui.theme.CouiTheme
import dev.adbox.toolkit.ui.theme.toolkitColors

@Composable internal fun ToolkitChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = toolkitColors
    val container by animateColorAsState(if (selected) colors.accent.copy(alpha = .14f) else colors.fill, label = "chip")
    Surface(
        selected = selected, onClick = onClick, modifier = modifier.semantics { role = Role.Checkbox }, enabled = enabled, shape = CouiButtonDefaults.shape,
        color = container, contentColor = if (!enabled) colors.disabled else if (selected) colors.accent else colors.text
    ) { ChipLabel(label) }
}

@Composable internal fun ToolkitActionChip(onClick: () -> Unit, label: String, enabled: Boolean = true) {
    val colors = toolkitColors
    Surface(
        onClick = onClick, modifier = Modifier.semantics { role = Role.Button }, enabled = enabled, shape = CouiButtonDefaults.shape, color = colors.fill,
        contentColor = if (enabled) colors.text else colors.disabled
    ) { ChipLabel(label) }
}

@Composable private fun ChipLabel(label: String) {
    Box(Modifier.heightIn(min = 36.dp).widthIn(min = 52.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable internal fun ToolkitSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) =
    Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, colors = CouiSwitchDefaults.colors(CouiTheme.colorScheme.controlAccent, CouiTheme.isDark))
