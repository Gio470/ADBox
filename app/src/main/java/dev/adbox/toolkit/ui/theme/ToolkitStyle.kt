package dev.adbox.toolkit.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import dev.adbox.fina.ui.component.coui.rememberCouiTextStyle
import androidx.compose.ui.unit.dp

/** The theme's colours as ADBox's own pages use them. */
internal class ToolkitColors(
    val accent: Color, val card: Color, val text: Color, val summary: Color, val disabled: Color,
    /** Chips and fields. On the page they look like a card, on a card they are a shade of it. */
    val fill: Color,
    /** The card behind something that is running or needs attention. */
    val tint: Color
)

internal val toolkitColors: ToolkitColors
    @Composable get() {
        val page = CouiPageDefaults.themeColors(CouiTheme.isDark)
        return ToolkitColors(
            page.accent, page.card, page.title, page.summary, page.disabled, if (LocalOnCard.current) page.title.copy(alpha = .07f) else page.card,
            page.accent.copy(alpha = .12f).compositeOver(page.card)
        )
    }

internal val LocalOnCard = staticCompositionLocalOf { false }

internal object ToolkitShapes {
    val card = CouiPageDefaults.shape
    val inner = CouiShape(12.dp)
}

/** COUI's text sizes under Material's names, so a page of ADBox reads like the pages around it. */
@Composable internal fun ToolkitText(content: @Composable () -> Unit) {
    val type = MaterialTheme.typography
    val title = rememberCouiTextStyle(CouiTextKind.ItemTitle)
    val summary = rememberCouiTextStyle(CouiTextKind.ItemSummary)
    val heading = rememberCouiTextStyle(CouiTextKind.SheetTitle)
    // MaterialTheme sets its own text style for what is inside, with wider letter spacing than COUI's.
    val text = LocalTextStyle.current
    MaterialTheme(
        typography = Typography(
            displayLarge = type.displayLarge, displayMedium = type.displayMedium, displaySmall = type.displaySmall,
            headlineLarge = type.headlineLarge, headlineMedium = type.headlineMedium, headlineSmall = type.headlineSmall,
            titleLarge = heading, titleMedium = title, titleSmall = title,
            bodyLarge = type.bodyLarge, bodyMedium = summary, bodySmall = summary,
            labelLarge = type.labelLarge, labelMedium = type.labelMedium, labelSmall = type.labelSmall
        )
    ) { CompositionLocalProvider(LocalTextStyle provides text, content = content) }
}
