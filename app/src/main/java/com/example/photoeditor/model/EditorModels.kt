package com.example.photoeditor.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

enum class EditorTool {
    DRAW,
    TEXT,
    CROP,
    CLONE,
    NONE
}

data class DrawPath(
    val points: List<Offset>,
    val color: Color,
    val strokeWidth: Float
)

data class TextOverlay(
    val id: Long = System.nanoTime(),
    val text: String,
    val position: Offset,
    val color: Color,
    val fontSize: Float = 24f
)

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

sealed class EditorAction {
    data class AddDrawPath(val path: DrawPath) : EditorAction()
    data class AddText(val textOverlay: TextOverlay) : EditorAction()
    data class ApplyCrop(val cropRect: CropRect) : EditorAction()
    data class AddClonePath(val path: DrawPath, val sourceOffset: Offset) : EditorAction()
}

data class EditorState(
    val drawPaths: List<DrawPath> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val currentTool: EditorTool = EditorTool.NONE,
    val currentColor: Color = Color.Red,
    val currentStrokeWidth: Float = 8f,
    val currentFontSize: Float = 24f,
    val undoStack: List<EditorAction> = emptyList(),
    val redoStack: List<EditorAction> = emptyList(),
    val cloneSourcePoint: Offset? = null,
    val clonePaths: List<Pair<DrawPath, Offset>> = emptyList()
)
