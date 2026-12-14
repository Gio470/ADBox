package dev.adbox.fina.ui.screen.home

import com.itos.coui.theme.CouiTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.UsbOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import dev.adbox.fina.ui.component.material.folkPressScale
import dev.adbox.fina.ui.coui.cardStep
import dev.adbox.fina.ui.theme.FolkType

internal val TileSpacing = 16.dp

private val HomeStatus.icon: ImageVector
    get() = when (this) {
        HomeStatus.Connected -> Icons.Outlined.CheckCircle
        HomeStatus.Found -> Icons.Outlined.Usb
        HomeStatus.None -> Icons.Outlined.UsbOff
    }

/** The one shape every card on the home page shares. */
@Composable
private fun HomeCard(
    modifier: Modifier = Modifier,
    color: Color = cardStep(MaterialTheme.colorScheme, CouiTheme.isDark),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = if (onClick == null) modifier else modifier
            .clip(CouiPageDefaults.shape)
            .folkPressScale(interaction)
            .clickable(interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = CouiPageDefaults.shape,
        color = color,
        contentColor = contentColor,
        content = content,
    )
}

/** The connection over the full width. */
@Composable
internal fun StatusCard(state: HomeState, actions: HomeActions, below: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val click = Modifier.fillMaxWidth()
    val content = @Composable {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(state.status.icon, null, Modifier.size(28.dp))
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.title, style = FolkType.Title)
                    Spacer(Modifier.height(4.dp))
                    Text(state.summary, style = FolkType.Summary, color = colors.onSurfaceVariant)
                }
                if (state.mode.isNotEmpty()) {
                    Spacer(Modifier.width(16.dp))
                    ModeBadge(state.mode)
                }
            }
            below()
        }
    }
    if (state.connected) HomeCard(click, color = colors.secondaryContainer, onClick = actions.onConnections, content = content)
    else HomeCard(click, onClick = actions.onConnections, content = content)
}

@Composable
private fun ModeBadge(label: String) {
    Text(
        text = label,
        style = FolkType.Caption.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** What is known about the connected device. */
@Composable
internal fun InfoCard(facts: List<HomeFact>) {
    if (facts.isEmpty()) return
    HomeCard(Modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                facts.forEach { fact ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(fact.label, style = FolkType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(fact.value, style = FolkType.Title)
                    }
                }
            }
        }
    }
}

/** The status card carries the three main facts itself. */
@Composable
internal fun DashboardHomeContent(state: HomeState, actions: HomeActions) {
    StatusCard(state, actions) {
        if (state.facts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                state.facts.take(3).forEach { fact ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            fact.label,
                            style = FolkType.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(fact.value, style = FolkType.Summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    InfoCard(state.facts.drop(3))
}

private val GridTileSpacing = 12.dp

/** The status as a tile on the left, and the two main facts stacked on the right. */
@Composable
internal fun GridHomeContent(state: HomeState, actions: HomeActions) {
    val tiles = state.facts.take(2)
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(GridTileSpacing),
    ) {
        StatusTile(state, actions, Modifier.weight(1f).fillMaxHeight())
        if (tiles.isNotEmpty()) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(GridTileSpacing)) {
                tiles.forEach { fact -> FactTile(fact, Modifier.fillMaxWidth().weight(1f)) }
            }
        }
    }
    InfoCard(state.facts.drop(2))
}

/** Its icon runs off the corner. */
@Composable
private fun StatusTile(state: HomeState, actions: HomeActions, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    HomeCard(
        modifier = modifier,
        color = if (state.connected) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (state.connected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        onClick = actions.onConnections,
    ) {
        val content = LocalContentColor.current
        Box(Modifier.heightIn(min = 168.dp).fillMaxSize()) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomEnd) {
                Icon(state.status.icon, null, Modifier.offset(x = 38.dp, y = 45.dp).size(170.dp), tint = content.copy(alpha = 0.24f))
            }
            Column(Modifier.padding(16.dp)) {
                Text(state.title, style = FolkType.Title.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(2.dp))
                val small = FolkType.Caption.copy(fontWeight = FontWeight.Medium)
                Text(state.summary, style = small)
                if (state.mode.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(state.mode, style = small)
                }
            }
        }
    }
}

@Composable
private fun FactTile(fact: HomeFact, modifier: Modifier) {
    HomeCard(modifier) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.Center) {
            Text(fact.label, style = FolkType.Summary, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                fact.value,
                style = FolkType.Title.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
