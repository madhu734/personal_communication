package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.rememberCoroutineScope
import com.example.repository.canSelect
import com.example.model.parsePocketBaseInstantMillis
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.model.CallKind
import com.example.model.ChatMessage
import com.example.model.ChatSummary
import com.example.model.MessageDeliveryState
import com.example.model.MessageKind
import com.example.model.MessageReaction
import com.example.model.MuteDurationOption
import com.example.model.PeerSummary
import com.example.model.WatermarkCursorUtils
import com.example.network.PocketBaseApiClient
import com.example.repository.AppUiState
import com.example.repository.AppViewModel
import com.example.ui.theme.CoralHangup
import com.example.ui.theme.OnlineGreen
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    uiState: AppUiState,
    viewModel: AppViewModel,
    showBackButton: Boolean = true
) {
    BackHandler(enabled = showBackButton) {
        viewModel.openConversation(null)
    }

    val context = LocalContext.current
    val chat = uiState.chats.firstOrNull { it.id == conversationId }
        ?: ChatSummary(id = conversationId, peer = PeerSummary("", "Contact"))
    val messages = uiState.messagesByConversation[conversationId].orEmpty()
    val reactions = uiState.reactionsByConversation[conversationId].orEmpty()
    val ownUserId = uiState.currentUser?.id.orEmpty()

    val selection = remember(conversationId, ownUserId) { MessageSelection() }
    val chosen = remember(messages, selection.ids) { messages.filter { it.id in selection.ids } }
    val selecting = chosen.isNotEmpty() || selection.busy
    val byId = remember(messages) { messages.associateBy { it.id } }
    val reactionsById = remember(reactions) { reactions.groupBy { it.message } }
    val scope = rememberCoroutineScope()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(selecting) {
        if (selecting) {
            keyboard?.hide()
            focus.clearFocus()
        }
    }
    LaunchedEffect(messages) {
        if (!selection.busy) selection.ids = selection.ids.intersect(byId.keys)
    }
    var composerText by rememberSaveable(conversationId) { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var selectedMessageKeyForActions by remember { mutableStateOf<String?>(null) }
    var customEmojiTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var customEmojiInput by rememberSaveable { mutableStateOf("") }

    var showDeleteChat by rememberSaveable(conversationId) { mutableStateOf(false) }
    var alsoDeleteForPeer by rememberSaveable(conversationId) { mutableStateOf(false) }
    if (showDeleteChat) {
        AlertDialog(
            onDismissRequest = { showDeleteChat = false },
            title = { Text("Delete conversation?") },
            text = {
                Column {
                    Text("Remove your messages, media and call history with ${chat.peer.name}.")
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.toggleable(value = alsoDeleteForPeer, role = Role.Checkbox,
                            onValueChange = { alsoDeleteForPeer = it })) {
                        Checkbox(checked = alsoDeleteForPeer, onCheckedChange = null)
                        Text("Also delete for ${chat.peer.name}", modifier = Modifier.padding(12.dp))
                    }
                    Text(if (alsoDeleteForPeer) "This permanently deletes the conversation for both people."
                         else "The other person will keep their history.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteChat = false
                    viewModel.deleteConversation(conversationId, alsoDeleteForPeer)
                }) { Text(if (alsoDeleteForPeer) "Delete for both" else "Delete for me", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteChat = false }) { Text("Cancel") } }
        )
    }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.editingMessage) {
        val editing = uiState.editingMessage
        if (editing != null && editing.conversation == conversationId) {
            composerText = editing.text
        }
    }

    var previousLastKey by remember(conversationId) { mutableStateOf<String?>(null) }
    val lastMessage = messages.lastOrNull()
    val lastKey = lastMessage?.let { it.id.ifBlank { it.clientMessageId } }
    LaunchedEffect(conversationId, lastKey, chat.peerTyping) {
        if (lastMessage == null) return@LaunchedEffect
        val firstLoad = previousLastKey == null
        val wasAtEnd = listState.layoutInfo.visibleItemsInfo.any { it.key == previousLastKey }
        val ownNewMessage = lastMessage.sender == ownUserId && lastKey != previousLastKey
        previousLastKey = lastKey
        val lastIndex = messages.lastIndex + (if (messages.size >= 30) 1 else 0) +
            (if (chat.peerTyping) 1 else 0)
        if (firstLoad) listState.scrollToItem(lastIndex)
        else if (!selecting && (wasAtEnd || ownNewMessage)) listState.animateScrollToItem(lastIndex)
    }

    var pickedUri by rememberSaveable(conversationId) { mutableStateOf<String?>(null) }
    var once by rememberSaveable(conversationId) { mutableStateOf(false) }
    var savingId by rememberSaveable(conversationId) { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val message = messages.firstOrNull { it.id == savingId && !it.isDeleted && !it.viewOnce }
        savingId = null
        if (message != null && result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.data?.let { viewModel.saveMedia(message, it) }
        }
    }
    pickedUri?.let { value ->
        val uri = Uri.parse(value)
        val video = remember(uri) { context.contentResolver.getType(uri)?.startsWith("video/") == true }
        AlertDialog(
            onDismissRequest = { pickedUri = null },
            title = { Text("Send to ${chat.peer.name}") },
            text = {
                Column {
                    if (video) Text("Selected video")
                    else AsyncImage(model = uri, contentDescription = "Selected photo",
                        modifier = Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().toggleable(once, role = Role.Checkbox) { once = it }
                    ) {
                        Checkbox(checked = once, onCheckedChange = null)
                        Text("View once", modifier = Modifier.padding(12.dp))
                    }
                    if (once) {
                        Text("They get one opening, even if the download stops. Browsers and modified Android devices may allow screenshots.")
                        if (composerText.isNotBlank()) Text("Your caption will stay in the composer.")
                    } else if (composerText.isNotBlank()) Text(composerText, maxLines = 3)
                }
            },
            dismissButton = { TextButton(onClick = { pickedUri = null }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    pickedUri = null
                    viewModel.sendMediaAttachment(conversationId, uri, composerText, once)
                    if (!once) composerText = ""
                }) { Text(if (once) "Send once" else "Send") }
            }
        )
    }
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedUri = uri.toString()
            once = false
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceNoteRecording()
    }

    var pendingCallKind by remember { mutableStateOf<CallKind?>(null) }
    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val kindToStart = pendingCallKind
        pendingCallKind = null
        if (kindToStart != null && permissions[Manifest.permission.RECORD_AUDIO] == true &&
            (kindToStart == CallKind.AUDIO || permissions[Manifest.permission.CAMERA] == true)
        ) {
            viewModel.callCoordinator.startOutgoingCall(
                conversationId = conversationId,
                peer = chat.peer,
                kind = kindToStart
            )
        }
    }

    val activeActionTarget = selectedMessageKeyForActions?.let { key ->
        messages.firstOrNull { (it.id.ifBlank { it.clientMessageId }) == key }
    }
    if (selectedMessageKeyForActions != null && activeActionTarget == null) {
        selectedMessageKeyForActions = null
    }

    if (activeActionTarget != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedMessageKeyForActions = null }
        ) {
            MessageActionAndReactionSheet(
                message = activeActionTarget,
                isOwnMessage = activeActionTarget.sender == ownUserId,
                onSelectReaction = { emoji ->
                    viewModel.toggleOrSetReaction(conversationId, activeActionTarget.id, emoji)
                    selectedMessageKeyForActions = null
                },
                onOpenCustomEmoji = {
                    customEmojiTargetMessage = activeActionTarget
                    selectedMessageKeyForActions = null
                },
                onReply = {
                    viewModel.setReplyTarget(activeActionTarget)
                    selectedMessageKeyForActions = null
                },
                onEdit = {
                    viewModel.setEditingMessage(activeActionTarget)
                    selectedMessageKeyForActions = null
                },
                onSave = {
                    selectedMessageKeyForActions = null
                    savingId = activeActionTarget.id
                    val name = activeActionTarget.attachment
                    val mime = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(name.substringAfterLast('.').lowercase())
                    val intent = android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        type = mime ?: if (activeActionTarget.kind == MessageKind.VIDEO) "video/*" else "image/*"
                        putExtra(android.content.Intent.EXTRA_TITLE, name)
                    }
                    try {
                        saveLauncher.launch(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        savingId = null
                        android.widget.Toast.makeText(context, "No file picker available.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onForward = {
                    selectedMessageKeyForActions = null
                    selection.ids = setOf(activeActionTarget.id)
                    selection.dialog = "forward"
                },
                onDeleteForMe = {
                    viewModel.deleteMessageForMe(activeActionTarget)
                    selectedMessageKeyForActions = null
                },
                onDeleteForEveryone = {
                    viewModel.deleteMessageForEveryone(activeActionTarget)
                    selectedMessageKeyForActions = null
                }
            )
        }
    }

    if (customEmojiTargetMessage != null) {
        val target = customEmojiTargetMessage!!
        AlertDialog(
            onDismissRequest = { customEmojiTargetMessage = null },
            title = { Text("Custom Emoji Reaction") },
            text = {
                OutlinedTextField(
                    value = customEmojiInput,
                    onValueChange = { customEmojiInput = it.take(8) },
                    label = { Text("Type any emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customEmojiInput.isNotBlank()) {
                            viewModel.toggleOrSetReaction(
                                conversationId,
                                target.id,
                                customEmojiInput.trim()
                            )
                        }
                        customEmojiInput = ""
                        customEmojiTargetMessage = null
                    }
                ) {
                    Text("React")
                }
            },
            dismissButton = {
                TextButton(onClick = { customEmojiTargetMessage = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .navigationBarsPadding()
    ) {
        if (selecting) {
            MessageSelectionBar(selection, chosen, uiState.chats, conversationId, ownUserId,
                onReply = { viewModel.setReplyTarget(it) },
                submit = { tasks, progress, finished ->
                    viewModel.applyMessageBatch(conversationId, tasks, progress, finished)
                })
        } else TopAppBar(
            windowInsets = WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            navigationIcon = {
                if (showBackButton) {
                    IconButton(
                        onClick = { viewModel.openConversation(null) },
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProtectedAvatarImage(
                        apiClient = viewModel.apiClient,
                        userId = chat.peer.id,
                        avatarFile = chat.peer.avatar,
                        fallbackName = chat.peer.name,
                        sizeDp = 40
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = chat.peer.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (chat.isMuted) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.NotificationsOff,
                                    contentDescription = "Muted",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        val statusLine = when {
                            chat.peerTyping -> "typing…"
                            chat.peerOnline -> "Online"
                            chat.isMuted -> "Notifications muted"
                            else -> ""
                        }
                        if (statusLine.isNotEmpty()) {
                            Text(
                                text = statusLine,
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = if (chat.peerTyping) FontStyle.Italic else FontStyle.Normal,
                                color = if (chat.peerTyping || chat.peerOnline) OnlineGreen
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio) {
                            viewModel.callCoordinator.startOutgoingCall(
                                conversationId = conversationId,
                                peer = chat.peer,
                                kind = CallKind.AUDIO
                            )
                        } else {
                            pendingCallKind = CallKind.AUDIO
                            callPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        }
                    },
                    modifier = Modifier.testTag("start_audio_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Audio Call",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio && hasCam) {
                            viewModel.callCoordinator.startOutgoingCall(
                                conversationId = conversationId,
                                peer = chat.peer,
                                kind = CallKind.VIDEO
                            )
                        } else {
                            pendingCallKind = CallKind.VIDEO
                            callPermissionsLauncher.launch(
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            )
                        }
                    },
                    modifier = Modifier.testTag("start_video_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = "Video Call",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("chat_overflow_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Chat Options"
                        )
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Delete conversation", color = MaterialTheme.colorScheme.error) },
                            onClick = { showOverflowMenu = false; alsoDeleteForPeer = false; showDeleteChat = true }
                        )
                        if (chat.isMuted) {
                            DropdownMenuItem(
                                text = { Text("Unmute Notifications") },
                                onClick = {
                                    viewModel.unmuteConversation(conversationId)
                                    showOverflowMenu = false
                                },
                                modifier = Modifier.testTag("menu_unmute_chat")
                            )
                        }
                        MuteDurationOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text("Mute: ${option.displayLabel}") },
                                onClick = {
                                    viewModel.muteConversation(conversationId, option)
                                    showOverflowMenu = false
                                },
                                modifier = Modifier.testTag("menu_mute_${option.key}")
                            )
                        }
                    }
                }
            }
        )

        if (conversationId in uiState.unavailableConversations) {
            TextButton(onClick = { viewModel.refreshConversationData(conversationId) }) {
                Text("Couldn’t refresh messages · Retry")
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxSize().testTag("chat_messages_list")
        ) {
            if (messages.size >= 30) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(onClick = { viewModel.loadOlderMessages(conversationId) }) {
                            Text("Load earlier messages")
                        }
                    }
                }
            }

            itemsIndexed(messages, key = { _, m -> m.id.ifBlank { m.clientMessageId } }) { index, msg ->
                val day = remember(msg.created) { chatDay(msg.created) }
                val previous = messages.getOrNull(index - 1)
                val dayChanged = day != null && (previous == null || chatDay(previous.created) != day)
                if (dayChanged) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                            Text(dayLabel(day!!), Modifier.padding(vertical = 5.dp, horizontal = 13.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                val isOwn = msg.sender == ownUserId
                val msgReactions = reactionsById[msg.id].orEmpty()
                val repliedMsg = msg.replyTo.takeIf { it.isNotBlank() }?.let { replyId ->
                    byId[replyId]
                }

                val picked = msg.id in selection.ids
                val allowReply = !selecting && msg.canSelect() && !msg.viewOnce && !msg.isDeleted
                var drag by remember(msg.id) { mutableStateOf(0f) }
                val threshold = with(LocalDensity.current) { 56.dp.toPx() }
                val haptics = LocalHapticFeedback.current
                val offset by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (allowReply) drag else 0f, label = "replyOffset"
                )
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(
                    if (picked) MaterialTheme.colorScheme.primary.copy(alpha = 0.17f)
                    else androidx.compose.ui.graphics.Color.Transparent
                ).padding(top = if (!dayChanged && previous?.sender != msg.sender) 6.dp else 0.dp)) {
                if (offset > 2f) Icon(Icons.AutoMirrored.Filled.Reply, null,
                    Modifier.align(Alignment.CenterStart).padding(start = 6.dp)
                        .graphicsLayer { alpha = (offset / threshold).coerceIn(0f, 1f) },
                    tint = MaterialTheme.colorScheme.primary)
                Box(Modifier.padding(start = if (selecting) 34.dp else 0.dp)
                    .graphicsLayer { translationX = offset }
                    .pointerInput(msg, allowReply, threshold) {
                        if (!allowReply) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragCancel = { drag = 0f },
                            onDragEnd = {
                                if (drag >= threshold) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setReplyTarget(msg)
                                }
                                drag = 0f
                            }
                        ) { change, delta ->
                            change.consume()
                            drag = (drag + delta).coerceIn(0f, threshold * 1.35f)
                        }
                    }) {
                MessageBubbleItem(
                    message = msg,
                    onSelect = { selection.toggle(msg) },
                    isOwnMessage = isOwn,
                    repliedMessage = repliedMsg,
                    reactions = msgReactions,
                    ownUserId = ownUserId,
                    isPlayingAudio = uiState.playingAudioMessageId == msg.id,
                    apiClient = viewModel.apiClient,
                    onLongPressOrAction = {
                        if (!msg.id.startsWith("local_")) {
                            selectedMessageKeyForActions = msg.id.ifBlank { msg.clientMessageId }
                        }
                    },
                    onToggleReaction = { emoji ->
                        viewModel.toggleOrSetReaction(conversationId, msg.id, emoji)
                    },
                    onPlayVoiceNote = { viewModel.togglePlayVoiceMessage(msg) },
                    onRetryFailed = { viewModel.retryFailedMessage(msg) }
                )
                }
                if (selecting && msg.canSelect()) {
                    // The selection target covers the bubble. Keep it identifiable for TalkBack.
                    val summary = when {
                        msg.isDeleted -> "Deleted message"
                        msg.viewOnce -> "View-once media"
                        else -> msg.text.take(120).ifBlank { msg.kind.wireName }
                    }
                    val action = if (picked) "Deselect message" else "Select message"
                    Box(Modifier.matchParentSize().combinedClickable(
                        enabled = !selection.busy,
                        onClick = { selection.toggle(msg) },
                        onLongClick = { selection.toggle(msg) }
                    ).testTag("select_${msg.id}")) {
                        Icon(if (picked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            "$action, ${if (isOwn) "You" else chat.peer.name}, $summary",
                            tint = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp).size(24.dp))
                    }
                }
                }
            }

            if (chat.peerTyping) {
                item(key = "peer_typing_indicator") {
                    AnimatedTypingIndicatorBubble(peerName = chat.peer.name)
                }
            }
        }

        if (!selecting && listState.canScrollForward && !listState.isScrollInProgress) {
            androidx.compose.material3.SmallFloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                containerColor = MaterialTheme.colorScheme.surface
            ) { Icon(Icons.Default.KeyboardArrowDown, "Jump to latest message") }
        }
        }
        if (!selecting || uiState.isRecordingVoiceNote) {
        // Reply or Edit Context Banner
        val replyTarget = uiState.replyTargetMessage
        val editingTarget = uiState.editingMessage
        if (replyTarget != null || editingTarget != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (editingTarget != null) Icons.Default.Edit
                        else Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (editingTarget != null) "Editing message"
                            else "Replying to message",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when {
                                editingTarget != null -> editingTarget.text
                                replyTarget?.isDeleted == true -> "This message was deleted."
                                else -> replyTarget?.text.orEmpty()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.setReplyTarget(null)
                            viewModel.setEditingMessage(null)
                        }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                    }
                }
            }
        }

        // Flush, Compact Message Composer Bar (zero extra gap above IME keyboard)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (uiState.isRecordingVoiceNote) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(CoralHangup)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Recording (${uiState.recordingElapsedSeconds}s)…",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.finishVoiceNoteRecording(conversationId, cancel = true)
                            }
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                viewModel.finishVoiceNoteRecording(conversationId, cancel = false)
                            },
                            modifier = Modifier.testTag("send_voice_note_button")
                        ) {
                            Text("Send")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.testTag("attach_media_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "Attach photo or video (up to 500 MiB)",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = composerText,
                        onValueChange = {
                            composerText = it.take(10_000)
                            viewModel.notifyTypingInOpenConversation(it.isNotBlank())
                        },
                        placeholder = { Text("Message") },
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        maxLines = 4,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_composer_input")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    if (composerText.isBlank() && uiState.editingMessage == null) {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.startVoiceNoteRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("record_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Record Voice Note",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                viewModel.sendOrEditTextMessage(
                                    conversationId = conversationId,
                                    text = composerText,
                                    inCall = false
                                )
                                composerText = ""
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Message",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

private fun chatDay(raw: String): java.time.LocalDate? = parsePocketBaseInstantMillis(raw).takeIf { it > 0 }
    ?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }

