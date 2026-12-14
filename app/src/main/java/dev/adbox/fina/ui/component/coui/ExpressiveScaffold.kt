package dev.adbox.fina.ui.component.coui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop

internal val LocalManagerCouiBodyBackdrop = staticCompositionLocalOf<CouiBackdrop?> { null }

internal fun PaddingValues.withoutTopPadding(): PaddingValues = object : PaddingValues by this {
    override fun calculateTopPadding() = 0.dp
}

@Composable
fun ExpressiveScaffold(
    topBar: @Composable () -> Unit,
    contentWindowInsets: WindowInsets,
    topBarScrollBehavior: ManagerTopBarScrollBehavior? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberCouiBackdrop()
    val containerColor = MaterialTheme.colorScheme.background
    Scaffold(
        topBar = { CompositionLocalProvider(LocalManagerCouiBodyBackdrop provides backdrop, content = topBar) },
        containerColor = containerColor,
        contentWindowInsets = contentWindowInsets,
    ) { padding ->
        val density = LocalDensity.current
        val contentPadding = remember(topBarScrollBehavior, padding, density) {
            topBarScrollBehavior?.contentPadding(padding, density) ?: padding
        }
        Box(
            Modifier.fillMaxSize().couiBackdrop(backdrop).background(containerColor)
                .then(if (topBarScrollBehavior != null) Modifier.consumeWindowInsets(padding) else Modifier),
        ) {
            content(contentPadding)
        }
    }
}
