package dev.adbox.fina.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.TopBarBackButton
import dev.adbox.fina.ui.component.settings.SettingsCategory
import dev.adbox.fina.ui.navigation3.LocalNavigator
import dev.adbox.toolkit.R

/** A pushed screen for one settings category, opened from the hub's category grid. */
@Composable
fun CategorySettingsScreen(categoryKey: String) {
    val navigator = LocalNavigator.current
    val category = SettingsCategory.fromKey(categoryKey)
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp

    ManagerPageScaffold(
        title = stringResource(category?.titleRes ?: R.string.settings),
        navigationIcon = { TopBarBackButton(onClick = dropUnlessResumed { navigator.pop() }) },
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            when (category) {
                SettingsCategory.GENERAL -> GeneralCategoryContent()
                SettingsCategory.APPEARANCE -> AppearanceCategoryContent()
                SettingsCategory.NAVIGATION -> NavigationSettingsSection()
                null -> Unit
            }
            Spacer(Modifier.height(bottomPadding))
        }
    }
}
