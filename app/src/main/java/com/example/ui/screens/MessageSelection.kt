package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ChatMessage
import com.example.model.ChatSummary
import com.example.repository.*

internal class MessageSelection {
    var ids by mutableStateOf(emptySet<String>())
    var dialog by mutableStateOf("")
    var pending by mutableStateOf(emptyList<MessageTask>())
    var busy by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)

    fun toggle(message: ChatMessage) {
        if (busy || !message.canSelect()) return
        ids = if (message.id in ids) ids - message.id else ids + message.id
    }
    fun clear() {
        if (!busy) {
            ids = emptySet()
            dialog = ""
            pending = emptyList()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageSelectionBar(
    state: MessageSelection,
    chosen: List<ChatMessage>,
    chats: List<ChatSummary>,
    source: String,
    owner: String,
    onReply: ((ChatMessage) -> Unit)?,
    submit: (List<MessageTask>, (Int) -> Unit, (List<MessageTask>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val count = chosen.size
    val label = if (count == 1) "1 message" else "$count messages"
    val canForward = count > 0 && chosen.all { it.canForward() }
    val canDeleteBoth = count > 0 && chosen.all { it.sender == owner && !it.isDeleted }
    BackHandler { state.clear() }
    fun run(tasks: List<MessageTask>) {
        if (tasks.isEmpty() || state.busy) return
        state.dialog = ""
        state.progress = 0
        state.total = tasks.size
        state.busy = true
        submit(tasks, { state.progress = it }) { failures ->
            state.busy = false
            state.pending = failures
            state.ids = failures.map { it.messageId }.toSet()
            if (failures.isNotEmpty()) state.dialog = "retry"
        }
    }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        navigationIcon = {
            IconButton(enabled = !state.busy, onClick = state::clear) { Icon(Icons.Default.Close, "Clear selection") }
        },
        title = { Text(if (state.busy) "Working · ${state.progress}/${state.total}" else "$count selected",
            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("selection_count")) },
        actions = {
            if (!state.busy && count > 0) {
                if (onReply != null && count == 1 && !chosen[0].isDeleted && !chosen[0].viewOnce) {
                    IconButton(onClick = { onReply(chosen[0]); state.clear() }) {
                        Icon(Icons.AutoMirrored.Filled.Reply, "Reply")
                    }
                }
                if (canForward && chosen.all { it.text.isNotBlank() }) {
                    IconButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Messages", chosen.joinToString("\n") { it.text }))
                        state.clear()
                    }) { Icon(Icons.Default.ContentCopy, "Copy selected messages") }
                }
                IconButton(onClick = { state.dialog = "forward" }, enabled = canForward,
                    modifier = Modifier.testTag("forward_selected")) {
                    Icon(Icons.AutoMirrored.Filled.Forward, "Forward selected messages")
                }
                IconButton(onClick = { state.dialog = "delete" }, modifier = Modifier.testTag("delete_selected")) {
                    Icon(Icons.Default.DeleteOutline, "Delete selected messages", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (!canForward && count > 0) {
        Text("Deleted and view-once messages can’t be forwarded.",
            Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
    when (state.dialog) {
        "retry" -> AlertDialog(
            onDismissRequest = { state.dialog = "" },
            title = { Text("Some messages couldn’t be processed") },
            text = { Text("Retry only the ${state.pending.size} remaining actions.") },
            confirmButton = { TextButton(onClick = { run(state.pending) }) { Text("Retry remaining") } },
            dismissButton = { TextButton(onClick = { state.dialog = "" }) { Text("Cancel") } }
        )
        "delete" -> AlertDialog(
            onDismissRequest = { state.dialog = "" },
            title = { Text("Delete $label?") },
            text = {
                Column {
                    Text("Delete for me removes these messages only from your account.")
                    if (canDeleteBoth) {
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { run(chosen.map { MessageTask(it.id, MessageAction.REMOVE) }) }) {
                            Text("Delete for everyone", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { run(chosen.map { MessageTask(it.id, MessageAction.HIDE) }) }) {
                Text("Delete for me")
            } },
            dismissButton = { TextButton(onClick = { state.dialog = "" }) { Text("Cancel") } }
        )
        "forward" -> {
            var query by remember { mutableStateOf("") }
            var targets by remember { mutableStateOf(emptySet<String>()) }
            val visible = chats.filter { it.peer.name.contains(query.trim(), ignoreCase = true) }
            val valid = chats.filter { it.id in targets }
            AlertDialog(
                onDismissRequest = { state.dialog = "" },
                title = { Text("Forward $label") },
                text = {
                    Column {
                        OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Find a chat") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        if (visible.isEmpty()) Text("No matching chats", Modifier.padding(12.dp))
                        LazyColumn(Modifier.heightIn(max = 310.dp)) {
                            items(visible, key = { it.id }) { chat ->
                                val selected = chat.id in targets
                                Row(Modifier.fillMaxWidth().clickable {
                                    targets = if (selected) targets - chat.id else targets + chat.id
                                }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        Text(chat.peer.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(chat.peer.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (chat.id == source) Text("This chat", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Checkbox(selected, onCheckedChange = null)
                                }
                            }
                        }
                    }
                },
                confirmButton = { Button(enabled = valid.isNotEmpty() && canForward, onClick = {
                    run(valid.flatMap { chat -> chosen.map { MessageTask(it.id, MessageAction.FORWARD, chat.id) } })
                }) { Text(if (valid.isEmpty()) "Forward" else "Forward (${valid.size})") } },
                dismissButton = { TextButton(onClick = { state.dialog = "" }) { Text("Cancel") } }
            )
        }
    }
}
