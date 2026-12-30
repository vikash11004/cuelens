package app.cuelens.core

import android.graphics.Rect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

// Bounds are in window pixels. Split before applying safe drawing insets to each pane.
@Composable
fun AdaptivePage(
    hinges: List<Rect>,
    studio: Boolean = false,
    header: @Composable ColumnScope.() -> Unit,
    first: @Composable ColumnScope.() -> Unit,
    second: (@Composable ColumnScope.() -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        val density = LocalDensity.current
        val panes = androidx.compose.runtime.remember(constraints, hinges) {
            safePanes(constraints.maxWidth, constraints.maxHeight, hinges)
        }
        if (panes.size > 1) {
            val selected = panes.sortedByDescending { it.width().toLong() * it.height() }
                .take(if (second == null) 1 else 2)
                .sortedWith(compareBy(Rect::top, Rect::left))
            selected.forEachIndexed { index, rect ->
                val location = with(density) {
                    Modifier.absoluteOffset(rect.left.toDp(), rect.top.toDp())
                        .size(rect.width().toDp(), rect.height().toDp())
                }
                Pane(location) {
                    if (index == 0) {
                        header()
                        first()
                    } else second?.invoke(this)
                }
            }
        } else {
            val wide = maxWidth >= 640.dp && second != null && (!studio || maxWidth > maxHeight)
            Pane(Modifier.fillMaxSize(), wide = wide, studio = studio, short = maxHeight < 510.dp) {
                header()
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                        Column(Modifier.weight(1f), content = first)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.lg), content = second)
                    }
                } else {
                    first()
                    second?.invoke(this)
                }
            }
        }
    }
}

// Partition in physical pixels, including zero-width creases. Never bridge two displays.
internal fun safePanes(width: Int, height: Int, hinges: List<Rect>): List<Rect> {
    var panes = listOf(Rect(0, 0, width, height))
    for (hinge in hinges) {
        panes = panes.flatMap { p ->
            when {
                hinge.height() > hinge.width() && hinge.left > p.left && hinge.right < p.right &&
                    hinge.bottom > p.top && hinge.top < p.bottom -> listOf(
                    Rect(p.left, p.top, hinge.left, p.bottom),
                    Rect(hinge.right, p.top, p.right, p.bottom),
                )
                hinge.width() > hinge.height() && hinge.top > p.top && hinge.bottom < p.bottom &&
                    hinge.right > p.left && hinge.left < p.right -> listOf(
                    Rect(p.left, p.top, p.right, hinge.top),
                    Rect(p.left, hinge.bottom, p.right, p.bottom),
                )
                else -> listOf(p)
            }
        }
    }
    return panes
}

@Composable
private fun Pane(modifier: Modifier, wide: Boolean = false,
    studio: Boolean = false, short: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = if (wide) 1120.dp else if (studio) 720.dp else 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (short) 6.dp else Space.md),
            verticalArrangement = Arrangement.spacedBy(if (short) 10.dp else 20.dp),
            content = content,
        )
    }
}
