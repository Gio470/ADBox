package dev.adbox.fina.ui.component.coui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.topappbar.CouiCollapsingAppBarDefaults
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.CouiTopAppBarScrollBehavior
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBar as CouiTopAppBar

internal val CompactSearchListSpacing = CouiPageDefaults.groupSpacing / 2
// The COUI large title's blur extends below the measured top bar.
internal val LargeTopBarContentSpacing = 8.dp

internal val LargeTitleMinSize = 20.sp
private val CompactTitleMinSize = 13.sp
// Expanded title start plus the end inset without toolbar actions.
private val LargeTitleEdgeInset = 40.dp

internal fun TextStyle.withScaledFontSize(size: TextUnit): TextStyle {
    if (!fontSize.isSp || !lineHeight.isSp || fontSize.value <= 0f) return copy(fontSize = size)
    return copy(
        fontSize = size,
        lineHeight = (lineHeight.value * size.value / fontSize.value).sp,
    )
}

@Composable
internal fun rememberFittedTitleSize(
    text: String,
    base: TextStyle,
    maxWidth: Dp,
    maxHeight: Dp,
    minSize: TextUnit,
): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
    val heightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
    val maxSize = if (base.fontSize.isSp) base.fontSize else minSize
    return remember(
        measurer, text, base, widthPx, heightPx, minSize, configuration.fontScale,
    ) {
        var size = maxSize.value
        while (size > minSize.value) {
            val layout = measurer.measure(
                text = text,
                style = base.withScaledFontSize(size.sp),
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
                maxLines = 1,
            )
            if (layout.size.width <= widthPx && layout.size.height <= heightPx) break
            size -= 1f
        }
        size.coerceAtLeast(minSize.value).sp
    }
}

class ManagerTopBarScrollBehavior internal constructor(
    internal val coui: CouiTopAppBarScrollBehavior,
    internal val sharedSearchSurface: Boolean = false,
    private val offsetScale: Float = 1f,
) {
    val nestedScrollConnection: NestedScrollConnection = if (sharedSearchSurface) {
        // The standalone COUI state travels the search title's full height. Map it
        // to the manager's shorter title travel while keeping COUI's spring and snap.
        val connection = coui.nestedScrollConnection
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                connection.onPreScroll(available / offsetScale, source) * offsetScale

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                connection.onPostScroll(consumed / offsetScale, available / offsetScale, source) * offsetScale

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
                connection.onPostFling(consumed / offsetScale, available / offsetScale) * offsetScale
        }
    } else {
        coui.nestedScrollConnection
    }

    internal fun contentPadding(padding: PaddingValues, density: Density): PaddingValues {
        val state = coui.state
        if (!sharedSearchSurface) {
            val adjusted = state.contentPadding(padding, density)
            return object : PaddingValues by adjusted {
                override fun calculateTopPadding() = adjusted.calculateTopPadding() + LargeTopBarContentSpacing
            }
        }
        return object : PaddingValues by padding {
            override fun calculateTopPadding() = (padding.calculateTopPadding() +
                CompactSearchListSpacing +
                with(density) { (state.contentTranslationY * offsetScale).toDp() }).coerceAtLeast(0.dp)
        }
    }
}

@Composable
fun rememberManagerTopBarScrollBehavior(sharedSearchSurface: Boolean = false): ManagerTopBarScrollBehavior {
    val behavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scale = with(LocalDensity.current) {
        (CouiTopAppBarDefaults.expandedHeight.roundToPx() - CouiTopAppBarDefaults.collapsedHeight.roundToPx()) /
            CouiCollapsingAppBarDefaults.titleHeight.roundToPx().toFloat()
    }
    return remember(behavior, sharedSearchSurface, scale) {
        ManagerTopBarScrollBehavior(behavior, sharedSearchSurface, scale)
    }
}

@Composable
fun ManagerLargeTopAppBar(
    title: String,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    windowInsets: WindowInsets,
    scrollBehavior: ManagerTopBarScrollBehavior,
) {
    val baseStyle = rememberCouiTextStyle(CouiTextKind.HomeTitle)
    val density = LocalDensity.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val state = scrollBehavior.coui.state
    var titleWidthPx by remember { mutableStateOf<Int?>(null) }
    val fittedSize = rememberFittedTitleSize(
        text = title,
        base = baseStyle,
        maxWidth = titleWidthPx?.let { with(density) { it.toDp() } }
            ?: (screenWidth - LargeTitleEdgeInset).coerceAtLeast(1.dp),
        maxHeight = (CouiTopAppBarDefaults.expandedHeight -
            CouiCollapsingAppBarDefaults.titleOnlyTop).coerceAtLeast(1.dp),
        minSize = LargeTitleMinSize,
    )
    CompositionLocalProvider(LocalManagerCouiToolbar provides true) {
        LargeTopAppBar(
            title = {
                Box(
                    Modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
                        if (state.collapsedFraction == 0f) {
                            val width = coordinates.size.width
                            if (width > 0 && titleWidthPx != width) titleWidthPx = width
                        }
                    },
                ) {
                    Text(
                        text = title,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            navigationIcon = navigationIcon,
            actions = actions,
            windowInsets = windowInsets,
            backdrop = checkNotNull(LocalManagerCouiBodyBackdrop.current),
            scrollBehavior = scrollBehavior.coui,
            collapsedHeight = CouiTopAppBarDefaults.collapsedHeight,
            collapsedTitleStyle = TextStyle.Default,
            expandedTitleStyle = if (fittedSize == baseStyle.fontSize) TextStyle.Default
                else baseStyle.withScaledFontSize(fittedSize),
        )
    }
}

@Composable
fun ManagerTopAppBar(
    title: String,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    windowInsets: WindowInsets,
) {
    CompositionLocalProvider(LocalManagerCouiToolbar provides true) {
        CouiTopAppBar(
            title = { ManagerCompactTitle(title) },
            navigationIcon = navigationIcon,
            actions = actions,
            windowInsets = windowInsets,
            backdrop = checkNotNull(LocalManagerCouiBodyBackdrop.current),
        )
    }
}

@Composable
private fun ManagerCompactTitle(title: String) {
    BoxWithConstraints {
        val style = LocalTextStyle.current
        val fittedSize = rememberFittedTitleSize(
            text = title,
            base = style,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            minSize = CompactTitleMinSize,
        )
        Text(
            text = title,
            style = style.withScaledFontSize(fittedSize),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
