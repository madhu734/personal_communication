package com.example

import android.app.Application
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.call.NotificationActionReceiver
import com.example.call.SystemNotificationAndFcmManager as Notifications
import com.example.model.ActiveCallUiState
import com.example.model.CallKind
import com.example.model.UserRecord
import com.example.network.PocketBaseApiClient
import com.example.storage.SessionAndMuteStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallDeliveryTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun ringAndActiveAlertsUseSeparateChannels() {
        val state = ActiveCallUiState(callId = "id", kind = CallKind.VIDEO)
        val incoming = Notifications.buildCallNotification(app, state, true)
        val active = Notifications.buildCallNotification(app, state, false)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotEquals(incoming.channelId, active.channelId)
        assertNotEquals(Notifications.RING_NOTIFICATION_ID, Notifications.CALL_NOTIFICATION_ID)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(active.channelId).importance)
        assertNull(manager.getNotificationChannel(active.channelId).sound)
        assertNull(active.fullScreenIntent)
        assertEquals("Answer video", incoming.actions.first().title.toString())
        assertEquals(1, active.actions.size)
        assertTrue(incoming.timeoutAfter in 1L..48000L)
    }

    @Test fun notificationRetryIsQueuedWithoutWaitingForNetwork() {
        val store = SessionAndMuteStore(app)
        store.saveSession("session", UserRecord("me", "Me", "me@example.invalid"))
        val retry = Intent(Notifications.ACTION_RETRY_REPLY)
            .putExtra(Notifications.EXTRA_CLIENT_MESSAGE_ID, "retry-id")
            .putExtra(Notifications.EXTRA_CONVERSATION_ID, "chat")
            .putExtra(Notifications.EXTRA_RETRY_TEXT, "hello")
        NotificationActionReceiver().onReceive(app, retry)
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        assertTrue(scheduler.allPendingJobs.any { it.service.className.endsWith(".NotificationWork") })
    }

    @Test fun offlineSignInPreservesPasswordAndUsesAccountEmail() = runBlocking {
        val store = SessionAndMuteStore(app, "test-login")
        var requests = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val bytes = Buffer()
            request.body!!.writeTo(bytes)
            val body = JSONObject(bytes.readUtf8())
            assertEquals("me@example.invalid", body.getString("identity"))
            assertEquals(" Example Pass ", body.getString("password"))
            assertEquals(store.deviceId, request.header("X-App-Device"))
            requests++
            throw IOException("Offline")
        }.build()
        try {
            PocketBaseApiClient(store, client).signInWithPassword(" Me@Example.Invalid ", " Example Pass ")
            fail("Expected network failure")
        } catch (_: IOException) {
            assertEquals(1, requests)
            assertTrue(store.getAuthToken().isBlank())
        }
    }
}
