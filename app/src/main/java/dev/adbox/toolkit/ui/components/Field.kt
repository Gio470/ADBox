package dev.adbox.toolkit.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import dev.adbox.toolkit.ui.theme.ToolkitShapes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import dev.adbox.toolkit.ui.theme.toolkitColors

/** [mono] is for commands, paths and scripts. */
@Composable internal fun ToolkitField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, label: String, enabled: Boolean = true,
    mono: Boolean = false, keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    minLines: Int = 1, maxLines: Int = 1
) {
    val style = MaterialTheme.typography.titleSmall
    TextField(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth().clip(ToolkitShapes.inner).background(toolkitColors.fill), enabled = enabled, minLines = minLines, maxLines = maxLines,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, dark = CouiTheme.isDark,
        textStyle = if (mono) style.merge(TextStyle(fontFamily = FontFamily.Monospace)) else style, title = label
    )
}
