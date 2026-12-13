package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.call.SystemNotificationAndFcmManager
import com.example.ui.screens.decodeOncePhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivateMediaTest {
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun smallPhotoDecodesFromUnlinkedFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val photo = File.createTempFile("once", ".png", context.cacheDir)
        photo.outputStream().use {
            Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        RandomAccessFile(photo, "r").use {
            assertTrue(photo.delete())
            assertEquals(64, decodeOncePhoto(it)?.width)
            assertFalse(photo.exists())
        }
    }

    @Test
    fun notificationSuppressionIsLimitedToVisibleChat() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SystemNotificationAndFcmManager
        manager.setVisibleChat(context, "open")
        try {
            assertTrue(manager.isChatVisible("open"))
            assertFalse(manager.isChatVisible("other"))
        } finally {
            manager.setVisibleChat(context, null)
        }
        assertFalse(manager.isChatVisible("open"))
    }
}
