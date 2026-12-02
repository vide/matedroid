package com.matedroid.di

import com.matedroid.data.local.SettingsDataStore
import com.squareup.moshi.Moshi
import io.mockk.mockk
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager

/**
 * Real TLS handshakes between OkHttp and an in-process server that demands a client
 * certificate, with ephemeral keys and no device or emulator. They drive the same
 * [TeslamateApiFactory.configureTls] the app uses, with a plain [KeyManager] standing in for
 * [KeyChainKeyManager], whose only job is to hand Android's KeyChain key to the same hook.
 */
class MtlsHandshakeTest {

    private val factory = TeslamateApiFactory(
        mockk(relaxed = true),
        mockk<SettingsDataStore>(),
        Moshi.Builder().build()
    )

    /** One CA signs both ends, as a Cloudflare- or Caddy-managed client CA would. */
    private val ca: HeldCertificate = HeldCertificate.Builder()
        .commonName("mtls-test-ca")
        .certificateAuthority(0)
        .build()
    private val serverCert: HeldCertificate = HeldCertificate.Builder()
        .commonName("localhost")
        .addSubjectAlternativeName("localhost")
        .signedBy(ca)
        .build()
    private val clientCert: HeldCertificate = HeldCertificate.Builder()
        .commonName("matedroid-client")
        .signedBy(ca)
        .build()

    private lateinit var server: MockWebServer

    @Before
    fun startServer() {
        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(serverCert, ca.certificate)
            // The CA the server verifies client certificates against.
            .addTrustedCertificate(ca.certificate)
            .build()
        server = MockWebServer().apply {
            useHttps(serverCerts.sslSocketFactory())
            requireClientAuth()
            enqueue(MockResponse.Builder().body("ok").build())
            start()
        }
    }

    @After
    fun stopServer() {
        server.close()
    }

    private val clientKeys: HandshakeCertificates
        get() = HandshakeCertificates.Builder()
            .heldCertificate(clientCert, ca.certificate)
            .build()

    private fun client(
        acceptInvalidCerts: Boolean,
        keyManagers: Array<KeyManager>?,
        trustManagerOverride: javax.net.ssl.X509TrustManager? = null
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
        factory.configureTls(builder, acceptInvalidCerts, keyManagers, trustManagerOverride)
        return builder.build()
    }

    private fun get(client: OkHttpClient): String =
        client.newCall(Request.Builder().url(server.url("/")).build()).execute()
            .use { it.body.string() }

    private fun presentedClientCertificate(): X509Certificate {
        val handshake = server.takeRequest().handshake
        assertNotNull("server saw no TLS handshake", handshake)
        val chain = handshake!!.peerCertificates
        return chain.first() as X509Certificate
    }

    @Test
    fun `the client certificate reaches the server when invalid certificates are accepted`() {
        val body = get(client(acceptInvalidCerts = true, keyManagers = arrayOf(clientKeys.keyManager)))

        assertEquals("ok", body)
        assertEquals(clientCert.certificate, presentedClientCertificate())
    }

    @Test
    fun `the client certificate reaches the server when the server is trusted through its CA`() {
        val trusting = HandshakeCertificates.Builder()
            .addTrustedCertificate(ca.certificate)
            .build()

        val body = get(
            client(
                acceptInvalidCerts = false,
                keyManagers = arrayOf(clientKeys.keyManager),
                trustManagerOverride = trusting.trustManager
            )
        )

        assertEquals("ok", body)
        assertEquals(clientCert.certificate, presentedClientCertificate())
    }

    @Test
    fun `a server that requires a client certificate rejects a client with none`() {
        val trusting = HandshakeCertificates.Builder()
            .addTrustedCertificate(ca.certificate)
            .build()

        assertThrows(IOException::class.java) {
            get(client(acceptInvalidCerts = false, keyManagers = null, trustManagerOverride = trusting.trustManager))
        }
    }

    @Test
    fun `invalid certificates accepted alone still cannot satisfy a mutual TLS server`() {
        assertThrows(IOException::class.java) {
            get(client(acceptInvalidCerts = true, keyManagers = null))
        }
    }

    @Test
    fun `presenting a client certificate does not make an untrusted server trusted`() {
        // The platform trust store has never heard of the test CA, so with invalid
        // certificates not accepted the handshake must fail even with a valid client cert.
        assertThrows(IOException::class.java) {
            get(client(acceptInvalidCerts = false, keyManagers = arrayOf(clientKeys.keyManager)))
        }
    }

    @Test
    fun `without a certificate or the insecure switch the client is left on OkHttp defaults`() {
        val default = OkHttpClient.Builder().build()
        val configured = client(acceptInvalidCerts = false, keyManagers = null)

        assertEquals(default.sslSocketFactory.javaClass, configured.sslSocketFactory.javaClass)
    }
}
