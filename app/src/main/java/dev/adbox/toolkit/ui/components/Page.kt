package dev.adbox.toolkit.ui.components

import com.itos.coui.scroll.rememberCouiOverscrollEffect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.adbox.fina.ui.component.coui.*
import dev.adbox.toolkit.ui.theme.ToolkitText

/** Room kept free under a page for the floating bar, or for the system's navigation bar where there is none. */
internal val LocalBottomSpace = compositionLocalOf { 0.dp }
/** What a page's back button does. Null on a tab, which has none. */
internal val LocalPageBack = staticCompositionLocalOf<(() -> Unit)?> { null }

private val MaxWidth = 1040.dp
private val insets @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
private val backButton: @Composable () -> Unit = { LocalPageBack.current?.let { TopBarBackButton(onClick = it) } }

private fun listPadding(top: Dp, bottom: Dp) = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = 16.dp + bottom)

/** A page that scrolls as a whole under a title that shrinks. */
@Composable internal fun ToolkitPage(
    title: String, state: LazyListState = rememberLazyListState(), actions: @Composable RowScope.() -> Unit = {}, content: LazyListScope.() -> Unit
) {
    val bottom = LocalBottomSpace.current
    ManagerPageScaffold(title = title, navigationIcon = backButton, actions = actions, lazyContent = { modifier, padding ->
        ToolkitText {
            Box(modifier, contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = MaxWidth).fillMaxSize().imePadding(), state, listPadding(padding.calculateTopPadding(), bottom),
                    verticalArrangement = Arrangement.spacedBy(12.dp), overscrollEffect = rememberCouiOverscrollEffect(), content = content
                )
            }
        }
    })
}

/** A page whose content fills the window, such as a console with its command line at the bottom. [bare] takes its title bar away. */
@Composable internal fun ToolkitToolPage(
    title: String, bare: Boolean = false, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit
) {
    ExpressiveScaffold(
        topBar = { if (!bare) ManagerTopAppBar(title = title, navigationIcon = backButton, actions = actions, windowInsets = insets) },
        contentWindowInsets = insets
    ) { padding ->
        ToolkitText {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
                Column(
                    Modifier.widthIn(max = MaxWidth).fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp + maxOf(keyboard, LocalBottomSpace.current)),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content
                )
            }
        }
    }
}

/**
 * A page whose list is searched from its top bar. [results] is the list once something is typed; it gets a function that closes
 * the search, for rows that lead somewhere else.
 */
@Composable internal fun ToolkitSearchPage(
    title: String, placeholder: String, query: String, onQuery: (String) -> Unit, actions: @Composable () -> Unit = {},
    results: LazyListScope.(close: () -> Unit) -> Unit, content: LazyListScope.() -> Unit
) {
    val bottom = LocalBottomSpace.current
    val scroll = rememberManagerTopBarScrollBehavior(sharedSearchSurface = true)
    val list = rememberLazyListState()
    val found = rememberLazyListState()
    LaunchedEffect(query) { found.scrollToItem(0) }
    ExpressiveScaffold(
        topBarScrollBehavior = scroll,
        topBar = {
            val back = LocalPageBack.current
            SearchAppBar(
                title = title, searchText = query, onSearchTextChange = onQuery, onClearClick = { onQuery("") }, searchPlaceholder = placeholder,
                navigationIcon = if (back == null) null else { { TopBarBackButton(onClick = back) } }, actions = actions, scrollBehavior = scroll,
                isContentScrolled = { list.canScrollBackward },
                searchContent = { top, under, close ->
                    ToolkitText { LazyColumn(Modifier.fillMaxSize(), found, listPadding(top, under), overscrollEffect = rememberCouiOverscrollEffect()) { results(close) } }
                }
            )
        },
        contentWindowInsets = insets
    ) { padding ->
        ToolkitText {
            Box(Modifier.fillMaxSize().padding(padding.withoutTopPadding()).nestedScroll(scroll.nestedScrollConnection), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = MaxWidth).fillMaxSize(), list, listPadding(padding.calculateTopPadding(), bottom),
                    overscrollEffect = rememberCouiOverscrollEffect(), content = content
                )
            }
        }
    }
}
