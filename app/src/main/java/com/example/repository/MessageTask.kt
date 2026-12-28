package com.example.repository

import com.example.model.ChatMessage
import com.example.model.MessageKind
import java.util.UUID

internal enum class MessageAction { FORWARD, HIDE, REMOVE }

internal data class MessageTask(
    val messageId: String,
    val action: MessageAction,
    val target: String = "",
    val nonce: String = UUID.randomUUID().toString()
) {
    fun allowed(message: ChatMessage, owner: String): Boolean =
        message.id == messageId && message.canSelect() && when (action) {
            MessageAction.HIDE -> true
            MessageAction.REMOVE -> message.sender == owner && !message.isDeleted
            MessageAction.FORWARD -> target.isNotBlank() && message.canForward()
        }
}

internal fun ChatMessage.canSelect() = id.isNotBlank() && !id.startsWith("local_")
internal fun ChatMessage.canForward() = canSelect() && !isDeleted && !viewOnce &&
    (kind == MessageKind.TEXT || attachment.isNotBlank())
