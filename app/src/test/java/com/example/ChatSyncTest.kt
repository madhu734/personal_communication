package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.model.UserRecord
import com.example.network.PocketBaseApiClient
import com.example.network.PocketBaseRealtimeClient
import com.example.repository.AppViewModel
import com.example.storage.SessionAndMuteStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatSyncTest {
    private fun viewModel(respond: (Request) -> String): AppViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = SessionAndMuteStore(app, "sync_test").apply {
            saveSession("session", UserRecord("me", "Me", "me@example.invalid"))
        }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(respond(req).toResponseBody("application/json".toMediaType())).build()
        }.build()
        return AppViewModel(app, store, PocketBaseApiClient(store, client),
            PocketBaseRealtimeClient(store, enableNetworkSse = false), autoInitialize = false)
    }

    @Test
    fun pushRefreshesOpenChatWithoutAnSseEvent() {
        val text = AtomicReference("initial")
        val vm = viewModel { req ->
            when (req.url.encodedPath) {
                "/api/app/inbox" -> """{"chats":[{"id":"chat","peer":{"id":"peer","name":"Friend"}}],"requests":[]}"""
                "/api/app/account/session" -> """{"active":true}"""
                "/api/collections/messages/records" -> """{"items":[{"id":"m1","sender":"peer","conversation":"chat","text":"${text.get()}","created":"2026-12-24 00:01:01.000Z"}]}"""
                else -> """{"items":[]}"""
            }
        }
        val main = shadowOf(Looper.getMainLooper())
        fun awaitText(expected: String) {
            val end = System.nanoTime() + Duration.ofSeconds(7).toNanos()
            while (vm.uiState.value.messagesByConversation["chat"]?.lastOrNull()?.text != expected && System.nanoTime() < end) {
                Thread.sleep(15)
                main.idle()
            }
            assertEquals(expected, vm.uiState.value.messagesByConversation["chat"]?.lastOrNull()?.text)
        }
        runBlocking { vm.reconcileAuthenticatedDataInternal() }
        vm.openConversation("chat")
        vm.setAppInForeground(true)
        awaitText("initial")
        text.set("updated")
        com.example.call.SystemNotificationAndFcmManager.onPushSynced?.invoke("me", "chat")
        awaitText("updated")
        vm.setAppInForeground(false)
        vm.openConversation(null)
    }

    @Test
    fun slowResponseCannotOverwriteNewerChatSnapshot() = runBlocking {
        val calls = AtomicInteger()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val vm = viewModel { req ->
            if (req.url.encodedPath == "/api/collections/messages/records") {
                val number = calls.incrementAndGet()
                if (number == 1) {
                    started.countDown()
                    check(release.await(8, TimeUnit.SECONDS))
                }
                """{"items":[{"id":"m1","sender":"peer","conversation":"chat","text":"$number","created":"2026-12-24 00:01:01.000Z"}]}"""
            } else """{"items":[]}"""
        }
        val slow = async(start = CoroutineStart.UNDISPATCHED) { vm.reconcileConversationDataInternal("chat") }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            vm.reconcileConversationDataInternal("chat")
            assertEquals("2", vm.uiState.value.messagesByConversation["chat"]?.single()?.text)
        } finally {
            release.countDown()
        }
        slow.await()
        assertEquals("2", vm.uiState.value.messagesByConversation["chat"]?.single()?.text)
    }

    @Test
    fun inboxSurvivesAnOutageAndClearsItsRetryStateOnRecovery() = runBlocking {
        var offline = false
        val vm = viewModel { req ->
            when (req.url.encodedPath) {
                "/api/app/inbox" -> {
                    if (offline) throw IOException("offline")
                    """{"chats":[{"id":"chat","peer":{"id":"peer","name":"Friend"}}],"requests":[]}"""
                }
                "/api/app/account/session" -> """{"active":true}"""
                else -> """{"items":[]}"""
            }
        }
        vm.reconcileAuthenticatedDataInternal()
        offline = true
        vm.reconcileAuthenticatedDataInternal()
        assertEquals("chat", vm.uiState.value.chats.single().id)
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.inboxSyncUnavailable)
        offline = false
        vm.reconcileAuthenticatedDataInternal()
        assertFalse(vm.uiState.value.inboxSyncUnavailable)
    }

    @Test
    fun directorySearchOnlySendsTheSettledQueryAndClearingRemovesResults() {
        val queries = CopyOnWriteArrayList<String>()
        val vm = viewModel { req ->
            queries.add(req.url.queryParameter("q").orEmpty())
            """[{"id":"peer","name":"Friend"}]"""
        }
        val main = shadowOf(Looper.getMainLooper())
        vm.searchMembers("Fr")
        vm.searchMembers("Friend")
        main.idleFor(Duration.ofMillis(301))
        val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
        while (vm.uiState.value.isSearchingMembers && System.nanoTime() < deadline) {
            Thread.sleep(10)
            main.idle()
        }
        assertEquals(listOf("Friend"), queries.toList())
        assertEquals("peer", vm.uiState.value.searchResults.single().id)
        vm.searchMembers("")
        main.idleFor(Duration.ofMillis(301))
        assertTrue(vm.uiState.value.searchResults.isEmpty())
        assertEquals(1, queries.size)
    }
}
