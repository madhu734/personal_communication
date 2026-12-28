package com.example

import com.example.model.ChatMessage
import com.example.model.MessageKind
import com.example.repository.MessageAction
import com.example.repository.MessageTask
import com.example.repository.canForward
import com.example.ui.screens.MessageSelection
import org.junit.Assert.*
import org.junit.Test

class MultiSelectTest {
    private val first = ChatMessage("first", "thread", "alice", "first message", "one", created = "now")
    private val second = first.copy(id = "second", sender = "bob")

    @Test fun selectionTogglesAndSkipsLocalMessages() {
        val state = MessageSelection()
        state.toggle(first); state.toggle(second); state.toggle(first.copy(id = "local_123"))
        assertEquals(setOf("first", "second"), state.ids)
        state.toggle(first)
        assertEquals(setOf("second"), state.ids)
        state.clear()
        assertTrue(state.ids.isEmpty())
    }

    @Test fun deleteForEveryoneRequiresSenderAndLiveMessage() {
        val task = MessageTask("first", MessageAction.REMOVE)
        assertTrue(task.allowed(first, "alice"))
        assertFalse(task.allowed(first, "bob"))
        assertFalse(task.allowed(first.copy(deletedAt = "now"), "alice"))
        assertTrue(MessageTask("second", MessageAction.HIDE).allowed(second, "alice"))
    }

    @Test fun protectPrivateMediaAndKeepRetryIdentity() {
        assertFalse(first.copy(viewOnce = true).canForward())
        assertFalse(first.copy(deletedAt = "now").canForward())
        assertTrue(first.copy(kind = MessageKind.VOICE, attachment = "sample.aac").canForward())
        val task = MessageTask("first", MessageAction.FORWARD, "destination")
        assertTrue(task.allowed(first, "bob"))
        assertEquals(task.nonce, task.copy().nonce)
        assertNotEquals(task.nonce, MessageTask("first", MessageAction.FORWARD, "another").nonce)
    }
}
