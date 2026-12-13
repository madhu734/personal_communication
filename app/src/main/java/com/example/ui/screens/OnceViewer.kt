package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.model.ChatMessage
import com.example.model.MessageKind
import com.example.network.PocketBaseApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

@Composable
internal fun OnceViewer(message: ChatMessage, api: PocketBaseApiClient, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var media by remember(message.id) { mutableStateOf<RandomAccessFile?>(null) }
    var failed by remember(message.id) { mutableStateOf(false) }
    LifecycleResumeEffect(message.id) {
        onPauseOrDispose { onDismiss() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        LaunchedEffect(message.id) {
            try {
                val temp = File.createTempFile("once-", ".tmp", context.cacheDir)
                RandomAccessFile(temp, "rw").use { file ->
                    // Unlink before fetching bytes. Closing the descriptor also discards the data on process death.
                    check(temp.delete())
                    api.openOnce(message.id, file)
                    check(file.length() > 0)
                    media = file
                    awaitCancellation()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        Column(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Close", color = Color.White)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val file = media
                when {
                    failed -> Text("This media is unavailable or already opened.", color = Color.White)
                    file == null -> CircularProgressIndicator(color = Color.White)
                    message.kind == MessageKind.VIDEO -> OnceVideo(file, onDismiss) { failed = true }
                    else -> {
                        var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
                        LaunchedEffect(file) {
                            bitmap = try {
                                withContext(Dispatchers.IO) { decodeOncePhoto(file) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            if (bitmap == null) failed = true
                        }
                        bitmap?.let { OncePhoto(it) }
                    }
                }
            }
            Text("View once  ·  Closing removes this media", color = Color.White)
        }
    }
}

// Keep pixels off the ordinary Compose window even if the device strips the
// dialog's secure flag. As with video, secure the surface before attachment.
@Composable
private fun OncePhoto(bitmap: Bitmap) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            SurfaceView(context).apply {
                setSecure(true)
                contentDescription = "View once photo"
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        if (width <= 0 || height <= 0 || !holder.surface.isValid) return
                        val canvas = holder.lockCanvas() ?: return
                        try {
                            canvas.drawColor(android.graphics.Color.BLACK)
                            val scale = minOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
                            val x = (width - bitmap.width * scale) / 2f
                            val y = (height - bitmap.height * scale) / 2f
                            val bounds = RectF(x, y, width - x, height - y)
                            canvas.drawBitmap(bitmap, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
                        } finally {
                            holder.unlockCanvasAndPost(canvas)
                        }
                    }
                })
            }
        }
    )
}

internal fun decodeOncePhoto(file: RandomAccessFile): android.graphics.Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFileDescriptor(file.fd, null, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2560) {
        options.inSampleSize *= 2
    }
    file.seek(0)
    return BitmapFactory.decodeFileDescriptor(file.fd, null, options)
}

@Composable
private fun OnceVideo(file: RandomAccessFile, onDismiss: () -> Unit, onFailure: () -> Unit) {
    var ratio by remember { mutableStateOf(1f) }
    AndroidView(
        modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
        factory = { context ->
            SurfaceView(context).apply {
                setSecure(true)
                holder.addCallback(object : SurfaceHolder.Callback {
                    private var player: MediaPlayer? = null
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        try {
                            val video = MediaPlayer()
                            player = video
                            video.setDisplay(holder)
                            video.setDataSource(file.fd)
                            video.setOnPreparedListener {
                                if (it.videoHeight > 0 && it.videoWidth > 0) ratio = it.videoWidth.toFloat() / it.videoHeight
                                it.start()
                            }
                            video.setOnCompletionListener { onDismiss() }
                            video.setOnErrorListener { _, _, _ -> onFailure(); true }
                            video.prepareAsync()
                        } catch (_: Exception) {
                            onFailure()
                        }
                    }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        player?.release()
                        player = null
                    }
                })
            }
        }
    )
}
