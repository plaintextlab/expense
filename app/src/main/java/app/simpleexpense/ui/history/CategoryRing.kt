package app.simpleexpense.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Ring
import app.simpleexpense.domain.RingSlice
import app.simpleexpense.ui.common.isCompactScreen

private val Thickness = 28.dp
private val Gap = 2.dp

/**
 * Spending by category as a ring, with the total in the middle. Tapping a slice opens its category.
 * The list under it says the same in words, and is what screen readers and the D-pad use.
 */
@Composable
internal fun CategoryRing(slices: List<RingSlice>, colors: List<Color>, totalPaise: Long, onOpen: (Long) -> Unit) {
    val current by rememberUpdatedState(slices)
    val open by rememberUpdatedState(onOpen)
    Box(
        Modifier.fillMaxWidth().padding(vertical = 12.dp)
            .clearAndSetSemantics { contentDescription = "Ring chart of spending by category, listed below" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (isCompactScreen()) 160.dp else 200.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { p ->
                        val outer = size.width / 2f
                        Ring.sliceAt(current, p.x - outer, p.y - size.height / 2f, outer - Thickness.toPx(), outer)
                            ?.categoryId?.let { open(it) }
                    }
                },
            ) {
                val stroke = Thickness.toPx()
                val radius = (size.width - stroke) / 2
                // The gap between slices, as an angle; a lone slice is a full circle.
                val gap = if (slices.size > 1) Math.toDegrees(Gap.toPx() / radius.toDouble()).toFloat() else 0f
                slices.forEachIndexed { i, s ->
                    drawArc(
                        color = colors[i],
                        startAngle = s.startDegrees - 90 + gap / 2,
                        sweepAngle = (s.sweepDegrees - gap).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(stroke),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Spent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("₹${Money.short(totalPaise)}", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            }
        }
    }
}
