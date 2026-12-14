package dev.adbox.fina.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import dev.adbox.fina.ui.component.coui.ManagerEmptyState
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.theme.CouiTheme
import dev.adbox.toolkit.R
import dev.adbox.fina.ui.navigation3.Route
import dev.adbox.fina.ui.component.coui.ManagerNextIcon
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.settings.SettingsCategory

private val MatchEmphasis = SpanStyle(fontWeight = FontWeight.SemiBold)

@Composable
fun SettingsSearchDialog(
    onDismiss: () -> Unit,
    onOpen: (Route) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = settingsSearchResults(query)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val background = CouiTheme.colorScheme.background
        val backdrop = rememberCouiBackdrop()
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                .imePadding(),
            topBar = {
                val searchModifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(top = 8.dp, bottom = 4.dp)
                SearchBar(
                    modifier = searchModifier,
                    state = rememberCouiSearchBarState(expanded = true),
                    query = query,
                    onQueryChange = { query = it },
                    onExpandedChange = { if (!it) onDismiss() },
                    placeholder = stringResource(R.string.settings_search_hint),
                    cancelText = stringResource(android.R.string.cancel),
                    clearDescription = stringResource(R.string.close),
                    backdrop = backdrop,
                )
            },
            containerColor = background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Box(Modifier.fillMaxSize().couiBackdrop(backdrop).consumeWindowInsets(padding)) {
                val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = bottomPadding + 8.dp,
                )
                if (query.isEmpty()) {
                    SearchShortcuts({ key -> onOpen(Route.SettingsCategory(key)) }, contentPadding)
                } else {
                    SearchResults(results, { onOpen(it.route) }, contentPadding)
                }
            }
        }
    }
}

@Composable
private fun SearchShortcuts(
    onOpenCategory: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "shortcuts") {
            SegmentedColumn(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            ) {
                SettingsCategory.entries.forEach { category ->
                    item {
                        val label = stringResource(category.titleRes)
                        CouiListItem(
                            onClick = { onOpenCategory(category.key) },
                            headlineContent = { Text(label) },
                            leadingContent = { Icon(category.icon, label) },
                            trailingContent = { ManagerNextIcon() },
                        )
                    }
                }
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun SearchResults(
    results: List<SettingsSearchResult>,
    onSelect: (SettingsSearchResult) -> Unit,
    contentPadding: PaddingValues,
) {
    if (results.isEmpty()) {
        ManagerEmptyState(Icons.Rounded.SearchOff, stringResource(R.string.settings_search_empty), Modifier.fillMaxSize().padding(24.dp))
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        results.groupBy { it.page }.forEach { (page, found) ->
            item(key = page) {
                SegmentedColumn(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
                    title = page,
                    content = found.map { result -> { SearchResultRow(result) { onSelect(result) } } },
                )
            }
        }
        item(key = "spacer") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun SearchResultRow(result: SettingsSearchResult, onClick: () -> Unit) {
    CouiListItem(
        onClick = onClick,
        headlineContent = { Text(matchedText(result.title, result.match)) },
        leadingContent = { Icon(result.icon, null) },
        trailingContent = { ManagerNextIcon() },
    )
}

private fun matchedText(text: String, range: IntRange): AnnotatedString = buildAnnotatedString {
    append(text)
    addStyle(MatchEmphasis, range.first, range.last + 1)
}
