package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.MessageKind
import com.example.network.ApiException
import com.example.network.PocketBaseApiClient
import com.example.storage.SessionAndMuteStore
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UploadRoutingTest {
    @Test
    fun signInAndMediaUseTheirOwnRoutesAndRespectTheBoundary() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SessionAndMuteStore(context, "test_upload_routes")
        val paths = mutableListOf<String>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(store.deviceId, request.header("X-App-Device"))
            paths.add(request.url.toString())
            val body = request.body
            val json = if (body is MultipartBody) {
                assertEquals(524288000L, body.parts.last().body.contentLength())
                assertEquals("session", request.header("Authorization"))
                """{"id":"saved","kind":"video"}"""
            } else {
                """{"token":"session","record":{"id":"member"}}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(json.toResponseBody()).build()
        }.build()
        val api = PocketBaseApiClient(store, http)
        val auth = api.signInWithPassword("member@example.test", "test-only")
        store.saveSession(auth.token, auth.user)
        val file = File.createTempFile("movie", ".mp4", context.cacheDir)
        try {
            RandomAccessFile(file, "rw").use { it.setLength(524288000L) }
            for (once in listOf(false, true)) {
                api.sendMessage("room", "", "item-$once", MessageKind.VIDEO,
                    attachmentFile = file, attachmentMimeType = "video/mp4", viewOnce = once)
            }
            RandomAccessFile(file, "rw").use { it.setLength(524288001L) }
            val error = runCatching {
                api.sendMessage("room", "", "large", MessageKind.VIDEO, attachmentFile = file)
            }.exceptionOrNull()
            assertTrue(error is ApiException && error.statusCode == 413)
            store.baseUrl = "https://staging.example.test"
            api.signInWithPassword("member@example.test", "test-only")
            assertEquals(listOf(
                "https://chat.tmadhu.me/api/collections/users/auth-with-password",
                "https://pb.tmadhu.me/api/app/messages",
                "https://pb.tmadhu.me/api/app/messages/view-once",
                "https://staging.example.test/api/collections/users/auth-with-password"
            ), paths)
        } finally {
            file.delete()
            store.clearAuthSession()
        }
    }
}
