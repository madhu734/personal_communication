package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Expand
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView
import io.livekit.android.renderer.TextureViewRenderer
import livekit.org.webrtc.RendererCommon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.CallCoordinator
import com.example.model.ActiveCallUiState
import com.example.model.AudioEndpointItem
import com.example.model.AudioEndpointType
import com.example.model.CallKind
import com.example.model.CallPhase
import com.example.model.ChatMessage
import com.example.model.VideoQualityPreset
import com.example.repository.AppViewModel
import com.example.ui.theme.CoralHangup
import com.example.ui.theme.DeepForestBg
import com.example.ui.theme.ElevatedPineSurface
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenCallOverlay(
    callState: ActiveCallUiState,
    inCallMessages: List<ChatMessage>,
    viewModel: AppViewModel,
    onRequestEnterOsPip: () -> Unit,
    locked: Boolean = false
) {
    val context = LocalContext.current
    val coordinator = viewModel.callCoordinator
    val activeRoom by coordinator.activeRoomFlow.collectAsStateWithLifecycle()
    val remoteVideo by coordinator.remoteVideoTrack.collectAsStateWithLifecycle()
    val localVideoTrack by coordinator.localVideoTrack.collectAsStateWithLifecycle()
    val appUiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showAudioEndpointSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (callState.isMicEnabled) coordinator.ensureMicrophonePublishedIfPermitted()
            else coordinator.toggleMic()
        }
    }

    LaunchedEffect(callState.phase) {
        if (callState.phase == CallPhase.ANSWERING ||
            callState.phase == CallPhase.CONNECTING ||
            callState.phase == CallPhase.ACTIVE
        ) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                coordinator.ensureMicrophonePublishedIfPermitted()
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) coordinator.toggleCamera()
    }

    var pendingAnswerId by remember { mutableStateOf<String?>(null) }
    val answerPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val id = pendingAnswerId
        pendingAnswerId = null
        if (id != null && id == callState.callId) {
            if (permissions[Manifest.permission.RECORD_AUDIO] == true &&
                (callState.kind != CallKind.VIDEO || permissions[Manifest.permission.CAMERA] == true)) {
                coordinator.answerIncomingCall(id)
            } else {
                android.widget.Toast.makeText(context,
                    if (callState.kind == CallKind.VIDEO) "Allow camera and microphone to answer a video call."
                    else "Allow microphone to answer an audio call.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            coordinator.setScreenSharing(true, result.data)
        }
    }

    if (showAudioEndpointSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioEndpointSheet = false },
            containerColor = ElevatedPineSurface
        ) {
            AudioEndpointPickerSheet(
                currentEndpoint = callState.currentEndpoint,
                availableEndpoints = callState.availableEndpoints,
                onSelectEndpoint = {
                    coordinator.requestAudioEndpointChange(it)
                    showAudioEndpointSheet = false
                }
            )
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = ElevatedPineSurface
        ) {
            VideoQualityPickerSheet(
                currentPreset = callState.videoQuality,
                onSelectPreset = {
                    coordinator.setVideoQualityPreset(it)
                    showQualitySheet = false
                }
            )
        }
    }

    if (callState.showInCallChatSheet && !callState.isFocusMode) {
        ModalBottomSheet(
            onDismissRequest = { coordinator.setShowInCallChatSheet(false) },
            containerColor = ElevatedPineSurface
        ) {
            InCallChatSheetContent(
                conversationId = callState.conversationId,
                peerName = callState.peer.name,
                ownUserId = appUiState.currentUser?.id.orEmpty(),
                messages = inCallMessages,
                draft = callState.inCallChatDraft,
                errorMessage = appUiState.errorMessage,
                canRetryError = appUiState.retryableAction != null,
                onRetryError = { viewModel.retryLastFailedAction() },
                onDismissError = { viewModel.clearBannerAndError() },
                onDraftChanged = { coordinator.updateInCallChatDraft(it) },
                onSend = {
                    if (callState.inCallChatDraft.isNotBlank() && callState.conversationId.isNotBlank()) {
                        viewModel.sendOrEditTextMessage(
                            conversationId = callState.conversationId,
                            text = callState.inCallChatDraft,
                            inCall = true
                        )
                        coordinator.updateInCallChatDraft("")
                    }
                },
                batchViewModel = viewModel,
                onDeleteForMe = { viewModel.deleteMessageForMe(it) },
                onDeleteForEveryone = { viewModel.deleteMessageForEveryone(it) }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepForestBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (callState.phase == CallPhase.ACTIVE &&
                    (callState.kind == CallKind.VIDEO || callState.isCameraEnabled)
                ) {
                    coordinator.toggleFocusMode()
                }
            }
            .testTag("full_screen_call_overlay")
    ) {
        RemoteCallMediaSurface(
            callState = callState,
            viewModel = viewModel
        )

        if (remoteVideo != null && !callState.isFocusMode) {
            Box(Modifier.fillMaxWidth().height(148.dp).background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
            ))
        }

        AnimatedVisibility(
            visible = callState.isCameraEnabled && !callState.isFocusMode && !callState.isInPipMode,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 76.dp, end = 16.dp)
        ) {
            LocalCameraPreviewCard(
                room = activeRoom,
                localVideoTrack = localVideoTrack,
                isFrontCamera = callState.isFrontCamera,
                onFlipCamera = { coordinator.switchCameraFacing() }
            )
        }

        AnimatedVisibility(
            visible = !callState.isFocusMode,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (!locked) IconButton(
                        onClick = { coordinator.setMinimizedInApp(true) },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("minimize_call_in_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize Call",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                remoteVideo != null -> callState.peer.name.ifBlank { "Video call" }
                                callState.isCameraEnabled -> "Video call"
                                callState.kind == CallKind.VIDEO && callState.phase != CallPhase.ACTIVE -> "Video call"
                                else -> "Audio call"
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = when (callState.phase) {
                                CallPhase.ACTIVE -> when {
                                    callState.statusBannerText.contains("unavailable", true) ||
                                        callState.statusBannerText.startsWith("Unable") -> callState.statusBannerText
                                    else -> formatCallDuration(callState.connectedElapsedSeconds)
                                }
                                CallPhase.INCOMING_RINGING -> "Incoming"
                                CallPhase.OUTGOING_RINGING -> "Calling"
                                CallPhase.RECONNECTING -> "Reconnecting…"
                                CallPhase.ENDED -> "Ended"
                                else -> "Connecting…"
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = Color(0xFFA7F3D0)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!locked && callState.phase == CallPhase.ACTIVE &&
                        (callState.kind == CallKind.VIDEO || callState.isCameraEnabled)
                    ) {
                        IconButton(
                            onClick = onRequestEnterOsPip,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .testTag("enter_os_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                tint = Color.White
                            )
                        }
                    }

                    if (!locked && callState.phase == CallPhase.ACTIVE) IconButton(
                        onClick = { showQualitySheet = true },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("video_quality_picker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.HighQuality,
                            contentDescription = "Video Quality",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !callState.isFocusMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            if (callState.phase == CallPhase.INCOMING_RINGING && !callState.isOutgoing) {
                IncomingCallAnswerDock(
                    isVideoCall = callState.kind == CallKind.VIDEO,
                    onAnswer = {
                        val required = if (callState.kind == CallKind.VIDEO)
                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                        else arrayOf(Manifest.permission.RECORD_AUDIO)
                        if (required.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
                            coordinator.answerIncomingCall(callState.callId)
                        } else {
                            pendingAnswerId = callState.callId
                            answerPermissionsLauncher.launch(required)
                        }
                    },
                    onDecline = { coordinator.declineOrHangUpCall() }
                )
            } else if (callState.phase != CallPhase.ENDED) {
                ActiveCallControlDock(
                    callState = callState,
                    onToggleMic = {
                        val hasMicPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasMicPerm) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            coordinator.toggleMic()
                        }
                    },
                    onToggleCamera = {
                        val hasCamPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCamPerm || callState.isCameraEnabled) {
                            coordinator.toggleCamera()
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onOpenAudioPicker = {
                        coordinator.refreshAvailableAudioEndpoints()
                        showAudioEndpointSheet = true
                    },
                    onToggleSecure = { coordinator.toggleSecureMode() },
                    onToggleScreenShare = {
                        if (callState.isScreenSharing) {
                            coordinator.setScreenSharing(false)
                        } else {
                            try {
                                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                                    as MediaProjectionManager
                                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                            } catch (_: Exception) {
                                coordinator.setScreenSharing(true)
                            }
                        }
                    },
                    locked = locked,
                    onOpenInCallChat = { coordinator.setShowInCallChatSheet(true) },
                    onHangUp = { coordinator.declineOrHangUpCall() }
                )
            }
        }
    }
}

@Composable
private fun RemoteCallMediaSurface(
    callState: ActiveCallUiState,
    viewModel: AppViewModel
) {
    val coordinator = viewModel.callCoordinator
    val remoteTrack by coordinator.remoteVideoTrack.collectAsStateWithLifecycle()
    val room by coordinator.activeRoomFlow.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF16473F), Color(0xFF081718)),
                    center = Offset(size.width * 0.5f, size.height * 0.4f),
                    radius = size.maxDimension * 0.75f
                )
            )
        }

        val currentRemoteTrack = remoteTrack
        val currentRoom = room
        if (currentRemoteTrack != null && currentRoom != null) {
            LiveKitVideoRendererView(
                room = currentRoom,
                videoTrack = currentRemoteTrack,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ProtectedAvatarImage(
                    apiClient = viewModel.apiClient,
                    userId = callState.peer.id,
                    avatarFile = callState.peer.avatar,
                    fallbackName = callState.peer.name.ifBlank { "Contact" },
                    sizeDp = 124
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = callState.peer.name.ifBlank { "Contact" },
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(horizontal = 24.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        callState.isScreenSharing -> "Screen sharing active"
                        callState.phase == CallPhase.ACTIVE && callState.isFocusMode ->
                            "Tap anywhere to restore controls"
                        callState.phase == CallPhase.ACTIVE && callState.statusBannerText != "Connected" -> callState.statusBannerText
                        callState.phase == CallPhase.ACTIVE ->
                            "Connected • ${callState.currentEndpoint.name}"
                        else -> callState.statusBannerText
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFA7F3D0)
                )
            }
        }
    }
}

