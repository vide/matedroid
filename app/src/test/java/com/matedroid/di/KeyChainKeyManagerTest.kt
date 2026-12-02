package com.matedroid.di

import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The alias-routing half of [KeyChainKeyManager]. Fetching the key and chain from Android's
 * KeyChain needs a device, so those two calls are only exercised for an alias this manager
 * does not own, where they must not reach KeyChain at all.
 */
class KeyChainKeyManagerTest {

    private val manager = KeyChainKeyManager(mockk(relaxed = true), "my-cert")

    @Test
    fun `it always offers the chosen alias whatever the server asks for`() {
        assertEquals("my-cert", manager.chooseClientAlias(arrayOf("EC"), null, null))
        assertEquals("my-cert", manager.chooseClientAlias(null, null, null))
        assertEquals("my-cert", manager.chooseEngineClientAlias(arrayOf("RSA"), null, null))
    }

    @Test
    fun `it lists only the chosen alias`() {
        assertArrayEquals(arrayOf("my-cert"), manager.getClientAliases("RSA", null))
    }

    @Test
    fun `it hands out nothing for an alias it does not own`() {
        assertNull(manager.getCertificateChain("someone-else"))
        assertNull(manager.getPrivateKey("someone-else"))
        assertNull(manager.getCertificateChain(null))
        assertNull(manager.getPrivateKey(null))
    }

    @Test
    fun `it never acts as a server`() {
        assertNull(manager.chooseServerAlias("RSA", null, null))
        assertNull(manager.getServerAliases("RSA", null))
    }
}
