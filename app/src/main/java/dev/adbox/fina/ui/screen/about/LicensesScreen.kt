package dev.adbox.fina.ui.screen.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import dev.adbox.fina.ui.component.coui.ManagerNextIcon
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.coui.TopBarBackButton
import dev.adbox.fina.ui.navigation3.LocalNavigator
import dev.adbox.fina.ui.navigation3.Route
import dev.adbox.toolkit.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Component(val name: String, val license: String, val url: String)

/** What ADBox is built from. `NOTICE.md` in the source says the same. */
private val components = listOf(
    Component("FinaSU", "GPL-3.0, changed for ADBox", "https://github.com/LyraVoid/FinaSU"),
    Component("KernelSU", "GPL-3.0", "https://github.com/tiann/KernelSU"),
    Component("ADBox 1.0", "Apache-2.0", ""),
    Component("COUI-Kit", "MPL-2.0, source code at the link", "https://github.com/ItosEO/COUI-Kit"),
    Component("AndroidX and Jetpack Compose", "Apache-2.0", "https://github.com/androidx/androidx"),
    Component("Kotlin, coroutines and serialization", "Apache-2.0", "https://github.com/JetBrains/kotlin"),
    Component("MaterialKolor", "MIT, with Apache-2.0 parts", "https://github.com/jordond/MaterialKolor"),
    Component("Colormath", "MIT", "https://github.com/ajalt/colormath"),
    Component("Liquid", "Apache-2.0", "https://github.com/FletchMcKee/liquid"),
    Component("Poko annotations", "Apache-2.0", "https://github.com/drewhamilton/Poko"),
    Component("XZ for Java", "0BSD", "https://github.com/tukaani-project/xz-java"),
)

@Composable
fun LicensesScreen() {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val texts by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) { context.assets.list("licenses").orEmpty().sorted() }
    }
    val group = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp)

    ManagerPageScaffold(
        title = stringResource(R.string.about_licenses),
        navigationIcon = { TopBarBackButton(onClick = dropUnlessResumed { navigator.pop() }) },
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            SegmentedColumn(
                modifier = group,
                content = components.map { component ->
                    {
                        val linked = component.url.isNotEmpty()
                        CouiListItem(
                            onClick = if (linked) ({ uriHandler.openUri(component.url) }) else null,
                            headlineContent = { Text(component.name) },
                            supportingContent = { Text(component.license) },
                            trailingContent = if (linked) ({ ManagerNextIcon() }) else null,
                        )
                    }
                },
            )
            SegmentedColumn(
                modifier = group,
                title = stringResource(R.string.about_license_texts),
                content = texts.map { file ->
                    {
                        CouiListItem(
                            onClick = { navigator.push(Route.LicenseText(file)) },
                            headlineContent = { Text(file.removeSuffix(".txt")) },
                            trailingContent = { ManagerNextIcon() },
                        )
                    }
                },
            )
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp))
        }
    }
}

/** The texts are long, so their paragraphs are laid out as they scroll into view. */
@Composable
fun LicenseTextScreen(file: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val paragraphs by produceState(emptyList<String>(), file) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("licenses/$file").bufferedReader().use { it.readText() }
                .replace("\r\n", "\n").split(Regex("\n{2,}")).filter(String::isNotBlank)
        }
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    ManagerPageScaffold(
        title = file.removeSuffix(".txt"),
        navigationIcon = { TopBarBackButton(onClick = dropUnlessResumed { navigator.pop() }) },
        lazyContent = { modifier, padding ->
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(
                    start = 24.dp, end = 24.dp,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + bottom,
                ),
            ) {
                items(paragraphs) { paragraph ->
                    Text(
                        text = paragraph,
                        modifier = Modifier.padding(bottom = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) {}
}
