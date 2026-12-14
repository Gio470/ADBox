package dev.adbox.fina.ui.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** From 1, the same brightness, to 21, black on white. */
fun contrastRatio(a: Color, b: Color): Float {
    val first = a.luminance()
    val second = b.luminance()
    return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
}
