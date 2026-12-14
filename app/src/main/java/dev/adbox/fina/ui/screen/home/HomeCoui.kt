package dev.adbox.fina.ui.screen.home

import dev.adbox.fina.ui.theme.LookConfig
import dev.adbox.fina.ui.theme.HomeLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.adbox.fina.ui.component.coui.ManagerPageScaffold
import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import dev.adbox.fina.ui.component.rebootlistpopup.RebootListPopup
import dev.adbox.toolkit.R

@Composable
fun HomePagerCoui(state: HomeState, actions: HomeActions, bottomInnerPadding: Dp) {
    ManagerPageScaffold(
        title = stringResource(R.string.app_name),
        actions = {
            // Both need a running ADB connection, so they come and go with it.
            if (state.canCapture) {
                ManagerTopBarButton(onClick = actions.onScreenshot, enabled = state.enabled) {
                    Icon(Icons.Filled.Screenshot, contentDescription = stringResource(R.string.home_screenshot))
                }
                RebootListPopup(actions.onReboot)
            }
        },
    ) { modifier ->
        Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(TileSpacing)) {
            when (LookConfig.homeLayout) {
                HomeLayout.GRID -> GridHomeContent(state, actions)
                HomeLayout.DASHBOARD -> DashboardHomeContent(state, actions)
                HomeLayout.LIST -> {
                    StatusCard(state, actions)
                    InfoCard(state.facts)
                }
            }
            Spacer(Modifier.height(bottomInnerPadding))
        }
    }
}
