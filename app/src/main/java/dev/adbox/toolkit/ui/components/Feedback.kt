package dev.adbox.toolkit.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import dev.adbox.fina.ui.component.coui.CouiLinearProgressIndicator
import dev.adbox.fina.ui.component.coui.rememberCouiTextStyle
import dev.adbox.toolkit.ui.theme.toolkitColors
import kotlinx.coroutines.delay

@Composable internal fun ToolkitProgress(modifier: Modifier = Modifier, progress: (() -> Float)? = null) {
    if (progress == null) CouiLinearProgressIndicator(modifier)
    // The negative gap closes the space Material leaves before the rest of the track.
    else LinearProgressIndicator(progress, modifier.height(3.dp), toolkitColors.accent, CouiTheme.colorScheme.container, gapSize = (-4).dp, drawStopIndicator = {})
}

/** Says what ADBox is busy with, in the place of a snackbar. Work that is over at once is not worth showing. */
@Composable internal fun ToolkitBusy(text: String?) {
    var shown by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("") }
    if (!text.isNullOrBlank()) SideEffect { last = text }
    LaunchedEffect(text != null) { if (text != null) delay(400); shown = text != null }
    val colors = CouiTheme.colorScheme
    AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 480.dp).clip(CouiPageDefaults.shape).background(colors.onSurface.compositeOver(colors.surface))
                .padding(horizontal = 20.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(Modifier.size(16.dp), colors.surface, 2.dp)
            Text(last, color = colors.surface, style = rememberCouiTextStyle(CouiTextKind.ItemSummary), maxLines = 2)
        }
    }
}
