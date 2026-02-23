package com.example.photoeditor.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.example.photoeditor.model.*

@Composable
fun EditorCanvas(
    bitmap: Bitmap?,
    editorState: EditorState,
    onDrawPath: (DrawPath) -> Unit,
    onTapForText: (Offset) -> Unit,
    onCropUpdate: (CropRect) -> Unit,
    onCloneSourceSet: (Offset) -> Unit,
    onCloneDraw: (DrawPath, Offset) -> Unit,
    onSizeChanged: (IntSize) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) {
        bitmap?.asImageBitmap()
    }

    var currentPoints by remember { mutableStateOf(listOf<Offset>()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Crop state
    var cropStart by remember { mutableStateOf<Offset?>(null) }
    var cropEnd by remember { mutableStateOf<Offset?>(null) }

    // Clone drawing state
    var clonePoints by remember { mutableStateOf(listOf<Offset>()) }

    val drawModifier = when (editorState.currentTool) {
        EditorTool.DRAW -> {
            modifier
                .pointerInput(editorState.currentColor, editorState.currentStrokeWidth) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentPoints = listOf(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPoints = currentPoints + change.position
                        },
                        onDragEnd = {
                            if (currentPoints.size >= 2) {
                                onDrawPath(
                                    DrawPath(
                                        points = currentPoints,
                                        color = editorState.currentColor,
                                        strokeWidth = editorState.currentStrokeWidth
                                    )
                                )
                            }
                            currentPoints = emptyList()
                        }
                    )
                }
        }
        EditorTool.TEXT -> {
            modifier
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onTapForText(offset)
                    }
                }
        }
        EditorTool.CROP -> {
            modifier
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            cropStart = offset
                            cropEnd = offset
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            cropEnd = change.position
                            val start = cropStart ?: return@detectDragGestures
                            val end = change.position
                            val left = minOf(start.x, end.x) / canvasSize.width
                            val top = minOf(start.y, end.y) / canvasSize.height
                            val right = maxOf(start.x, end.x) / canvasSize.width
                            val bottom = maxOf(start.y, end.y) / canvasSize.height
                            onCropUpdate(CropRect(left, top, right, bottom))
                        },
                        onDragEnd = {
                            // Crop rect stays visible until user confirms
                        }
                    )
                }
        }
        EditorTool.CLONE -> {
            if (editorState.cloneSourcePoint == null) {
                // First tap sets clone source
                modifier
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onCloneSourceSet(offset)
                        }
                    }
            } else {
                // Drag to clone paint
                modifier
                    .pointerInput(editorState.cloneSourcePoint, editorState.currentStrokeWidth) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                clonePoints = listOf(offset)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                // Interpolate points for smoother clone painting
                                val lastPoint = clonePoints.lastOrNull() ?: change.position
                                val newPoint = change.position
                                val interpolated = interpolatePoints(lastPoint, newPoint, editorState.currentStrokeWidth / 3)
                                clonePoints = clonePoints + interpolated
                            },
                            onDragEnd = {
                                if (clonePoints.isNotEmpty()) {
                                    val srcPoint = editorState.cloneSourcePoint!!
                                    val firstDrawPoint = clonePoints.first()
                                    val sourceOffset = Offset(
                                        srcPoint.x - firstDrawPoint.x,
                                        srcPoint.y - firstDrawPoint.y
                                    )
                                    onCloneDraw(
                                        DrawPath(
                                            points = clonePoints,
                                            color = Color.Transparent,
                                            strokeWidth = editorState.currentStrokeWidth
                                        ),
                                        sourceOffset
                                    )
                                }
                                clonePoints = emptyList()
                            }
                        )
                    }
            }
        }
        EditorTool.NONE -> modifier
    }

    Canvas(
        modifier = drawModifier
            .fillMaxSize()
            .onSizeChanged { size ->
                canvasSize = size
                onSizeChanged(size)
            }
    ) {
        // Draw background
        drawRect(Color(0xFF2A2A2A))

        // Draw image
        imageBitmap?.let { img ->
            drawImage(
                image = img,
                dstSize = IntSize(size.width.toInt(), size.height.toInt())
            )
        }

        // Draw clone paths - sample colors from bitmap
        for ((clonePath, sourceOff) in editorState.clonePaths) {
            for (point in clonePath.points) {
                val srcX = (point.x + sourceOff.x).toInt()
                    .coerceIn(0, size.width.toInt() - 1)
                val srcY = (point.y + sourceOff.y).toInt()
                    .coerceIn(0, size.height.toInt() - 1)

                // Sample from original bitmap
                bitmap?.let { bmp ->
                    val scaledX = (srcX.toFloat() / size.width * bmp.width).toInt()
                        .coerceIn(0, bmp.width - 1)
                    val scaledY = (srcY.toFloat() / size.height * bmp.height).toInt()
                        .coerceIn(0, bmp.height - 1)
                    val pixelColor = Color(bmp.getPixel(scaledX, scaledY))
                    drawCircle(
                        color = pixelColor,
                        radius = clonePath.strokeWidth / 2,
                        center = point
                    )
                }
            }
        }

        // Draw current clone stroke in progress
        if (clonePoints.isNotEmpty() && editorState.cloneSourcePoint != null) {
            val srcPoint = editorState.cloneSourcePoint
            val firstDrawPoint = clonePoints.first()
            val liveSourceOffset = Offset(
                srcPoint.x - firstDrawPoint.x,
                srcPoint.y - firstDrawPoint.y
            )
            for (point in clonePoints) {
                val srcX = (point.x + liveSourceOffset.x).toInt()
                    .coerceIn(0, size.width.toInt() - 1)
                val srcY = (point.y + liveSourceOffset.y).toInt()
                    .coerceIn(0, size.height.toInt() - 1)

                bitmap?.let { bmp ->
                    val scaledX = (srcX.toFloat() / size.width * bmp.width).toInt()
                        .coerceIn(0, bmp.width - 1)
                    val scaledY = (srcY.toFloat() / size.height * bmp.height).toInt()
                        .coerceIn(0, bmp.height - 1)
                    val pixelColor = Color(bmp.getPixel(scaledX, scaledY))
                    drawCircle(
                        color = pixelColor,
                        radius = editorState.currentStrokeWidth / 2,
                        center = point
                    )
                }
            }
        }

        // Draw completed paths
        for (drawPath in editorState.drawPaths) {
            if (drawPath.points.size >= 2) {
                val path = Path().apply {
                    moveTo(drawPath.points[0].x, drawPath.points[0].y)
                    for (i in 1 until drawPath.points.size) {
                        lineTo(drawPath.points[i].x, drawPath.points[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = drawPath.color,
                    style = Stroke(
                        width = drawPath.strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        // Draw current path being drawn
        if (currentPoints.size >= 2) {
            val path = Path().apply {
                moveTo(currentPoints[0].x, currentPoints[0].y)
                for (i in 1 until currentPoints.size) {
                    lineTo(currentPoints[i].x, currentPoints[i].y)
                }
            }
            drawPath(
                path = path,
                color = editorState.currentColor,
                style = Stroke(
                    width = editorState.currentStrokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // Draw text overlays
        for (textOverlay in editorState.textOverlays) {
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = textOverlay.color.toArgb()
                    textSize = textOverlay.fontSize * 3f
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                canvas.nativeCanvas.drawText(
                    textOverlay.text,
                    textOverlay.position.x,
                    textOverlay.position.y,
                    paint
                )
            }
        }

        // Draw crop overlay
        if (editorState.currentTool == EditorTool.CROP && cropStart != null && cropEnd != null) {
            val start = cropStart!!
            val end = cropEnd!!
            val cropRect = Rect(
                left = minOf(start.x, end.x),
                top = minOf(start.y, end.y),
                right = maxOf(start.x, end.x),
                bottom = maxOf(start.y, end.y)
            )

            // Dim area outside crop
            drawRect(
                color = Color.Black.copy(alpha = 0.5f),
                topLeft = Offset.Zero,
                size = androidx.compose.ui.geometry.Size(size.width, cropRect.top)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.5f),
                topLeft = Offset(0f, cropRect.bottom),
                size = androidx.compose.ui.geometry.Size(size.width, size.height - cropRect.bottom)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.5f),
                topLeft = Offset(0f, cropRect.top),
                size = androidx.compose.ui.geometry.Size(cropRect.left, cropRect.height)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.5f),
                topLeft = Offset(cropRect.right, cropRect.top),
                size = androidx.compose.ui.geometry.Size(size.width - cropRect.right, cropRect.height)
            )

            // Draw crop border
            drawRect(
                color = Color.White,
                topLeft = Offset(cropRect.left, cropRect.top),
                size = androidx.compose.ui.geometry.Size(cropRect.width, cropRect.height),
                style = Stroke(width = 2f)
            )

            // Draw corner handles
            val handleSize = 20f
            listOf(
                Offset(cropRect.left, cropRect.top),
                Offset(cropRect.right, cropRect.top),
                Offset(cropRect.left, cropRect.bottom),
                Offset(cropRect.right, cropRect.bottom)
            ).forEach { corner ->
                drawCircle(
                    color = Color.White,
                    radius = handleSize / 2,
                    center = corner
                )
            }
        }

        // Draw clone source indicator
        if (editorState.currentTool == EditorTool.CLONE && editorState.cloneSourcePoint != null) {
            val src = editorState.cloneSourcePoint
            drawCircle(
                color = Color.Cyan,
                radius = 15f,
                center = src,
                style = Stroke(width = 3f)
            )
            // Crosshair
            drawLine(Color.Cyan, Offset(src.x - 20f, src.y), Offset(src.x + 20f, src.y), strokeWidth = 2f)
            drawLine(Color.Cyan, Offset(src.x, src.y - 20f), Offset(src.x, src.y + 20f), strokeWidth = 2f)
        }
    }
}

/**
 * Interpolate points between two offsets for smooth clone painting.
 * Creates intermediate points spaced by the given step distance.
 */
private fun interpolatePoints(start: Offset, end: Offset, step: Float): List<Offset> {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val distance = kotlin.math.sqrt(dx * dx + dy * dy)

    if (distance < step) {
        return listOf(end)
    }

    val steps = (distance / step).toInt()
    val points = mutableListOf<Offset>()

    for (i in 1..steps) {
        val ratio = i.toFloat() / steps
        points.add(Offset(
            start.x + dx * ratio,
            start.y + dy * ratio
        ))
    }

    // Always include the end point
    if (points.lastOrNull() != end) {
        points.add(end)
    }

    return points
}
