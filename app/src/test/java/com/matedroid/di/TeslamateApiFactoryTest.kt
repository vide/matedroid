package com.matedroid.di

import com.matedroid.data.local.AppSettings
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.domain.ConnectionTimeout
import com.squareup.moshi.Moshi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

/**
 * Covers the two halves of the configurable connect timeout that ConnectionTimeoutTest
 * cannot see: that the resolved value reaches OkHttp in the unit it expects, and that the
 * API cache does not hand back a client built with the old timeout after the setting changes.
 */
class TeslamateApiFactoryTest {

    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var factory: TeslamateApiFactory

    /** Mutable so a test can change the settings between two [TeslamateApiFactory.create] calls. */
    private var currentSettings = AppSettings(serverUrl = PRIMARY)

    @Before
    fun setup() {
        settingsDataStore = mockk()
        every { settingsDataStore.settings } answers { flowOf(currentSettings) }
        factory = TeslamateApiFactory(mockk(relaxed = true), settingsDataStore, Moshi.Builder().build())
    }

    @Test
    fun `the configured timeout reaches OkHttp as seconds`() {
        val client = factory.createOkHttpClient(
            apiToken = "",
            acceptInvalidCerts = false,
            connectTimeoutSeconds = 5
        )

        assertEquals(5_000, client.connectTimeoutMillis)
    }

    @Test
    fun `the timeout setting does not disturb reads and writes`() {
        val client = factory.createOkHttpClient(
            apiToken = "",
            acceptInvalidCerts = false,
            connectTimeoutSeconds = 1
        )

        assertEquals(1_000, client.connectTimeoutMillis)
        assertEquals(30_000, client.readTimeoutMillis)
        assertEquals(30_000, client.writeTimeoutMillis)
    }

    @Test
    fun `an unchanged configuration reuses the cached api`() = runTest {
        val first = factory.create(PRIMARY)
        val second = factory.create(PRIMARY)

        assertSame(first, second)
    }

    @Test
    fun `changing the timeout builds a new api instead of reusing the cached one`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, connectTimeoutSeconds = 1)
        val before = factory.create(PRIMARY)

        currentSettings = AppSettings(serverUrl = PRIMARY, connectTimeoutSeconds = 10)
        val after = factory.create(PRIMARY)

        assertNotSame(before, after)
    }

    @Test
    fun `adding a fallback server re-resolves the automatic timeout`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, connectTimeoutSeconds = ConnectionTimeout.AUTO)
        val singleServer = factory.create(PRIMARY)

        currentSettings = currentSettings.copy(secondaryServerUrl = SECONDARY)
        val withFallback = factory.create(PRIMARY)

        // Automatic goes from 5s to 1s, so the cached client must not be reused.
        assertNotSame(singleServer, withFallback)
    }

    @Test
    fun `an explicit timeout is unaffected by adding a fallback server`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, connectTimeoutSeconds = 5)
        val singleServer = factory.create(PRIMARY)

        currentSettings = currentSettings.copy(secondaryServerUrl = SECONDARY)
        val withFallback = factory.create(PRIMARY)

        assertSame(singleServer, withFallback)
    }

    @Test
    fun `an explicit override wins over the stored timeout`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, connectTimeoutSeconds = 1)
        val fromSettings = factory.create(PRIMARY)
        val fromOverride = factory.create(PRIMARY, connectTimeoutSeconds = 15)

        assertNotSame(fromSettings, fromOverride)
        // The override is part of the cache key like every other setting, so it still caches.
        assertSame(fromOverride, factory.create(PRIMARY, connectTimeoutSeconds = 15))
    }

    @Test
    fun `invalidateCache forces the next api to be rebuilt`() = runTest {
        val before = factory.create(PRIMARY)
        factory.invalidateCache()

        assertNotSame(before, factory.create(PRIMARY))
    }

    @Test
    fun `changing the client certificate builds a new api instead of reusing the cached one`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "cert-a")
        val before = factory.create(PRIMARY)

        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "cert-b")
        val after = factory.create(PRIMARY)

        assertNotSame(before, after)
    }

    @Test
    fun `clearing the client certificate builds a new api`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "cert-a")
        val withCert = factory.create(PRIMARY)

        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = null)
        val withoutCert = factory.create(PRIMARY)

        assertNotSame(withCert, withoutCert)
    }

    @Test
    fun `an unchanged client certificate reuses the cached api`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "cert-a")

        assertSame(factory.create(PRIMARY), factory.create(PRIMARY))
    }

    @Test
    fun `an explicit alias overrides the stored one`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "stored")
        val fromSettings = factory.create(PRIMARY)
        val fromOverride = factory.create(PRIMARY, clientCertAlias = "unsaved")

        assertNotSame(fromSettings, fromOverride)
        assertSame(fromOverride, factory.create(PRIMARY, clientCertAlias = "unsaved"))
    }

    @Test
    fun `a blank override means no certificate rather than the stored one`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "stored")
        val fromSettings = factory.create(PRIMARY)
        val cleared = factory.create(PRIMARY, clientCertAlias = "")

        assertNotSame(fromSettings, cleared)

        // ...and it is the same instance as having no certificate configured at all.
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = null)
        assertSame(cleared, factory.create(PRIMARY))
    }

    @Test
    fun `a blank stored alias is the same as none`() = runTest {
        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = null)
        val none = factory.create(PRIMARY)

        currentSettings = AppSettings(serverUrl = PRIMARY, clientCertAlias = "  ")

        assertSame(none, factory.create(PRIMARY))
    }

    @Test
    fun `only a client certificate leaves hostname verification on`() {
        val client = factory.createOkHttpClient(
            apiToken = "",
            acceptInvalidCerts = false,
            clientCertAlias = "cert-a"
        )

        // The server presents a certificate for a different host than the one dialled.
        val otherHost = okhttp3.tls.HeldCertificate.Builder()
            .addSubjectAlternativeName("other.example.com")
            .build()
        val session = mockk<javax.net.ssl.SSLSession>()
        every { session.peerCertificates } returns arrayOf(otherHost.certificate)

        assertFalse(client.hostnameVerifier.verify("api.example.com", session))
    }

    @Test
    fun `accepting invalid certificates still skips hostname verification`() {
        val client = factory.createOkHttpClient(
            apiToken = "",
            acceptInvalidCerts = true,
            clientCertAlias = "cert-a"
        )

        assertTrue(client.hostnameVerifier.verify("anything.example.com", mockk(relaxed = true)))
    }

    private companion object {
        const val PRIMARY = "https://primary.example.com"
        const val SECONDARY = "https://secondary.example.com"
    }
}