private fun dayLabel(day: java.time.LocalDate): String = when (day) {
    java.time.LocalDate.now() -> "Today"
    java.time.LocalDate.now().minusDays(1) -> "Yesterday"
    else -> day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
}

@Composable
private fun AnimatedTypingIndicatorBubble(peerName: String) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val dot1Alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2Alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, delayMillis = 160),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3Alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, delayMillis = 320),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("typing_indicator_bubble"),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(dot1Alpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(dot2Alpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(dot3Alpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${peerName.split(" ").firstOrNull().orEmpty()} is typing",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    isOwnMessage: Boolean,
    repliedMessage: ChatMessage?,
    reactions: List<MessageReaction>,
    ownUserId: String,
    isPlayingAudio: Boolean,
    apiClient: PocketBaseApiClient,
    onSelect: () -> Unit,
    onLongPressOrAction: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onPlayVoiceNote: () -> Unit,
    onRetryFailed: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val bubbleColor = if (isOwnMessage) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val textColor = if (isOwnMessage) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("message_bubble_${message.id}"),
        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOwnMessage) 18.dp else 4.dp,
                bottomEnd = if (isOwnMessage) 4.dp else 18.dp
            ),
            color = if (message.isDeleted) bubbleColor.copy(alpha = 0.65f) else bubbleColor,
            tonalElevation = if (message.isDeleted) 0.dp else 2.dp,
            modifier = Modifier
                .widthIn(min = 90.dp, max = 310.dp)
                .combinedClickable(
                    onClick = { onLongPressOrAction() },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect()
                    }
                )
                .then(
                    if (message.isDeleted) {
                        Modifier.testTag("deleted_message_placeholder_${message.id}")
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                if (message.isDeleted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = null,
                            tint = textColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "This message was deleted.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = textColor.copy(alpha = 0.72f)
                        )
                    }
                } else {
                    if (repliedMessage != null) {
                        val replyPreview = if (repliedMessage.isDeleted) {
                            "This message was deleted."
                        } else {
                            repliedMessage.text.ifBlank { "[${repliedMessage.kind.wireName}]" }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = "↳ $replyPreview",
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = if (repliedMessage.isDeleted) FontStyle.Italic else FontStyle.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (message.kind == MessageKind.IMAGE || message.kind == MessageKind.VIDEO) {
                        if (message.viewOnce) {
                            var viewing by remember(message.id) { mutableStateOf(false) }
                            if (viewing) OnceViewer(message, apiClient) { viewing = false }
                            val label = if (message.kind == MessageKind.IMAGE) "photo" else "video"
                            val opened = message.openedAt.isNotBlank()
                            if (opened || isOwnMessage) {
                                Text(if (opened) "Opened" else "View once $label", color = textColor)
                            } else {
                                OutlinedButton(onClick = { viewing = true }) { Text("Open once · $label") }
                            }
                        } else {
                            ProtectedMessageMediaPreview(apiClient, message, onSelect)
                        }
                        if (!message.id.startsWith("local_")) {
                            TextButton(onClick = onLongPressOrAction) { Text("Media options") }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (message.kind == MessageKind.VOICE) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = onPlayVoiceNote, onLongClick = onSelect)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isPlayingAudio) Icons.Default.Stop
                                    else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlayingAudio) "Stop voice note" else "Play voice note",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = message.text.ifBlank { "Voice Note" },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = textColor
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    if (message.text.isNotBlank() && message.kind != MessageKind.VOICE) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    if (message.inCall) {
                        Text(
                            text = "in-call • ",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.7f)
                        )
                    }
                    if (message.isEdited) {
                        Text(
                            text = "edited • ",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.7f)
                        )
                    }
                    Text(
                        text = formatShortTimestamp(message.created),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.75f)
                    )
                    if (isOwnMessage) {
                        Spacer(modifier = Modifier.width(4.dp))
                        MessageTickIndicator(
                            deliveryState = message.deliveryState,
                            testTagPrefix = "bubble_tick_${message.id}"
                        )
                    }
                }

                if (isOwnMessage && message.deliveryState == MessageDeliveryState.FAILED) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onRetryFailed,
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("retry_message_${message.clientMessageId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry send",
                            tint = CoralHangup,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry", color = CoralHangup)
                    }
                }
            }
        }

        if (!message.isDeleted && reactions.isNotEmpty()) {
            val grouped = reactions.groupBy { it.emoji }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 3.dp)
            ) {
                grouped.forEach { (emoji, list) ->
                    val ownReacted = list.any { it.user == ownUserId }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (ownReacted) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onToggleReaction(emoji) }
                    ) {
                        Text(
                            text = "$emoji ${list.size}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ProtectedMessageMediaPreview(
    apiClient: PocketBaseApiClient,
    message: ChatMessage,
    onActions: () -> Unit
) {
    var viewerOpen by remember(message.id, message.attachment) { mutableStateOf(false) }
    if (viewerOpen) {
        AttachmentViewer(message, apiClient, onDismiss = { viewerOpen = false }, onActions = {
            viewerOpen = false
            onActions()
        })
    }
    var mediaUrl by remember(message.id, message.attachment, message.localAttachmentUri) {
        mutableStateOf("")
    }
    var retriedWithFreshToken by remember(message.id, message.attachment) {
        mutableStateOf(false)
    }

    LaunchedEffect(message.id, message.attachment, message.localAttachmentUri, retriedWithFreshToken) {
        if (message.kind != MessageKind.IMAGE) return@LaunchedEffect
        if (message.localAttachmentUri.isNotBlank() &&
            (message.localAttachmentUri.startsWith("content://") || File(message.localAttachmentUri).exists())
        ) {
            mediaUrl = message.localAttachmentUri
        } else if (message.attachment.isNotBlank() && !message.id.startsWith("local_")) {
            mediaUrl = apiClient.buildProtectedFileUrl(
                collection = "messages",
                recordId = message.id,
                filename = message.attachment,
                thumb = if (message.kind == MessageKind.IMAGE) "400x0" else null,
                forceRefreshToken = retriedWithFreshToken
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .combinedClickable(onClick = { viewerOpen = true }, onLongClick = onActions)
    ) {
        if (mediaUrl.isNotBlank() && message.kind == MessageKind.IMAGE) {
            AsyncImage(
                model = mediaUrl,
                contentDescription = "Open shared image",
                contentScale = ContentScale.Crop,
                onError = {
                    if (!retriedWithFreshToken) {
                        retriedWithFreshToken = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (message.kind == MessageKind.VIDEO) "Play video" else "Open image",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
internal fun MessageActionAndReactionSheet(
    message: ChatMessage,
    isOwnMessage: Boolean,
    onSelectReaction: (String) -> Unit,
    onOpenCustomEmoji: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onSave: () -> Unit = {},
    onForward: () -> Unit = {}
) {
    val isSaved = message.id.isNotBlank() && !message.id.startsWith("local_")
    val canDeleteForEveryone = isSaved && isOwnMessage && !message.isDeleted

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("message_action_menu"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isSaved && !message.isDeleted && !message.viewOnce) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WatermarkCursorUtils.COMMON_REACTIONS.forEach { emoji ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(42.dp)
                            .clickable { onSelectReaction(emoji) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                IconButton(onClick = onOpenCustomEmoji) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEmotions,
                        contentDescription = "Custom Emoji"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onReply,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reply")
                }
                if (isOwnMessage && message.kind == MessageKind.TEXT) {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Message")
                    }
                }
            }
        }

        if (isSaved && !message.viewOnce && !message.isDeleted) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (message.kind == MessageKind.IMAGE || message.kind == MessageKind.VIDEO)
                    OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
                OutlinedButton(onClick = onForward, modifier = Modifier.weight(1f)) { Text("Forward") }
            }
        }

        if (isSaved) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDeleteForMe,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_delete_for_me")
                ) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete for me")
                }

                if (canDeleteForEveryone) {
                    Button(
                        onClick = onDeleteForEveryone,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralHangup
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_delete_for_everyone")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete for everyone")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}
