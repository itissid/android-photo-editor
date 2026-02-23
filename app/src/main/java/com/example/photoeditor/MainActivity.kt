package com.example.photoeditor

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photoeditor.ui.screens.EditorScreen
import com.example.photoeditor.ui.theme.PhotoEditorTheme
import com.example.photoeditor.viewmodel.PhotoEditorViewModel
import java.io.File

class MainActivity : ComponentActivity() {

    private var pendingImageUri by mutableStateOf<Uri?>(null)
    private var pendingSaveCallback: ((Uri?) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val pickMedia = registerForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            uri?.let { selectedUri ->
                try {
                    contentResolver.takePersistableUriPermission(
                        selectedUri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some providers don't support persistable permissions
                }
                pendingImageUri = selectedUri
            }
        }

        val createDocument = registerForActivityResult(
            ActivityResultContracts.CreateDocument("image/png")
        ) { uri ->
            pendingSaveCallback?.invoke(uri)
            pendingSaveCallback = null
        }

        setContent {
            PhotoEditorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: PhotoEditorViewModel = viewModel()

                    val uri = pendingImageUri
                    if (uri != null) {
                        LaunchedEffect(uri) {
                            viewModel.loadImage(uri, this@MainActivity)
                            pendingImageUri = null
                        }
                    }

                    EditorScreen(
                        viewModel = viewModel,
                        onPickImage = {
                            pickMedia.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        onSaveAs = { callback ->
                            pendingSaveCallback = callback
                            createDocument.launch("PhotoEditor_${System.currentTimeMillis()}.png")
                        },
                        onShare = { bitmap ->
                            shareImage(bitmap)
                        },
                        onBack = { finish() }
                    )
                }
            }
        }
    }

    private fun shareImage(bitmap: Bitmap) {
        // Save bitmap to cache directory for sharing
        val cachePath = File(cacheDir, "images")
        cachePath.mkdirs()
        val file = File(cachePath, "shared_image_${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share Image"))
    }
}
