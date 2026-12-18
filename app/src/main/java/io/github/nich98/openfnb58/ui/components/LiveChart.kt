package io.github.nich98.openfnb58.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nich98.openfnb58.model.DataRecord
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ChartSeriesSpec(
    val name: String,
    val color: Color,
    val isRightAxis: Boolean = false,
    val fillArea: Boolean = false,
    val valueSelector: (DataRecord) -> Double
)

enum class ChartInteractionMode {
    MEASURE,
    PAN_ZOOM
}

private const val MAX_WINDOW_SECS = 3600.0
private val AXIS_PAD_DP = 28.dp

@Composable
fun LiveChart(
    title: String,
    leftUnit: String,
    rightUnit: String? = null,
    records: List<DataRecord>,
    recordsVersion: Long,
    seriesList: List<ChartSeriesSpec>,
    viewLeft: Double,
    windowSecs: Double,
    selectionStart: Double,
    selectionEnd: Double,
    interactionMode: ChartInteractionMode,
    onRangeSelected: (Double, Double) -> Unit,
    onClearSelection: () -> Unit,
    onViewChanged: (Double, Double) -> Unit,
    hiddenSeries: Set<String> = emptySet(),
    onToggleSeries: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val axisLabelColor = colorScheme.onSurfaceVariant
    val axisLabelStyle = remember(axisLabelColor) {
        TextStyle(color = axisLabelColor, fontSize = 10.sp)
    }
    val labelCache = remember(axisLabelStyle) { HashMap<String, TextLayoutResult>(32) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }

    val gridColor = colorScheme.outlineVariant.copy(alpha = 0.6f)
    val borderColor = colorScheme.outlineVariant
    val selectionFill = colorScheme.primary.copy(alpha = 0.16f)
    val selectionStroke = colorScheme.primary.copy(alpha = 0.8f)

    val currentViewLeft by rememberUpdatedState(viewLeft)
    val currentWindowSecs by rememberUpdatedState(windowSecs)
    val currentMode by rememberUpdatedState(interactionMode)
    val currentOnRangeSelected by rememberUpdatedState(onRangeSelected)
    val currentOnViewChanged by rememberUpdatedState(onViewChanged)

    var dragStartT by remember { mutableDoubleStateOf(-1.0) }
    var dragEndT by remember { mutableDoubleStateOf(-1.0) }

    fun measureLabel(text: String): TextLayoutResult {
        labelCache[text]?.let { return it }
        if (labelCache.size > 64) labelCache.clear()
        val measured = textMeasurer.measure(text, axisLabelStyle)
        labelCache[text] = measured
        return measured
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            // Expressive Chart Header + Pill Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (s in seriesList) {
                        val isVisible = s.name !in hiddenSeries
                        Surface(
                            shape = CircleShape,
                            color = if (isVisible) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerLow,
                            border = if (isVisible) null else BorderStroke(
                                1.dp,
                                colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .then(
                                    if (onToggleSeries != null) {
                                        Modifier.clickable { onToggleSeries(s.name) }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(
                                            if (isVisible) s.color else s.color.copy(alpha = 0.3f),
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = s.name,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        textDecoration = if (isVisible) TextDecoration.None else TextDecoration.LineThrough
                                    ),
                                    color = if (isVisible) {
                                        colorScheme.onSurfaceVariant
                                    } else {
                                        colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Plot Canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { onClearSelection() }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val leftPadPx = AXIS_PAD_DP.toPx()
                            val rightPadPx = AXIS_PAD_DP.toPx()
                            val plotW = max(1f, size.width - leftPadPx - rightPadPx)

                            fun xToTime(x: Float): Double {
                                val frac = ((x - leftPadPx) / plotW).coerceIn(0f, 1f)
                                return currentViewLeft + frac * currentWindowSecs
                            }

                            var isPinching = false
                            var prevX = firstDown.position.x
                            if (currentMode == ChartInteractionMode.MEASURE) {
                                dragStartT = xToTime(firstDown.position.x)
                                dragEndT = dragStartT
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                if (changes.all { !it.pressed }) {
                                    if (currentMode == ChartInteractionMode.MEASURE && !isPinching &&
                                        dragStartT >= 0.0 && dragEndT >= 0.0
                                    ) {
                                        val t0 = min(dragStartT, dragEndT)
                                        val t1 = max(dragStartT, dragEndT)
                                        if (t1 - t0 > 0.05) {
                                            currentOnRangeSelected(t0, t1)
                                        }
                                    }
                                    dragStartT = -1.0
                                    dragEndT = -1.0
                                    break
                                }

                                if (changes.count { it.pressed } >= 2) {
                                    isPinching = true
                                    dragStartT = -1.0
                                    dragEndT = -1.0
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f && zoom > 0.1f) {
                                        val newWin = (currentWindowSecs / zoom).coerceIn(1.0, MAX_WINDOW_SECS)
                                        val centerT = currentViewLeft + currentWindowSecs * 0.5
                                        val newLeft = max(0.0, centerT - newWin * 0.5)
                                        currentOnViewChanged(newLeft, newWin)
                                        changes.forEach { it.consume() }
                                    }
                                } else if (!isPinching && changes.size == 1) {
                                    val ch = changes[0]
                                    if (currentMode == ChartInteractionMode.MEASURE) {
                                        dragEndT = xToTime(ch.position.x)
                                        ch.consume()
                                    } else {
                                        val dx = ch.position.x - prevX
                                        prevX = ch.position.x
                                        if (dx != 0f) {
                                            val dt = -(dx / plotW) * currentWindowSecs
                                            currentOnViewChanged(
                                                max(0.0, currentViewLeft + dt),
                                                currentWindowSecs
                                            )
                                            ch.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION")
                    recordsVersion

                    val leftPad = AXIS_PAD_DP.toPx()
                    val rightPad = AXIS_PAD_DP.toPx()
                    val topPad = 8.dp.toPx()
                    val bottomPad = 20.dp.toPx()

                    val plotLeft = leftPad
                    val plotTop = topPad
                    val plotW = max(1f, size.width - leftPad - rightPad)
                    val plotH = max(1f, size.height - topPad - bottomPad)
                    val plotRight = plotLeft + plotW
                    val plotBottom = plotTop + plotH

                    val tMin = viewLeft
                    val tMax = viewLeft + windowSecs

                    val activeSeries = seriesList.filter { it.name !in hiddenSeries }
                    val hasLeftSeries = activeSeries.any { !it.isRightAxis }
                    val hasRightSeries = rightUnit != null && activeSeries.any { it.isRightAxis }

                    var leftMax = 1.0
                    var rightMax = 0.5

                    for (r in records) {
                        if (r.timestamp < tMin || r.timestamp > tMax) continue
                        for (s in activeSeries) {
                            val v = s.valueSelector(r)
                            if (!v.isFinite()) continue
                            if (s.isRightAxis) {
                                if (v > rightMax) rightMax = v
                            } else {
                                if (v > leftMax) leftMax = v
                            }
                        }
                    }

                    val leftScaleMax = niceCeil(leftMax * 1.12)
                    val rightScaleMax = niceCeil(rightMax * 1.15)

                    val gridCount = 4
                    for (i in 0..gridCount) {
                        val frac = i.toFloat() / gridCount
                        val y = plotBottom - frac * plotH
                        drawLine(
                            color = gridColor,
                            start = Offset(plotLeft, y),
                            end = Offset(plotRight, y),
                            strokeWidth = 1f,
                            pathEffect = if (i == 0) null else dashEffect
                        )

                        if (hasLeftSeries) {
                            val measured = measureLabel(formatAxisVal(frac * leftScaleMax))
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(
                                    max(0f, plotLeft - measured.size.width - 3.dp.toPx()),
                                    y - measured.size.height / 2f
                                )
                            )
                        }

                        if (hasRightSeries) {
                            val rMeasured = measureLabel(formatAxisVal(frac * rightScaleMax))
                            drawText(
                                textLayoutResult = rMeasured,
                                topLeft = Offset(
                                    min(size.width - rMeasured.size.width, plotRight + 3.dp.toPx()),
                                    y - rMeasured.size.height / 2f
                                )
                            )
                        }
                    }

                    val xTicks = 5
                    for (i in 0..xTicks) {
                        val frac = i.toFloat() / xTicks
                        val x = plotLeft + frac * plotW
                        drawLine(
                            color = gridColor,
                            start = Offset(x, plotTop),
                            end = Offset(x, plotBottom),
                            strokeWidth = 1f,
                            pathEffect = if (i == 0 || i == xTicks) null else dashEffect
                        )
                        val tVal = tMin + frac * windowSecs
                        val tMeasured = measureLabel(formatTimeAxis(tVal, windowSecs))
                        val labelX = when (i) {
                            0 -> plotLeft
                            xTicks -> plotRight - tMeasured.size.width
                            else -> x - tMeasured.size.width / 2f
                        }.coerceIn(plotLeft, max(plotLeft, plotRight - tMeasured.size.width))
                        drawText(
                            textLayoutResult = tMeasured,
                            topLeft = Offset(
                                labelX,
                                plotBottom + 3.dp.toPx()
                            )
                        )
                    }

                    drawRect(
                        color = borderColor,
                        topLeft = Offset(plotLeft, plotTop),
                        size = Size(plotW, plotH),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    val sel0 = if (dragStartT >= 0.0 && dragEndT >= 0.0) min(dragStartT, dragEndT) else selectionStart
                    val sel1 = if (dragStartT >= 0.0 && dragEndT >= 0.0) max(dragStartT, dragEndT) else selectionEnd
                    if (sel0 >= 0.0 && sel1 > sel0) {
                        val x0 = (plotLeft + ((sel0 - tMin) / windowSecs).toFloat() * plotW)
                            .coerceIn(plotLeft, plotRight)
                        val x1 = (plotLeft + ((sel1 - tMin) / windowSecs).toFloat() * plotW)
                            .coerceIn(plotLeft, plotRight)
                        if (x1 > x0) {
                            drawRect(
                                color = selectionFill,
                                topLeft = Offset(x0, plotTop),
                                size = Size(x1 - x0, plotH)
                            )
                            drawLine(
                                color = selectionStroke,
                                start = Offset(x0, plotTop),
                                end = Offset(x0, plotBottom),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawLine(
                                color = selectionStroke,
                                start = Offset(x1, plotTop),
                                end = Offset(x1, plotBottom),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }

                    if (records.isNotEmpty() && activeSeries.isNotEmpty()) {
                        val maxBuckets = max(1, plotW.toInt())
                        val useDownsampling = records.size > maxBuckets * 2
                        val strokeWidthPx = 2.2.dp.toPx()

                        for (s in activeSeries) {
                            linePath.reset()
                            fillPath.reset()
                            val yMax = if (s.isRightAxis) rightScaleMax else leftScaleMax
                            var started = false
                            var firstX = plotLeft
                            var lastX = plotLeft

                            fun addPoint(x: Float, y: Float) {
                                if (!started) {
                                    linePath.moveTo(x, y)
                                    if (s.fillArea) {
                                        fillPath.moveTo(x, plotBottom)
                                        fillPath.lineTo(x, y)
                                    }
                                    firstX = x
                                    started = true
                                } else {
                                    linePath.lineTo(x, y)
                                    if (s.fillArea) fillPath.lineTo(x, y)
                                }
                                lastX = x
                            }

                            fun toX(t: Double): Float =
                                (plotLeft + ((t - tMin) / windowSecs).toFloat() * plotW)
                                    .coerceIn(plotLeft - 2f, plotRight + 2f)

                            fun toY(v: Double): Float =
                                (plotBottom - ((v / yMax).toFloat().coerceIn(0f, 1.05f)) * plotH)
                                    .coerceIn(plotTop, plotBottom)

                            if (!useDownsampling) {
                                for (r in records) {
                                    if (r.timestamp > tMax && started) {
                                        val v = s.valueSelector(r)
                                        if (v.isFinite()) addPoint(toX(r.timestamp), toY(v))
                                        break
                                    }
                                    val v = s.valueSelector(r)
                                    if (!v.isFinite()) continue
                                    addPoint(toX(r.timestamp), toY(v))
                                }
                            } else {
                                // Min-max pixel-bucket downsampling preserves sharp spikes at 60 fps
                                var curBucket = Int.MIN_VALUE
                                var minX = 0f
                                var minY = 0f
                                var minVal = Double.POSITIVE_INFINITY
                                var minIdx = -1
                                var maxX = 0f
                                var maxY = 0f
                                var maxVal = Double.NEGATIVE_INFINITY
                                var maxIdx = -1
                                var lastInBucketX = 0f
                                var lastInBucketY = 0f
                                var hasBucketData = false

                                fun flushBucket() {
                                    if (!hasBucketData) return
                                    if (minIdx == maxIdx) {
                                        addPoint(minX, minY)
                                    } else if (minIdx < maxIdx) {
                                        addPoint(minX, minY)
                                        addPoint(maxX, maxY)
                                    } else {
                                        addPoint(maxX, maxY)
                                        addPoint(minX, minY)
                                    }
                                    hasBucketData = false
                                    minVal = Double.POSITIVE_INFINITY
                                    maxVal = Double.NEGATIVE_INFINITY
                                    minIdx = -1
                                    maxIdx = -1
                                }

                                for (idx in records.indices) {
                                    val r = records[idx]
                                    if (r.timestamp > tMax && (started || hasBucketData)) {
                                        flushBucket()
                                        val v = s.valueSelector(r)
                                        if (v.isFinite()) addPoint(toX(r.timestamp), toY(v))
                                        break
                                    }
                                    val v = s.valueSelector(r)
                                    if (!v.isFinite()) continue
                                    val x = toX(r.timestamp)
                                    val y = toY(v)
                                    val bucket = ((x - plotLeft).coerceIn(0f, plotW)).toInt()
                                    if (bucket != curBucket) {
                                        flushBucket()
                                        curBucket = bucket
                                    }
                                    if (v < minVal) {
                                        minVal = v
                                        minX = x
                                        minY = y
                                        minIdx = idx
                                    }
                                    if (v > maxVal) {
                                        maxVal = v
                                        maxX = x
                                        maxY = y
                                        maxIdx = idx
                                    }
                                    lastInBucketX = x
                                    lastInBucketY = y
                                    hasBucketData = true
                                }
                                flushBucket()
                                if (started && lastInBucketX > lastX) {
                                    addPoint(lastInBucketX, lastInBucketY)
                                }
                            }

                            if (started) {
                                if (s.fillArea) {
                                    fillPath.lineTo(lastX, plotBottom)
                                    fillPath.lineTo(firstX, plotBottom)
                                    fillPath.close()
                                    drawPath(
                                        path = fillPath,
                                        color = s.color.copy(alpha = 0.18f)
                                    )
                                }
                                drawPath(
                                    path = linePath,
                                    color = s.color,
                                    style = Stroke(
                                        width = strokeWidthPx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun niceCeil(value: Double): Double {
    if (value <= 0.0 || !value.isFinite()) return 1.0
    val exp = floor(log10(value))
    val base = 10.0.pow(exp)
    val frac = value / base
    val niceFrac = when {
        frac <= 1.0 -> 1.0
        frac <= 1.5 -> 1.5
        frac <= 2.0 -> 2.0
        frac <= 3.0 -> 3.0
        frac <= 5.0 -> 5.0
        frac <= 7.5 -> 7.5
        else -> 10.0
    }
    return ceil(niceFrac * base * 100.0) / 100.0
}

private fun formatAxisVal(v: Double): String = when {
    v >= 100.0 -> String.format(Locale.US, "%.0f", v)
    v >= 10.0 -> String.format(Locale.US, "%.1f", v)
    else -> String.format(Locale.US, "%.2f", v)
}

private fun formatTimeAxis(secs: Double, windowSecs: Double): String {
    val s = max(0.0, secs)
    val subSecond = windowSecs <= 5.0
    return when {
        s < 60.0 && subSecond -> String.format(Locale.US, "%.1fs", s)
        s < 60.0 -> String.format(Locale.US, "%.0fs", s)
        subSecond -> {
            val m = (s / 60).toInt()
            val rem = s % 60.0
            String.format(Locale.US, "%dm%.1fs", m, rem)
        }
        else -> {
            val m = (s / 60).toInt()
            val rem = (s % 60).toInt()
            "${m}m${rem}s"
        }
    }
}
