package com.example.photoeditor.viewmodel

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import com.example.photoeditor.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PhotoEditorViewModel : ViewModel() {

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _imageUri = MutableStateFlow<Uri?>(null)
    val imageUri: StateFlow<Uri?> = _imageUri.asStateFlow()

    private val _imageBitmap = MutableStateFlow<Bitmap?>(null)
    val imageBitmap: StateFlow<Bitmap?> = _imageBitmap.asStateFlow()

    fun loadImage(uri: Uri, context: Context) {
        _imageUri.value = uri
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            _imageBitmap.value = bitmap?.copy(Bitmap.Config.ARGB_8888, true)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun selectTool(tool: EditorTool) {
        _state.update { it.copy(currentTool = tool, cloneSourcePoint = null) }
    }

    fun setColor(color: androidx.compose.ui.graphics.Color) {
        _state.update { it.copy(currentColor = color) }
    }

    fun setStrokeWidth(width: Float) {
        _state.update { it.copy(currentStrokeWidth = width) }
    }

    fun setFontSize(size: Float) {
        _state.update { it.copy(currentFontSize = size) }
    }

    fun addDrawPath(path: DrawPath) {
        val action = EditorAction.AddDrawPath(path)
        _state.update {
            it.copy(
                drawPaths = it.drawPaths + path,
                undoStack = it.undoStack + action,
                redoStack = emptyList()
            )
        }
    }

    fun addTextOverlay(text: String, position: Offset) {
        val overlay = TextOverlay(
            text = text,
            position = position,
            color = _state.value.currentColor,
            fontSize = _state.value.currentFontSize
        )
        val action = EditorAction.AddText(overlay)
        _state.update {
            it.copy(
                textOverlays = it.textOverlays + overlay,
                undoStack = it.undoStack + action,
                redoStack = emptyList()
            )
        }
    }

    fun applyCrop(cropRect: CropRect, context: Context) {
        val bitmap = _imageBitmap.value ?: return
        val action = EditorAction.ApplyCrop(cropRect)

        val left = (cropRect.left * bitmap.width).toInt().coerceIn(0, bitmap.width)
        val top = (cropRect.top * bitmap.height).toInt().coerceIn(0, bitmap.height)
        val right = (cropRect.right * bitmap.width).toInt().coerceIn(0, bitmap.width)
        val bottom = (cropRect.bottom * bitmap.height).toInt().coerceIn(0, bitmap.height)

        val width = (right - left).coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)

        val croppedBitmap = Bitmap.createBitmap(bitmap, left, top, width, height)
        _imageBitmap.value = croppedBitmap.copy(Bitmap.Config.ARGB_8888, true)

        _state.update {
            it.copy(
                undoStack = it.undoStack + action,
                redoStack = emptyList(),
                drawPaths = emptyList(),
                textOverlays = emptyList(),
                clonePaths = emptyList()
            )
        }
    }

    fun setCloneSource(point: Offset) {
        _state.update { it.copy(cloneSourcePoint = point) }
    }

    fun addClonePath(path: DrawPath, sourceOffset: Offset) {
        val action = EditorAction.AddClonePath(path, sourceOffset)
        _state.update {
            it.copy(
                clonePaths = it.clonePaths + (path to sourceOffset),
                undoStack = it.undoStack + action,
                redoStack = emptyList()
            )
        }
    }

    fun undo() {
        val currentState = _state.value
        if (currentState.undoStack.isEmpty()) return

        val lastAction = currentState.undoStack.last()
        val newUndoStack = currentState.undoStack.dropLast(1)

        when (lastAction) {
            is EditorAction.AddDrawPath -> {
                _state.update {
                    it.copy(
                        drawPaths = it.drawPaths.dropLast(1),
                        undoStack = newUndoStack,
                        redoStack = it.redoStack + lastAction
                    )
                }
            }
            is EditorAction.AddText -> {
                _state.update {
                    it.copy(
                        textOverlays = it.textOverlays.filter { t -> t.id != lastAction.textOverlay.id },
                        undoStack = newUndoStack,
                        redoStack = it.redoStack + lastAction
                    )
                }
            }
            is EditorAction.ApplyCrop -> {
                // Crop undo is not supported in a simple manner - notify user
                _state.update {
                    it.copy(
                        undoStack = newUndoStack,
                        redoStack = it.redoStack + lastAction
                    )
                }
            }
            is EditorAction.AddClonePath -> {
                _state.update {
                    it.copy(
                        clonePaths = it.clonePaths.dropLast(1),
                        undoStack = newUndoStack,
                        redoStack = it.redoStack + lastAction
                    )
                }
            }
        }
    }

    fun redo() {
        val currentState = _state.value
        if (currentState.redoStack.isEmpty()) return

        val lastAction = currentState.redoStack.last()
        val newRedoStack = currentState.redoStack.dropLast(1)

        when (lastAction) {
            is EditorAction.AddDrawPath -> {
                _state.update {
                    it.copy(
                        drawPaths = it.drawPaths + lastAction.path,
                        undoStack = it.undoStack + lastAction,
                        redoStack = newRedoStack
                    )
                }
            }
            is EditorAction.AddText -> {
                _state.update {
                    it.copy(
                        textOverlays = it.textOverlays + lastAction.textOverlay,
                        undoStack = it.undoStack + lastAction,
                        redoStack = newRedoStack
                    )
                }
            }
            is EditorAction.ApplyCrop -> {
                _state.update {
                    it.copy(
                        undoStack = it.undoStack + lastAction,
                        redoStack = newRedoStack
                    )
                }
            }
            is EditorAction.AddClonePath -> {
                _state.update {
                    it.copy(
                        clonePaths = it.clonePaths + (lastAction.path to lastAction.sourceOffset),
                        undoStack = it.undoStack + lastAction,
                        redoStack = newRedoStack
                    )
                }
            }
        }
    }

    val canUndo: Boolean get() = _state.value.undoStack.isNotEmpty()
    val canRedo: Boolean get() = _state.value.redoStack.isNotEmpty()

    /**
     * Creates the final edited bitmap with all overlays applied.
     */
    fun createEditedBitmap(canvasWidth: Int, canvasHeight: Int): Bitmap? {
        val bitmap = _imageBitmap.value ?: return null
        val currentState = _state.value

        val resultBitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)

        // Draw the base image scaled to canvas
        val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
        val dstRect = Rect(0, 0, canvasWidth, canvasHeight)
        canvas.drawBitmap(bitmap, srcRect, dstRect, null)

        // Draw paths
        for (drawPath in currentState.drawPaths) {
            val paint = Paint().apply {
                color = drawPath.color.toArgb()
                strokeWidth = drawPath.strokeWidth
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                isAntiAlias = true
            }
            if (drawPath.points.size >= 2) {
                val path = Path()
                path.moveTo(drawPath.points[0].x, drawPath.points[0].y)
                for (i in 1 until drawPath.points.size) {
                    path.lineTo(drawPath.points[i].x, drawPath.points[i].y)
                }
                canvas.drawPath(path, paint)
            }
        }

        // Draw clone paths
        for ((clonePath, sourceOff) in currentState.clonePaths) {
            if (clonePath.points.isNotEmpty()) {
                for (point in clonePath.points) {
                    val srcX = (point.x + sourceOff.x).toInt().coerceIn(0, canvasWidth - 1)
                    val srcY = (point.y + sourceOff.y).toInt().coerceIn(0, canvasHeight - 1)
                    val scaledSrcX = (srcX.toFloat() / canvasWidth * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                    val scaledSrcY = (srcY.toFloat() / canvasHeight * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                    val sampledColor = bitmap.getPixel(scaledSrcX, scaledSrcY)
                    val paint = Paint().apply {
                        color = sampledColor
                        style = Paint.Style.FILL
                        isAntiAlias = true
                    }
                    canvas.drawCircle(point.x, point.y, clonePath.strokeWidth / 2, paint)
                }
            }
        }

        // Draw text overlays
        for (textOverlay in currentState.textOverlays) {
            val paint = Paint().apply {
                color = textOverlay.color.toArgb()
                textSize = textOverlay.fontSize * 3f
                isAntiAlias = true
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(textOverlay.text, textOverlay.position.x, textOverlay.position.y, paint)
        }

        return resultBitmap
    }

    /**
     * Saves the edited image to a user-specified URI.
     */
    fun saveImageToUri(context: Context, uri: Uri, canvasWidth: Int, canvasHeight: Int): Boolean {
        val resultBitmap = createEditedBitmap(canvasWidth, canvasHeight) ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                resultBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun saveImage(context: Context, canvasWidth: Int, canvasHeight: Int): Boolean {
        val bitmap = _imageBitmap.value ?: return false
        val currentState = _state.value

        // Create a working bitmap at the canvas display size
        val resultBitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)

        // Draw the base image scaled to canvas
        val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
        val dstRect = Rect(0, 0, canvasWidth, canvasHeight)
        canvas.drawBitmap(bitmap, srcRect, dstRect, null)

        // Draw paths
        for (drawPath in currentState.drawPaths) {
            val paint = Paint().apply {
                color = drawPath.color.toArgb()
                strokeWidth = drawPath.strokeWidth
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                isAntiAlias = true
            }
            if (drawPath.points.size >= 2) {
                val path = Path()
                path.moveTo(drawPath.points[0].x, drawPath.points[0].y)
                for (i in 1 until drawPath.points.size) {
                    path.lineTo(drawPath.points[i].x, drawPath.points[i].y)
                }
                canvas.drawPath(path, paint)
            }
        }

        // Draw clone paths - sample from the original bitmap
        for ((clonePath, sourceOff) in currentState.clonePaths) {
            if (clonePath.points.isNotEmpty()) {
                for (point in clonePath.points) {
                    val srcX = (point.x + sourceOff.x).toInt()
                        .coerceIn(0, canvasWidth - 1)
                    val srcY = (point.y + sourceOff.y).toInt()
                        .coerceIn(0, canvasHeight - 1)

                    // Sample color from the base image at the source offset position
                    val scaledSrcX = (srcX.toFloat() / canvasWidth * bitmap.width).toInt()
                        .coerceIn(0, bitmap.width - 1)
                    val scaledSrcY = (srcY.toFloat() / canvasHeight * bitmap.height).toInt()
                        .coerceIn(0, bitmap.height - 1)
                    val sampledColor = bitmap.getPixel(scaledSrcX, scaledSrcY)

                    val paint = Paint().apply {
                        color = sampledColor
                        style = Paint.Style.FILL
                        isAntiAlias = true
                    }
                    canvas.drawCircle(point.x, point.y, clonePath.strokeWidth / 2, paint)
                }
            }
        }

        // Draw text overlays
        for (textOverlay in currentState.textOverlays) {
            val paint = Paint().apply {
                color = textOverlay.color.toArgb()
                textSize = textOverlay.fontSize * 3f
                isAntiAlias = true
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(textOverlay.text, textOverlay.position.x, textOverlay.position.y, paint)
        }

        // Save to MediaStore
        return try {
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "PhotoEditor_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PhotoEditor")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

            uri?.let {
                context.contentResolver.openOutputStream(it)?.use { outputStream ->
                    resultBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    context.contentResolver.update(it, contentValues, null, null)
                }
                true
            } ?: false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun reset() {
        _state.value = EditorState()
        _imageUri.value = null
        _imageBitmap.value = null
    }
}
