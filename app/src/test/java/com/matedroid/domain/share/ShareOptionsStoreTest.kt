package com.matedroid.domain.share

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ShareOptionsStoreTest {
    private val store = ShareOptionsStore(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `the app name starts on everywhere and is switched off for one kind only`() = runBlocking {
        for (kind in ShareKind.entries) {
            assertTrue("$kind", ShareItem.APP_NAME in store.options(kind).first().items)
        }

        val stats = store.options(ShareKind.STATS).first()
        store.save(ShareKind.STATS, stats.copy(format = ShareFormat.STORY, items = stats.items - ShareItem.APP_NAME))

        assertFalse(ShareItem.APP_NAME in store.options(ShareKind.STATS).first().items)
        val drives = store.options(ShareKind.FILTERED).first()
        assertTrue(ShareItem.APP_NAME in drives.items)
        assertEquals(ShareFormat.STORY, drives.format)
        assertEquals(ShareItem.defaultsFor(ShareKind.STATS) - ShareItem.APP_NAME, store.options(ShareKind.STATS).first().items)
    }
}
