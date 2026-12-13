package com.campushangout.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUrlTest {

    @Test
    fun `adds http and a root path to a bare address`() {
        assertEquals("http://192.168.0.12:8080/", normalizeServerUrl("192.168.0.12:8080").toString())
    }

    @Test
    fun `keeps https and drops any path or query`() {
        assertEquals(
            "https://campus-hangout.onrender.com/",
            normalizeServerUrl("  https://campus-hangout.onrender.com/api/v1?x=1  ").toString(),
        )
    }

    @Test
    fun `rejects blank and malformed input`() {
        assertNull(normalizeServerUrl(""))
        assertNull(normalizeServerUrl("   "))
        assertNull(normalizeServerUrl("http://"))
        assertNull(normalizeServerUrl("not a host"))
    }

    @Test
    fun `falls back to the emulator address when the build default is invalid`() {
        val config = ServerConfig("::not a url::")
        assertEquals(ServerConfig.EMULATOR_URL, config.baseUrl.toString())
    }

    @Test
    fun `reset returns to the build default`() {
        val config = ServerConfig("http://10.0.2.2:8080/")
        config.use(normalizeServerUrl("192.168.0.5:8080")!!)
        assertEquals("http://192.168.0.5:8080/", config.baseUrl.toString())
        config.reset()
        assertEquals("http://10.0.2.2:8080/", config.baseUrl.toString())
    }

    @Test
    fun `a release build keeps the cloud server`() {
        val config = ServerConfig("https://campus-hangout.example.com/", switchable = false)
        config.use(normalizeServerUrl("192.168.0.5:8080")!!)
        assertEquals("https://campus-hangout.example.com/", config.baseUrl.toString())
    }
}
