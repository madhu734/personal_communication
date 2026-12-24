package com.example.network

import com.example.storage.SessionAndMuteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class RealtimeRecordEvent(
    val topic: String,
    val collection: String,
    val action: String, // "create", "update", "delete"
    val record: JSONObject
)

/**
 * Implements PocketBase's realtime SSE protocol:
 * 1. Opens `GET /api/realtime`
 * 2. Receives `PB_CONNECT` with `clientId`
 * 3. Subscribes with authenticated `POST /api/realtime` and `{clientId, subscriptions}`
 * 4. Emits record create/update/delete events and triggers catch-up on reconnect.
 */
class PocketBaseRealtimeClient(
    private val sessionStore: SessionAndMuteStore,
    private val enableNetworkSse: Boolean = true
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sseHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Keep SSE stream open while foregrounded
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var activeEventSource: EventSource? = null
    @Volatile
    private var connectionGeneration = 0L
    private val subscriptionHttpClient = sseHttpClient.newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private var handshake: Job? = null
    private var reconnectJob: Job? = null
    private var retryDelayMs = 1_000L
    @Volatile
    private var shouldStayConnected: Boolean = false

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _events = MutableSharedFlow<RealtimeRecordEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeRecordEvent> = _events.asSharedFlow()

    private val _onReconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val onReconnected: SharedFlow<Unit> = _onReconnected.asSharedFlow()

    internal suspend fun emitEventForTest(event: RealtimeRecordEvent) {
        _events.emit(event)
    }

    internal suspend fun emitReconnectForTest() {
        _isConnected.value = true
        _onReconnected.emit(Unit)
    }

    @Synchronized
    fun connectIfAuthenticated() {
        val token = sessionStore.getAuthToken()
        if (token.isBlank()) {
            disconnect()
            return
        }
        shouldStayConnected = true
        if (!enableNetworkSse) return
        if (activeEventSource != null || reconnectJob?.isActive == true) return
        openEventSource()
    }

    @Synchronized
    fun disconnect() {
        shouldStayConnected = false
        connectionGeneration++
        handshake?.cancel()
        reconnectJob?.cancel()
        reconnectJob = null
        retryDelayMs = 1_000L
        activeEventSource?.cancel()
        activeEventSource = null
        _isConnected.value = false
    }

    @Synchronized
    private fun openEventSource() {
        val generation = ++connectionGeneration
        val token = sessionStore.getAuthToken()
        if (!shouldStayConnected || token.isBlank()) return

        val request = Request.Builder()
            .url("${sessionStore.baseUrl}/api/realtime")
            .header("Accept", "text/event-stream")
            .header("Accept-Encoding", "identity")
            .header("Cache-Control", "no-cache")
            .header("Authorization", token)
            .build()

        // Some intermediaries accept the HTTP connection but never deliver PB_CONNECT.
        handshake?.cancel()
        handshake = scope.launch {
            delay(35_000L)
            if (!_isConnected.value) retryConnection(generation)
        }
        val factory = EventSources.createFactory(sseHttpClient)
        activeEventSource = factory.newEventSource(request, object : EventSourceListener() {
            override fun onOpen(eventSource: EventSource, response: Response) {
                // Readiness is announced after the authenticated subscription succeeds.
            }

            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String
            ) {
                if (generation != connectionGeneration || !shouldStayConnected || data.isBlank()) return
                try {
                    val json = JSONObject(data)
                    if (type == "PB_CONNECT") {
                        val clientId = json.optString("clientId").ifBlank { id.orEmpty() }
                        if (clientId.isNotBlank()) {
                            scope.launch {
                                val subscribed = subscribeTopics(clientId)
                                if (subscribed) markSubscribed(generation)
                                else retryConnection(generation)
                            }
                        }
                        return
                    }
                    val action = json.optString("action")
                    val record = json.optJSONObject("record") ?: return
                    val topic = type.orEmpty()
                    val collection = record.optString("collectionName").ifBlank { topic.substringBefore("/") }
                    if (action.isNotBlank() && collection.isNotBlank()) {
                        _events.tryEmit(
                            RealtimeRecordEvent(
                                topic = topic,
                                collection = collection,
                                action = action,
                                record = record
                            )
                        )
                    }
                } catch (_: Exception) {
                    // Ignore malformed heartbeats
                }
            }

            override fun onClosed(eventSource: EventSource) {
                retryConnection(generation)
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                retryConnection(generation)
            }
        })
    }

    private fun subscribeTopics(clientId: String): Boolean {
        val token = sessionStore.getAuthToken()
        if (token.isBlank()) return false
        val topics = JSONArray().apply {
            DEFAULT_TOPICS.forEach { put(it) }
        }
        val payload = JSONObject().apply {
            put("clientId", clientId)
            put("subscriptions", topics)
        }
        val req = Request.Builder()
            .url("${sessionStore.baseUrl}/api/realtime")
            .header("Authorization", token)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return try {
            subscriptionHttpClient.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    private fun markSubscribed(generation: Long) {
        if (generation != connectionGeneration || !shouldStayConnected) return
        retryDelayMs = 1_000L
        handshake?.cancel()
        _isConnected.value = true
        _onReconnected.tryEmit(Unit)
    }

    @Synchronized
    private fun retryConnection(generation: Long) {
        if (generation != connectionGeneration || !shouldStayConnected) return
        handshake?.cancel()
        val retryGeneration = ++connectionGeneration
        activeEventSource?.cancel()
        activeEventSource = null
        _isConnected.value = false
        val waitMs = Random.nextLong(retryDelayMs / 2, retryDelayMs + 1)
        retryDelayMs = (retryDelayMs * 2).coerceAtMost(30_000L)
        reconnectJob = scope.launch {
            delay(waitMs)
            synchronized(this@PocketBaseRealtimeClient) {
                if (retryGeneration == connectionGeneration && shouldStayConnected) {
                    openEventSource()
                }
            }
        }
    }

    companion object {
        val DEFAULT_TOPICS = listOf(
            "conversations/*",
            "conversation_members/*",
            "message_requests/*",
            "messages/*",
            "message_hides/*",
            "message_reactions/*",
            "calls/*"
        )
    }
}
