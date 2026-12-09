package com.zivett.app.features.shared

import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.zivett.app.core.media.MediaImport
import kotlinx.coroutines.launch
import java.io.File

/// One picker for photos AND videos: the system Photo Picker (images +
/// videos) and, on phones with a camera, Take photo / Record video into
/// the FileProvider's cache folder. Picked items go through
/// `MediaImport` (bounded JPEGs, exported MP4s) before `onReady`;
/// `preparing` is true while a video exports.
class MediaPickerState internal constructor(
    val pickLibrary: () -> Unit,
    val takePhoto: () -> Unit,
    val recordVideo: () -> Unit,
    /// Phones with a camera: the attach menu offers capture.
    val canCapture: Boolean,
    private val preparingState: androidx.compose.runtime.State<Boolean>,
) {
    val preparing: Boolean get() = preparingState.value
}

@Composable
fun rememberMediaPicker(maxItems: Int, onReady: suspend (MediaImport.Result) -> Unit): MediaPickerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var capture by remember { mutableStateOf<File?>(null) }
    val preparing = remember { mutableStateOf(false) }

    fun prepare(uris: List<Uri>, cleanup: File? = null) {
        if (uris.isEmpty()) return
        scope.launch {
            preparing.value = true
            try {
                onReady(MediaImport.prepare(context, uris))
            } finally {
                preparing.value = false
                cleanup?.delete()
            }
        }
    }

    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems.coerceAtLeast(2))) { uris -> prepare(uris.take(maxItems)) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = capture
        capture = null
        if (saved && file != null) prepare(listOf(uriFor(context, file)), cleanup = file) else file?.delete()
    }
    val video = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { saved ->
        val file = capture
        capture = null
        if (saved && file != null && file.length() > 0) prepare(listOf(uriFor(context, file)), cleanup = file) else file?.delete()
    }

    val phone = LocalConfiguration.current.smallestScreenWidthDp < 600
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    return remember(library, photo, video, phone, hasCamera) {
        MediaPickerState(
            pickLibrary = { library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            takePhoto = {
                val file = MediaImport.captureFile(context, "jpg")
                capture = file
                photo.launch(uriFor(context, file))
            },
            recordVideo = {
                val file = MediaImport.captureFile(context, "mp4")
                capture = file
                video.launch(uriFor(context, file))
            },
            canCapture = phone && hasCamera,
            preparingState = preparing,
        )
    }
}

private fun uriFor(context: android.content.Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.files", file)

/// The attach menu: Photo library, and on phones Take photo / Record video.
@Composable
fun MediaSourceMenu(expanded: Boolean, onDismiss: () -> Unit, picker: MediaPickerState) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Photo library") }, onClick = { onDismiss(); picker.pickLibrary() })
        if (picker.canCapture) {
            DropdownMenuItem(text = { Text("Take photo") }, onClick = { onDismiss(); picker.takePhoto() })
            DropdownMenuItem(text = { Text("Record video") }, onClick = { onDismiss(); picker.recordVideo() })
        }
    }
}
