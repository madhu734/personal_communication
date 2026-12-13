package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.ChatMessage
import com.example.model.MessageKind
import com.example.network.PocketBaseApiClient
import java.io.File

@Composable
internal fun AttachmentViewer(message: ChatMessage, api: PocketBaseApiClient, onDismiss: () -> Unit, onActions: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var source by remember(attempt) { mutableStateOf("") }
    var failed by remember(attempt) { mutableStateOf(false) }
    LaunchedEffect(message.id, message.attachment, attempt) {
        val local = message.localAttachmentUri
        source = when {
            local.startsWith("content://") -> local
            local.isNotBlank() && File(local).isFile -> Uri.fromFile(File(local)).toString()
            else -> api.buildProtectedFileUrl("messages", message.id, message.attachment, forceRefreshToken = attempt > 0)
        }
        failed = source.isBlank()
    }

    val isVideo = message.kind == MessageKind.VIDEO
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isVideo) "Shared video" else "Shared image") },
        text = {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                when {
                    failed -> Text("Couldn’t open this attachment.")
                    source.isBlank() -> CircularProgressIndicator()
                    isVideo -> key(source, attempt) {
                        AndroidView(
                            modifier = Modifier.fillMaxWidth(),
                            factory = { context ->
                                VideoView(context).apply {
                                    val controls = MediaController(context)
                                    setMediaController(controls)
                                    controls.setAnchorView(this)
                                    setOnErrorListener { _, _, _ -> failed = true; true }
                                    setVideoURI(Uri.parse(source))
                                    start()
                                }
                            },
                            onRelease = { it.stopPlayback() },
                            update = {}
                        )
                    }
                    else -> AsyncImage(
                        model = source,
                        contentDescription = message.text.ifBlank { "Shared image" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        onError = { failed = true }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            if (failed) TextButton(onClick = { attempt++ }) { Text("Retry") }
            else if (!message.id.startsWith("local_")) TextButton(onClick = onActions) { Text("Media options") }
        }
    )
}
