package io.github.pdjm.livetv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

enum class Edge { TOP, BOTTOM, START, END }

/** Line along the chosen edge of an element. */
fun Modifier.edgeLine(edge: Edge, width: Dp, color: Color): Modifier = drawBehind {
    val w = width.toPx()
    when (edge) {
        Edge.TOP -> drawRect(color, Offset.Zero, Size(size.width, w))
        Edge.BOTTOM -> drawRect(color, Offset(0f, size.height - w), Size(size.width, w))
        Edge.START -> drawRect(color, Offset.Zero, Size(w, size.height))
        Edge.END -> drawRect(color, Offset(size.width - w, 0f), Size(w, size.height))
    }
}
