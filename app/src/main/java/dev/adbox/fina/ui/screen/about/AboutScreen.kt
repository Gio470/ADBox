package dev.adbox.fina.ui.screen.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import dev.adbox.fina.ui.component.coui.ManagerNextIcon
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.SegmentedColumn
import dev.adbox.fina.ui.component.coui.CouiListItem
import dev.adbox.fina.ui.component.coui.TopBarBackButton
import com.itos.coui.shape.CouiShape
import dev.adbox.fina.ui.navigation3.LocalNavigator
import dev.adbox.fina.ui.navigation3.Route
import dev.adbox.toolkit.BuildConfig
import dev.adbox.toolkit.R

private const val FINASU_URL = "https://github.com/LyraVoid/FinaSU"

@Composable
fun AboutScreen() {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current
    val group = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)

    ManagerPageScaffold(
        title = stringResource(R.string.about),
        navigationIcon = { TopBarBackButton(onClick = dropUnlessResumed { navigator.pop() }) },
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CouiShape(24.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_adbox_mark),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(48.dp),
                    )
                }
                Text(
                    modifier = Modifier.padding(top = 12.dp),
                    text = stringResource(R.string.app_name),
                    fontWeight = FontWeight.Medium,
                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                )
                Text(
                    text = BuildConfig.VERSION_NAME,
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SegmentedColumn(modifier = group) {
                item {
                    CouiListItem(
                        onClick = { uriHandler.openUri(FINASU_URL) },
                        headlineContent = { Text(stringResource(R.string.about_finasu)) },
                        supportingContent = { Text(stringResource(R.string.about_finasu_summary)) },
                        leadingContent = { Icon(Icons.Filled.Code, null) },
                        trailingContent = { ManagerNextIcon() },
                    )
                }
                item {
                    CouiListItem(
                        onClick = { navigator.push(Route.Licenses) },
                        leadingContent = { Icon(Icons.Filled.Description, null) },
                        headlineContent = { Text(stringResource(R.string.about_licenses)) },
                        trailingContent = { ManagerNextIcon() },
                    )
                }
            }
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp))
        }
    }
}
