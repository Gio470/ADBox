package dev.adbox.fina.ui.component.coui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu as CouiMenu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.slider.Slider as CouiSlider
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch as CouiSwitch
import com.itos.coui.theme.CouiTheme
import dev.adbox.fina.ui.util.contrastRatio
import kotlin.math.roundToInt

@Composable
fun SegmentedColumn(
    modifier: Modifier = Modifier,
    title: String = "",
    content: List<@Composable () -> Unit>,
    couiDividerStartIndent: Dp = CouiPageDefaults.rowPadding,
) {
    if (content.isEmpty()) return

    CouiListGroup(modifier, title) {
        content.forEachIndexed { index, itemContent ->
            if (index > 0) CouiDivider(startIndent = couiDividerStartIndent)
            CompositionLocalProvider(
                LocalCouiItemEdges provides couiGroupItemEdges(index == 0, index == content.lastIndex),
                content = itemContent,
            )
        }
    }
}

class SegmentedColumnScope {
    internal class Entry(val visible: Boolean, val content: @Composable () -> Unit)

    internal val entries = mutableListOf<Entry>()

    fun item(visible: Boolean = true, content: @Composable () -> Unit) {
        entries.add(Entry(visible, content))
    }
}

@Composable
fun SegmentedColumn(
    modifier: Modifier = Modifier,
    title: String = "",
    content: SegmentedColumnScope.() -> Unit,
) {
    val entries = SegmentedColumnScope().apply(content).entries
    if (entries.isEmpty()) return

    val firstVisible = entries.indexOfFirst { it.visible }
    val lastVisible = entries.indexOfLast { it.visible }
    CouiListGroup(modifier, title) {
        entries.forEachIndexed { index, entry ->
            AnimatedVisibility(
                visible = entry.visible,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                Column {
                    if (firstVisible >= 0 && index > firstVisible) CouiDivider()
                    CompositionLocalProvider(
                        LocalCouiItemEdges provides couiGroupItemEdges(index == firstVisible, index == lastVisible),
                        content = entry.content,
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentedItem(
    index: Int,
    count: Int,
    content: @Composable () -> Unit,
) {
    val radius = CouiPageDefaults.shape.radius
    val shape = if (count == 1) CouiPageDefaults.shape else RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
    CouiListSurface(shape = shape) {
        CompositionLocalProvider(
            LocalCouiItemEdges provides couiGroupItemEdges(index == 0, index == count - 1),
            content = content,
        )
    }
}

@Composable
fun SegmentedSwitchItem(
    icon: ImageVector? = null,
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val onToggle = {
        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
        onCheckedChange(!checked)
    }
    val leading: (@Composable () -> Unit)? = icon?.let { { Icon(it, title) } }
    val supporting: (@Composable () -> Unit)? = summary?.let { { Text(it) } }
    val trailing: @Composable () -> Unit = {
        val scheme = CouiTheme.colorScheme
        val switchColors = CouiSwitchDefaults.colors(scheme.controlAccent, CouiTheme.isDark)
        CouiSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
            interactionSource = interactionSource,
            onDragCheckedChange = onCheckedChange,
            colors = if (checked && contrastRatio(switchColors.thumb, switchColors.checkedTrack) < 3f) {
                val thumb = if (contrastRatio(scheme.onAccent, switchColors.checkedTrack) >= 3f) {
                    scheme.onAccent
                } else Color.Black
                switchColors.copy(thumb = thumb)
            } else switchColors,
        )
    }
    CouiListItem(
        onClick = onToggle,
        enabled = enabled,
        interactionSource = interactionSource,
        checked = checked,
        role = Role.Switch,
        headlineContent = { Text(title) },
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
    )
}

@Composable
fun SegmentedDropdownItem(
    icon: ImageVector? = null,
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    val hasItems = items.isNotEmpty()
    val safeIndex = if (hasItems) {
        selectedIndex.coerceIn(0, items.lastIndex)
    } else {
        -1
    }

    val anchor = rememberCouiMenuAnchor()
    Box {
        CouiListItem(
            modifier = Modifier.couiMenuAnchor(anchor),
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                if (hasItems) anchor.open { expanded = true }
            },
            hoverLocked = expanded,
            leadingContent = icon?.let { { Icon(it, title) } },
            headlineContent = { Text(title) },
            trailingContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(0.42f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = items.getOrNull(safeIndex).orEmpty(),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    CouiPopupIcon(modifier = Modifier.padding(start = 4.dp))
                }
            },
        )
        CouiMenu(
            anchor = anchor,
            modifier = Modifier.widthIn(min = 192.dp).then(rememberCouiMenuHeightModifier()),
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = items.mapIndexed { index, text ->
                CouiMenuItem(
                    value = index,
                    text = text,
                    selected = index == safeIndex,
                    icon = if (index == safeIndex) Icons.Filled.Check else null,
                )
            },
            onItemClick = { item ->
                if (item.value in items.indices) {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onItemSelected(item.value)
                }
                expanded = false
            },
        )
    }
}

/** A named value with its slider below. [onValueChangeFinished] gets the value once the finger lifts. */
@Composable
fun SegmentedSliderItem(
    icon: ImageVector,
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 19,
    onValueChangeFinished: (Float) -> Unit,
) {
    var dragged by remember(value) { mutableStateOf(value) }
    Column(Modifier.fillMaxWidth()) {
        CouiListItem(
            leadingContent = { Icon(icon, null) },
            headlineContent = { Text(title) },
            trailingContent = { Text("${(dragged * 100).roundToInt()}%") },
        )
        CouiSlider(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            value = dragged,
            onValueChange = { dragged = it },
            valueRange = valueRange,
            steps = steps,
            showTickMarks = true,
            dark = CouiTheme.isDark,
            onValueChangeFinished = { onValueChangeFinished(dragged) },
        )
    }
}