@Composable
private fun LiveKitVideoRendererView(
    room: Room,
    videoTrack: VideoTrack,
    modifier: Modifier = Modifier,
    mirror: Boolean = false
) {
    val context = LocalContext.current
    val renderer = remember(room, videoTrack) {
        TextureViewRenderer(context).apply {
            room.initVideoRenderer(this)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        }
    }
    DisposableEffect(renderer, videoTrack) {
        videoTrack.addRenderer(renderer)
        onDispose {
            videoTrack.removeRenderer(renderer)
            renderer.release()
        }
    }
    AndroidView(
        factory = { renderer },
        modifier = modifier,
        update = { it.setMirror(mirror) }
    )
}

@Composable
private fun LocalCameraPreviewCard(
    room: Room?,
    localVideoTrack: VideoTrack?,
    isFrontCamera: Boolean,
    onFlipCamera: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ElevatedPineSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier
            .size(width = 110.dp, height = 154.dp)
            .testTag("local_camera_preview_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (localVideoTrack != null && room != null) {
                LiveKitVideoRendererView(
                    room = room,
                    videoTrack = localVideoTrack,
                    mirror = isFrontCamera,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ElevatedPineSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = Color(0xFFA7F3D0),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isFrontCamera) "Front" else "Rear",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA7F3D0)
                        )
                    }
                }
            }

            IconButton(
                onClick = onFlipCamera,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(
                    imageVector = Icons.Default.Cameraswitch,
                    contentDescription = "Switch Front/Rear Camera",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun IncomingCallAnswerDock(
    isVideoCall: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceAround) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RoundCallControlButton(Icons.Default.CallEnd, "Decline Call", Color(0xFFE63F50), Color.White,
                onDecline, "incoming_call_decline_btn", 68)
            Spacer(Modifier.height(10.dp))
            Text("Decline", color = Color.White, style = MaterialTheme.typography.titleSmall)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RoundCallControlButton(
                if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                if (isVideoCall) "Answer Video" else "Answer Audio",
                Color(0xFF22CF83), Color(0xFF062D23), onAnswer,
                if (isVideoCall) "incoming_call_answer_video_btn" else "incoming_call_answer_audio_btn", 68
            )
            Spacer(Modifier.height(10.dp))
            Text(if (isVideoCall) "Answer video" else "Answer audio",
                color = Color.White, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun ActiveCallControlDock(
    callState: ActiveCallUiState,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleSecure: () -> Unit,
    onOpenInCallChat: () -> Unit,
    onHangUp: () -> Unit,
    locked: Boolean = false
) {
    var expanded by remember(callState.callId) { mutableStateOf(false) }
    val dark = Color(0xFF192627)
    val normal = Color(0xFF354242)
    val speaker = callState.currentEndpoint.type == AudioEndpointType.SPEAKER
    val mic = callState.isMicEnabled
    val camera = callState.isCameraEnabled
    val secure = callState.secureBy.isNotBlank()
    val sharing = callState.isScreenSharing
    Surface(color = dark.copy(alpha = 0.97f), shape = RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
            AnimatedVisibility(visible = expanded && !locked) {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        RoundCallControlButton(Icons.AutoMirrored.Filled.Chat, "Open In-Call Chat", normal, Color.White,
                            { expanded = false; onOpenInCallChat() }, "call_open_chat_btn")
                        Text("Chat", Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        RoundCallControlButton(
                            if (sharing) Icons.AutoMirrored.Filled.StopScreenShare else Icons.AutoMirrored.Filled.ScreenShare,
                            if (sharing) "Stop Screen Share" else "Share Screen", if (sharing) Color.White else normal,
                            if (sharing) dark else Color.White, { expanded = false; onToggleScreenShare() }, "call_screen_share_btn")
                        Text(if (sharing) "Stop sharing" else "Share screen", Modifier.padding(top = 5.dp),
                            style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        RoundCallControlButton(if (secure) Icons.Default.Lock else Icons.Default.LockOpen,
                            if (secure) "Secure mode on" else "Secure mode off", if (secure) Color.White else normal,
                            if (secure) dark else Color.White, onToggleSecure, "call_secure_mode_btn")
                        Text(if (secure) "Secure on" else "Secure off", Modifier.padding(top = 5.dp),
                            style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val size = if (maxWidth >= 304.dp) 54 else if (maxWidth >= 240.dp) 48 else (maxWidth.value / 5).toInt()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    RoundCallControlButton(
                        when (callState.currentEndpoint.type) {
                            AudioEndpointType.BLUETOOTH -> Icons.Default.BluetoothAudio
                            AudioEndpointType.WIRED_HEADSET -> Icons.Default.Headset
                            AudioEndpointType.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                            AudioEndpointType.EARPIECE -> Icons.Default.PhoneInTalk
                        }, "Select Audio Output (${callState.currentEndpoint.name})",
                        if (speaker) Color.White else normal, if (speaker) dark else Color.White,
                        onOpenAudioPicker, "call_audio_route_picker_btn", size)
                    RoundCallControlButton(if (camera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        if (camera) "Turn Off Camera" else "Turn On Camera",
                        if (camera) normal else Color.White, if (camera) Color.White else dark,
                        onToggleCamera, "call_toggle_camera_btn", size)
                    RoundCallControlButton(if (mic) Icons.Default.Mic else Icons.Default.MicOff,
                        if (mic) "Mute Microphone" else "Unmute Microphone",
                        if (mic) normal else Color.White, if (mic) Color.White else dark,
                        onToggleMic, "call_toggle_mic_btn", size)
                    if (!locked) RoundCallControlButton(if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.MoreHoriz,
                        if (expanded) "Hide options" else "More options",
                        if (expanded || sharing) Color.White else normal, if (expanded || sharing) dark else Color.White,
                        { expanded = !expanded }, "call_more_btn", size)
                    RoundCallControlButton(Icons.Default.CallEnd, "Hang Up Call", Color(0xFFE63F50), Color.White,
                        onHangUp, "call_hang_up_btn", size)
                }
            }
        }
    }
}

@Composable
private fun RoundCallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    backgroundColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    sizeDp: Int = 48
) {
    Surface(
        shape = CircleShape,
        color = backgroundColor,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size((sizeDp * 0.46f).dp)
            )
        }
    }
}

@Composable
fun InAppMinimizedCallCard(
    callState: ActiveCallUiState,
    coordinator: CallCoordinator,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = DeepForestBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("in_app_minimized_call_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { coordinator.setMinimizedInApp(false) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = callState.peer.name.ifBlank { "Ongoing Call" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (callState.phase == CallPhase.ACTIVE) formatCallDuration(callState.connectedElapsedSeconds) else callState.statusBannerText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = Color(0xFFA7F3D0)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (callState.phase != CallPhase.INCOMING_RINGING) {
                    RoundCallControlButton(
                        icon = if (callState.isMicEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = if (callState.isMicEnabled) "Mute Mic" else "Unmute Mic",
                        backgroundColor = if (callState.isMicEnabled) Color.White.copy(alpha = 0.16f)
                        else Color.White,
                        iconTint = if (callState.isMicEnabled) Color.White else DeepForestBg,
                        onClick = { coordinator.toggleMic() },
                        testTag = "mini_call_mic_btn",
                        sizeDp = 42
                    )

                    RoundCallControlButton(
                        icon = if (callState.isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = if (callState.isCameraEnabled) "Turn Off Camera" else "Turn On Camera",
                        backgroundColor = if (callState.isCameraEnabled) EmeraldPrimaryDark
                        else Color.White.copy(alpha = 0.16f),
                        iconTint = if (callState.isCameraEnabled) Color(0xFF042F2E) else Color.White,
                        onClick = { coordinator.toggleCamera() },
                        testTag = "mini_call_camera_btn",
                        sizeDp = 42
                    )
                }

                RoundCallControlButton(
                    icon = Icons.Default.Expand,
                    contentDescription = "Expand Call",
                    backgroundColor = Color.White.copy(alpha = 0.16f),
                    iconTint = Color.White,
                    onClick = { coordinator.setMinimizedInApp(false) },
                    testTag = "mini_call_expand_btn",
                    sizeDp = 42
                )

                RoundCallControlButton(
                    icon = Icons.Default.CallEnd,
                    contentDescription = "Hang Up Call",
                    backgroundColor = CoralHangup,
                    iconTint = Color.White,
                    onClick = { coordinator.declineOrHangUpCall() },
                    testTag = "mini_call_hangup_btn",
                    sizeDp = 42
                )
            }
        }
    }
}

@Composable
fun OsPipCallSurface(
    callState: ActiveCallUiState,
    viewModel: AppViewModel
) {
    Box(modifier = Modifier.fillMaxSize().testTag("os_pip_call_surface")) {
        RemoteCallMediaSurface(callState, viewModel)
    }
}

@Composable
private fun AudioEndpointPickerSheet(
    currentEndpoint: AudioEndpointItem,
    availableEndpoints: List<AudioEndpointItem>,
    onSelectEndpoint: (AudioEndpointItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Audio Output",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        availableEndpoints.forEach { endpoint ->
            val selected = endpoint.id == currentEndpoint.id
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) EmeraldPrimaryDark.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectEndpoint(endpoint) }
                    .testTag("audio_endpoint_${endpoint.type.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (endpoint.type) {
                                AudioEndpointType.BLUETOOTH -> Icons.Default.BluetoothAudio
                                AudioEndpointType.WIRED_HEADSET -> Icons.Default.Headset
                                AudioEndpointType.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                                AudioEndpointType.EARPIECE -> Icons.Default.PhoneInTalk
                            },
                            contentDescription = null,
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = endpoint.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected route",
                            tint = EmeraldPrimaryDark
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun VideoQualityPickerSheet(
    currentPreset: VideoQualityPreset,
    onSelectPreset: (VideoQualityPreset) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Video Quality",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        VideoQualityPreset.entries.forEach { preset ->
            val selected = preset == currentPreset
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) EmeraldPrimaryDark.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPreset(preset) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected quality",
                            tint = EmeraldPrimaryDark
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun InCallChatSheetContent(
    conversationId: String,
    peerName: String,
    ownUserId: String,
    messages: List<ChatMessage>,
    draft: String,
    errorMessage: String? = null,
    canRetryError: Boolean = false,
    onRetryError: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onDraftChanged: (String) -> Unit,
    onSend: () -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit = {},
    onDeleteForEveryone: (ChatMessage) -> Unit = {},
    batchViewModel: AppViewModel? = null
) {
    val haptic = LocalHapticFeedback.current
    var expandedMenuMessageKey by remember { mutableStateOf<String?>(null) }
    val selection = remember(conversationId, ownUserId) { MessageSelection() }
    val picked = messages.filter { it.id in selection.ids }
    val selecting = batchViewModel != null && (picked.isNotEmpty() || selection.busy)
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (!selecting && messages.isNotEmpty()) list.scrollToItem(minOf(14, messages.lastIndex))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(380.dp)
            .padding(16.dp)
    ) {
        if (selecting && batchViewModel != null) {
            MessageSelectionBar(selection, picked, batchViewModel.uiState.value.chats,
                conversationId, ownUserId, onReply = null,
                submit = { tasks, progress, finished ->
                    batchViewModel.applyMessageBatch(conversationId, tasks, progress, finished)
                })
        } else Text(
            text = "In-Call Chat with $peerName",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CoralHangup,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("in_call_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    if (canRetryError) {
                        TextButton(
                            onClick = onRetryError,
                            modifier = Modifier.testTag("in_call_retry_button")
                        ) {
                            Text("Retry", color = Color.White)
                        }
                    }
                    IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss error",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(messages.takeLast(15), key = { it.id.ifBlank { it.clientMessageId } }) { msg ->
                val msgKey = msg.id.ifBlank { msg.clientMessageId }
                val isSaved = msg.id.isNotBlank() && !msg.id.startsWith("local_")
                val isOwn = msg.sender == ownUserId
                val repliedMsg = msg.replyTo.takeIf { it.isNotBlank() }?.let { rId ->
                    messages.firstOrNull { it.id == rId }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("in_call_message_${msg.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (msg.id in selection.ids) Color(0xFF19614E)
                        else if (msg.isDeleted) Color.White.copy(alpha = 0.06f)
                        else Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                enabled = isSaved,
                                onClick = {
                                    if (selecting) selection.toggle(msg) else if (isSaved) expandedMenuMessageKey = msgKey
                                },
                                onLongClick = {
                                    if (isSaved) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (batchViewModel != null) selection.toggle(msg) else expandedMenuMessageKey = msgKey
                                    }
                                }
                            )
                            .then(
                                if (msg.isDeleted) {
                                    Modifier.testTag("in_call_deleted_placeholder_${msg.id}")
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (!msg.isDeleted && repliedMsg != null) {
                                val replyPreview = if (repliedMsg.isDeleted) {
                                    "This message was deleted."
                                } else {
                                    repliedMsg.text.ifBlank { "[${repliedMsg.kind.wireName}]" }
                                }
                                Text(
                                    text = "↳ $replyPreview",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontStyle = if (repliedMsg.isDeleted) FontStyle.Italic else FontStyle.Normal,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (msg.isDeleted) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.65f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "This message was deleted.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontStyle = FontStyle.Italic,
                                            color = Color.White.copy(alpha = 0.75f)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = msg.text.ifBlank { "[${msg.kind.wireName}]" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (msg.id in selection.ids) Icon(Icons.Default.Check, "Selected", tint = Color.White)
                                else if (isOwn) {
                                    MessageTickIndicator(deliveryState = msg.deliveryState)
                                }
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = expandedMenuMessageKey == msgKey,
                        onDismissRequest = { expandedMenuMessageKey = null }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Delete for me") },
                            leadingIcon = {
                                Icon(Icons.Default.VisibilityOff, contentDescription = null)
                            },
                            onClick = {
                                expandedMenuMessageKey = null
                                onDeleteForMe(msg)
                            },
                            modifier = Modifier.testTag("in_call_delete_for_me_${msg.id}")
                        )
                        if (isOwn && !msg.isDeleted) {
                            DropdownMenuItem(
                                text = { Text("Delete for everyone") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = CoralHangup
                                    )
                                },
                                onClick = {
                                    expandedMenuMessageKey = null
                                    onDeleteForEveryone(msg)
                                },
                                modifier = Modifier.testTag("in_call_delete_for_everyone_${msg.id}")
                            )
                        }
                    }
                }
            }
        }

        if (!selecting) Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChanged,
                placeholder = { Text("Message…") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("in_call_chat_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onSend,
                enabled = draft.isNotBlank() && conversationId.isNotBlank(),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(EmeraldPrimaryDark)
                    .testTag("in_call_chat_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send In-Call Message",
                    tint = Color(0xFF042F2E)
                )
            }
        }
    }
}

fun formatCallDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
