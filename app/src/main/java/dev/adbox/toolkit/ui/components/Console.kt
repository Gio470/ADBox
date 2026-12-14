package dev.adbox.toolkit.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.drop
import dev.adbox.toolkit.ui.theme.toolkitColors
import dev.adbox.toolkit.ui.theme.ToolkitShapes

/** Only visible output lines are composed; Copy always exports the complete bounded text. */
@Composable internal fun ToolkitConsole(text: String, modifier: Modifier = Modifier, placeholder: String = "No output") {
    val clipboard = LocalClipboardManager.current
    val lines = remember(text, placeholder) { text.ifBlank { placeholder }.lines() }
    val list = rememberLazyListState()
    // New lines are followed until the text is scrolled up, and again once it is back at the end.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.drop(1).collect { if (!it) follow = !list.canScrollForward } }
    LaunchedEffect(text) { if (follow && !list.isScrollInProgress) list.scrollToItem(lines.size - 1) }
    Surface(modifier, shape = ToolkitShapes.card, color = toolkitColors.card, contentColor = toolkitColors.text) {
        Box {
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(lines, key = { index, _ -> index }, contentType = { _, _ -> "output" }) { _, line ->
                        Text(line.ifEmpty { " " }, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }
            if (text.isNotBlank()) IconButton(onClick = { clipboard.setText(AnnotatedString(text)) }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                Icon(Icons.Outlined.ContentCopy, "Copy all", Modifier.size(19.dp), tint = toolkitColors.summary)
            }
        }
    }
}
