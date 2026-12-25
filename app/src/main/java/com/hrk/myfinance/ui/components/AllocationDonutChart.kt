package com.hrk.myfinance.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.domain.AllocationSlice
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.ui.theme.JetBrainsMono
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

fun assetClassAccentColor(groupKey: String): Color = when (groupKey) {
    "Equity" -> Color(0xFF10B981)
    "Mutual Funds" -> Color(0xFF06B6D4)
    "Index Funds" -> Color(0xFF3B82F6)
    "Fixed Deposits" -> Color(0xFFF59E0B)
    "Bonds" -> Color(0xFF8B5CF6)
    "Sovereign Gold Bonds" -> Color(0xFFEAB308)
    else -> Color(0xFF34D399)
}

@Composable
fun AllocationDonutChartSection(
    slices: List<AllocationSlice>,
    totalValue: Double,
    selectedKey: String?,
    onSliceSelected: (String?) -> Unit,
    textPrimary: Color,
    textSecondary: Color,
    selectedRowBg: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val selectedSlice = slices.firstOrNull { it.groupKey == selectedKey }
    val centerAmount = selectedSlice?.amount ?: totalValue
    val centerLabel = selectedSlice?.label ?: "Investments"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("allocation_donut_section"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(144.dp)
                .testTag("allocation_donut_canvas"),
            contentAlignment = Alignment.Center,
        ) {
            InteractiveDonutCanvas(
                slices = slices,
                selectedKey = selectedKey,
                onSliceSelected = onSliceSelected,
                trackColor = trackColor,
                modifier = Modifier.fillMaxSize(),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = PortfolioCalculator.formatCompactInr(centerAmount, decimals = 1),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    color = textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            slices.forEach { slice ->
                val isSelected = selectedKey == null || selectedKey == slice.groupKey
                val isFocused = selectedKey == slice.groupKey
                val dotColor = assetClassAccentColor(slice.groupKey)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isFocused) selectedRowBg else Color.Transparent)
                        .clickable {
                            onSliceSelected(if (isFocused) null else slice.groupKey)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) dotColor else dotColor.copy(alpha = 0.35f)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) textPrimary else textSecondary.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = PortfolioCalculator.formatCompactInr(slice.amount, decimals = 1),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (isSelected) textPrimary else textSecondary.copy(alpha = 0.55f),
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f%%", slice.percentage),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                            ),
                            color = textSecondary.copy(alpha = if (isSelected) 0.9f else 0.45f),
                        )
                    }
                }
            }
        }
    }
}

private data class ArcSegment(
    val groupKey: String,
    val startAngle: Float,
    val sweepAngle: Float,
    val color: Color,
)

@Composable
private fun InteractiveDonutCanvas(
    slices: List<AllocationSlice>,
    selectedKey: String?,
    onSliceSelected: (String?) -> Unit,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donut_sweep",
    )

    val total = slices.sumOf { it.amount }.coerceAtLeast(1.0)
    val gapDegrees = if (slices.size > 1) 3.2f else 0f
    val totalGap = gapDegrees * slices.size
    val usableDegrees = (360f - totalGap).coerceAtLeast(1f)

    var cursor = -90f
    val segments = slices.map { slice ->
        val rawSweep = ((slice.amount / total) * usableDegrees).toFloat().coerceAtLeast(2f)
        val seg = ArcSegment(
            groupKey = slice.groupKey,
            startAngle = cursor,
            sweepAngle = rawSweep,
            color = assetClassAccentColor(slice.groupKey),
        )
        cursor += rawSweep + gapDegrees
        seg
    }

    Canvas(
        modifier = modifier.pointerInput(segments, selectedKey) {
            detectTapGestures { offset ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = offset.x - cx
                val dy = offset.y - cy
                val dist = hypot(dx, dy)
                val outerR = minOf(size.width, size.height) / 2f
                val innerR = outerR * 0.48f
                if (dist !in innerR..outerR) {
                    onSliceSelected(null)
                    return@detectTapGestures
                }
                var angle = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                if (angle < -90f) angle += 360f
                val hit = segments.firstOrNull { seg ->
                    val end = seg.startAngle + seg.sweepAngle
                    angle in seg.startAngle..end
                }
                if (hit != null) {
                    onSliceSelected(if (selectedKey == hit.groupKey) null else hit.groupKey)
                } else {
                    onSliceSelected(null)
                }
            }
        },
    ) {
        val baseStroke = size.minDimension * 0.145f
        val inset = baseStroke / 2f + 6.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = baseStroke),
        )

        segments.forEach { seg ->
            val isSelected = selectedKey == null || selectedKey == seg.groupKey
            val isFocused = selectedKey == seg.groupKey
            val sweep = seg.sweepAngle * animProgress

            if (isFocused) {
                drawArc(
                    color = seg.color.copy(alpha = 0.24f),
                    startAngle = seg.startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStroke + 8.dp.toPx(), cap = StrokeCap.Butt),
                )
            }

            drawArc(
                color = if (isSelected) seg.color else seg.color.copy(alpha = 0.30f),
                startAngle = seg.startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(
                    width = if (isFocused) baseStroke + 2.dp.toPx() else baseStroke,
                    cap = StrokeCap.Butt,
                ),
            )
        }
    }
}
