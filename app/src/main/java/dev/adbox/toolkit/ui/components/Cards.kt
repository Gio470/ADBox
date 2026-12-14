package dev.adbox.toolkit.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import dev.adbox.fina.ui.component.coui.*
import dev.adbox.toolkit.ui.theme.*

@Composable internal fun ToolkitCard(title: String? = null, modifier: Modifier = Modifier, color: Color = toolkitColors.card, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), color = color, contentColor = toolkitColors.text, shape = ToolkitShapes.card) {
        CompositionLocalProvider(LocalOnCard provides true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (title != null) Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
        }
    }
}

private val RowTextStart = CouiPageDefaults.rowPadding + CouiPageDefaults.iconSize + CouiPageDefaults.iconSpacing

/** A row of a long list. Neighbouring rows join into one card, so lists stay lazy. */
@Composable internal fun ToolkitListRow(
    index: Int, count: Int, icon: ImageVector, title: String, summary: String?, onClick: () -> Unit, enabled: Boolean = true, trailing: @Composable () -> Unit = { ManagerNextIcon() }
) {
    SegmentedItem(index, count) {
        if (index > 0) CouiDivider(startIndent = RowTextStart)
        CouiListItem(
            onClick = onClick, enabled = enabled, headlineContent = { Text(title) }, supportingContent = summary?.let { { Text(it) } },
            leadingContent = { Icon(icon, null) }, trailingContent = trailing
        )
    }
}

internal class ToolkitAction(val icon: ImageVector, val title: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** Things to do, one per row. */
@Composable internal fun ToolkitActions(actions: List<ToolkitAction>, title: String = "") = SegmentedColumn(
    title = title, couiDividerStartIndent = RowTextStart,
    content = actions.map { action ->
        {
            CouiListItem(
                onClick = action.onClick, enabled = action.enabled, headlineContent = { Text(action.title) },
                leadingContent = { Icon(action.icon, null) }, trailingContent = { ManagerNextIcon() }
            )
        }
    }
)

@Composable internal fun ToolkitEmptyMessage(title: String, icon: ImageVector = Icons.Rounded.SearchOff) =
    ManagerEmptyState(icon, title, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp))

/** A page with nothing on it yet, and what to do about it. */
@Composable internal fun ToolkitStart(icon: ImageVector, title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ManagerEmptyState(icon, title, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp), description)
        content()
    }
}

/** A line about the page, or about the card above it. */
@Composable internal fun ToolkitNote(text: String) =
    Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = toolkitColors.summary)

/** Names the rows below it. */
@Composable internal fun ToolkitGroupTitle(title: String) =
    Text(title, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp), style = rememberCouiTextStyle(CouiTextKind.GroupTitle), color = toolkitColors.summary)
