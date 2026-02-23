package com.example.photoeditor.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.photoeditor.model.CropRect
import com.example.photoeditor.model.EditorTool
import com.example.photoeditor.ui.components.*
import com.example.photoeditor.viewmodel.PhotoEditorViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: PhotoEditorViewModel,
    onPickImage: () -> Unit,
    onBack: () -> Unit
) {
    val editorState by viewModel.state.collectAsState()
    val bitmap by viewModel.imageBitmap.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showTextDialog by remember { mutableStateOf(false) }
    var textPosition by remember { mutableStateOf(Offset.Zero) }
    var pendingCrop by remember { mutableStateOf<CropRect?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val toolHint = when (editorState.currentTool) {
        EditorTool.DRAW -> "Draw on the image with your finger"
        EditorTool.TEXT -> "Tap anywhere to place text"
        EditorTool.CROP -> if (pendingCrop != null) "Adjust selection, then tap Apply" else "Drag to select crop area"
        EditorTool.CLONE -> if (editorState.cloneSourcePoint == null) "Tap to pick a source point" else "Paint to clone from the source"
        EditorTool.NONE -> "Select a tool below to start editing"
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Photo Editor",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Contextual tool hint chip bar
            AnimatedVisibility(
                visible = bitmap != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = toolHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Crop confirm button
                        AnimatedVisibility(
                            visible = editorState.currentTool == EditorTool.CROP && pendingCrop != null,
                            enter = scaleIn() + fadeIn(),
                            exit = scaleOut() + fadeOut()
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    pendingCrop?.let { crop ->
                                        viewModel.applyCrop(crop, context)
                                        pendingCrop = null
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Crop applied")
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "Apply crop",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Apply",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Canvas area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                if (bitmap != null) {
                    EditorCanvas(
                        bitmap = bitmap,
                        editorState = editorState,
                        onDrawPath = { path ->
                            viewModel.addDrawPath(path)
                        },
                        onTapForText = { offset ->
                            textPosition = offset
                            showTextDialog = true
                        },
                        onCropUpdate = { crop ->
                            pendingCrop = crop
                        },
                        onCloneSourceSet = { offset ->
                            viewModel.setCloneSource(offset)
                            scope.launch {
                                snackbarHostState.showSnackbar("Clone source set. Now paint to clone.")
                            }
                        },
                        onCloneDraw = { path, sourceOffset ->
                            viewModel.addClonePath(path, sourceOffset)
                        },
                        onSizeChanged = { size ->
                            canvasSize = size
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // M3 empty state
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(80.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "No image loaded",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Pick a photo from your gallery to start editing",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = onPickImage,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Choose Photo",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Animated tool option panels
            AnimatedVisibility(
                visible = editorState.currentTool in listOf(EditorTool.DRAW, EditorTool.TEXT),
                enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
            ) {
                ColorPalette(
                    selectedColor = editorState.currentColor,
                    onColorSelected = { viewModel.setColor(it) }
                )
            }

            AnimatedVisibility(
                visible = editorState.currentTool in listOf(EditorTool.DRAW, EditorTool.CLONE),
                enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
            ) {
                StrokeWidthSelector(
                    currentWidth = editorState.currentStrokeWidth,
                    onWidthChanged = { viewModel.setStrokeWidth(it) }
                )
            }

            // Bottom toolbar
            EditorBottomBar(
                currentTool = editorState.currentTool,
                canUndo = editorState.undoStack.isNotEmpty(),
                canRedo = editorState.redoStack.isNotEmpty(),
                onToolSelected = { tool ->
                    pendingCrop = null
                    viewModel.selectTool(
                        if (editorState.currentTool == tool) EditorTool.NONE else tool
                    )
                },
                onUndo = {
                    viewModel.undo()
                    scope.launch {
                        snackbarHostState.showSnackbar("Undone")
                    }
                },
                onRedo = {
                    viewModel.redo()
                    scope.launch {
                        snackbarHostState.showSnackbar("Redone")
                    }
                },
                onSave = {
                    if (bitmap != null) {
                        val saved = viewModel.saveImage(
                            context,
                            canvasSize.width,
                            canvasSize.height
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (saved) "Saved to Pictures/PhotoEditor"
                                else "Save failed. Check storage permissions."
                            )
                        }
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("No image to save")
                        }
                    }
                },
                onPickImage = onPickImage
            )
        }
    }

    // M3 styled text input dialog
    if (showTextDialog) {
        TextInputDialog(
            onDismiss = { showTextDialog = false },
            onConfirm = { text ->
                viewModel.addTextOverlay(text, textPosition)
                showTextDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar("Text added")
                }
            },
            currentFontSize = editorState.currentFontSize,
            onFontSizeChanged = { viewModel.setFontSize(it) }
        )
    }
}
