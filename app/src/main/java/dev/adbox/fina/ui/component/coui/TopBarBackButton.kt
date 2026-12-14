package dev.adbox.fina.ui.component.coui

import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton
import dev.adbox.toolkit.R

internal val LocalManagerCouiToolbar = staticCompositionLocalOf { false }
private val ManagerTopBarIconSize = 22.dp

@Composable
fun ManagerTopBarButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val icon: @Composable () -> Unit = {
        Box(Modifier.size(ManagerTopBarIconSize), contentAlignment = Alignment.Center) { content() }
    }
    if (Build.VERSION.SDK_INT >= 34 && LocalManagerCouiToolbar.current) {
        val renderer = remember {
            runCatching { CouiFloatingRenderer.standalone() }.getOrElse { error ->
                Log.w("ManagerTopBarButton", "Unable to initialize the COUI toolbar renderer", error)
                null
            }
        }
        if (renderer != null) {
            val style = CouiTopAppBarButtonDefaults.style(CouiTheme.isDark)
            TopAppBarButton(Modifier, onClick, enabled, renderer = renderer, style = style) { icon() }
            return
        }
    }

    val source = remember { MutableInteractionSource() }
    val theme = CouiTheme.colorScheme
    Box(
        modifier = Modifier.size(48.dp).clickable(source, null, enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(theme.container)
                .couiButtonFeedback(interactionSource = source, enabled = enabled),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (enabled) theme.onSurface else theme.onSurface.copy(alpha = 0.38f),
                content = icon,
            )
        }
    }
}

@Composable
fun TopBarBackButton(onClick: () -> Unit) {
    ManagerTopBarButton(onClick = onClick) {
        Icon(painterResource(R.drawable.manager_coui_back), "Back")
    }
}
