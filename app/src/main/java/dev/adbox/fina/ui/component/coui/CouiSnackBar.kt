package dev.adbox.fina.ui.component.coui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.delay

/**
 * The COUI stand-in for a snackbar: one inverted capsule of text over the page that goes away after a few seconds, or when tapped.
 */
@Composable
internal fun CouiSnackBarHost(
    hostState: SnackbarHostState,
) {
    val data = hostState.currentSnackbarData
    var message by remember { mutableStateOf("") }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(data) {
        if (data == null) return@LaunchedEffect
        message = data.visuals.message
        // The host state only hands out messages. Taking them away again is up to the host.
        val read = (MIN_MILLIS + message.length * MILLIS_PER_LETTER).coerceAtMost(MAX_MILLIS)
        delay(accessibility?.calculateRecommendedTimeoutMillis(read, containsText = true) ?: read)
        data.dismiss()
    }
    val colors = CouiTheme.colorScheme
    AnimatedVisibility(
        visible = data != null,
        modifier = Modifier.fillMaxWidth(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Text(
            text = message,
            style = rememberCouiTextStyle(CouiTextKind.ItemSummary),
            color = colors.surface,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 480.dp)
                .clip(CouiPageDefaults.shape)
                // onSurface lets some of the page through in dark mode.
                .background(colors.onSurface.compositeOver(colors.surface))
                .clickable { data?.dismiss() }
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

private const val MIN_MILLIS = 2500L
private const val MILLIS_PER_LETTER = 40L
private const val MAX_MILLIS = 8000L
