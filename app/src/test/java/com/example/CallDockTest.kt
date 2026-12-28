package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.model.ActiveCallUiState
import com.example.ui.screens.ActiveCallControlDock
import com.example.ui.screens.IncomingCallAnswerDock
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
class CallDockTest {
    @get:Rule val rule = createComposeRule()

    private fun checkDock(width: Int) {
        var ends = 0
        rule.setContent {
            Box(Modifier.width(width.dp)) {
                ActiveCallControlDock(
                    callState = ActiveCallUiState(),
                    onToggleMic = {}, onToggleCamera = {}, onOpenAudioPicker = {},
                    onToggleScreenShare = {}, onToggleSecure = {}, onOpenInCallChat = {},
                    onHangUp = { ends++ }
                )
            }
        }
        val hang = rule.onNodeWithTag("call_hang_up_btn")
        hang.assertIsDisplayed()
        rule.onNodeWithTag("call_toggle_mic_btn").assertIsDisplayed()
        hang.performTouchInput { click() }
        rule.runOnIdle { assertEquals(1, ends) }
        rule.onNodeWithTag("call_toggle_camera_btn").assertIsDisplayed()
        rule.onNodeWithTag("call_audio_route_picker_btn").assertIsDisplayed()
        rule.onNodeWithTag("call_more_btn").assertIsDisplayed().performClick()
        rule.onNodeWithTag("call_open_chat_btn").assertIsDisplayed()
        hang.assertIsDisplayed().performTouchInput { click() }
        rule.runOnIdle { assertEquals(2, ends) }
    }

    @Test fun narrowPhone() = checkDock(288)
    @Test fun regularPhone() = checkDock(368)
    @Test fun videoOnly() = checkAnswer(true, "video", "audio")
    @Test fun audioOnly() = checkAnswer(false, "audio", "video")
    private fun checkAnswer(video: Boolean, expected: String, forbidden: String) {
        var answered = 0
        rule.setContent {
            Box(Modifier.width(288.dp)) {
                IncomingCallAnswerDock(video, { answered++ }, {})
            }
        }
        rule.onNodeWithTag("incoming_call_answer_${forbidden}_btn").assertDoesNotExist()
        rule.onNodeWithTag("incoming_call_decline_btn").assertIsDisplayed()
        rule.onNodeWithTag("incoming_call_answer_${expected}_btn").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, answered) }
    }
}
