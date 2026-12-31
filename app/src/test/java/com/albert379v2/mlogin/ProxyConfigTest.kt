package com.albert379v2.mlogin

import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyConfigTest {

    @Test
    fun directProfileDoesNotRequireProxy() {
        val config = ProxyConfig(type = ProxyType.DIRECT)
        assertFalse(config.requiresProxy)
        assertFalse(config.isInvalid)
        assertFalse(config.isConfigured)
    }

    @Test
    fun configuredProxyIsValid() {
        val config = ProxyConfig(type = ProxyType.SOCKS5, host = "127.0.0.1", port = 1080)
        assertTrue(config.requiresProxy)
        assertTrue(config.isConfigured)
        assertFalse(config.isInvalid)
    }

    @Test
    fun httpsProxyWithMissingHostIsInvalidNotDirect() {
        // Regression: the health check must treat this as invalid and refuse
        // to connect, never as a direct profile.
        val config = ProxyConfig(type = ProxyType.HTTPS, host = "", port = 443)
        assertTrue(config.requiresProxy)
        assertTrue(config.isInvalid)
    }

    @Test
    fun proxyWithMissingHostOrPortIsInvalidNotDirect() {
        val noHost = ProxyConfig(type = ProxyType.HTTP, host = "", port = 8080)
        val noPort = ProxyConfig(type = ProxyType.HTTPS, host = "proxy.example", port = 0)
        val badPort = ProxyConfig(type = ProxyType.SOCKS5, host = "proxy.example", port = 70000)
        listOf(noHost, noPort, badPort).forEach { config ->
            assertTrue(config.requiresProxy)
            assertFalse(config.isConfigured)
            assertTrue(config.isInvalid)
        }
    }

    @Test
    fun parseInputExtractsHostPortUserAndPassword() {
        val parsed = ProxyConfig.parseInput(
            selectedType = ProxyType.HTTP,
            rawHost = "23.236.197.35:8080:userA:pass:with:colon",
            rawPortText = "",
            rawUsername = "",
            rawPassword = ""
        ).getOrThrow()
        assertEquals(ProxyType.HTTP, parsed.type)
        assertEquals("23.236.197.35", parsed.host)
        assertEquals(8080, parsed.port)
        assertEquals("userA", parsed.username)
        assertEquals("pass:with:colon", parsed.password)
    }

    @Test
    fun parseInputExtractsIpv6AndSchemeFormats() {
        val ipv6 = ProxyConfig.parseInput(
            selectedType = ProxyType.HTTP,
            rawHost = "[2001:db8::1]:1080:userB:secretB",
            rawPortText = "",
            rawUsername = "",
            rawPassword = ""
        ).getOrThrow()
        assertEquals("2001:db8::1", ipv6.host)
        assertEquals(1080, ipv6.port)
        assertEquals("userB", ipv6.username)
        assertEquals("secretB", ipv6.password)

        val socks = ProxyConfig.parseInput(
            selectedType = ProxyType.HTTP,
            rawHost = "socks5://userC:secretC@198.20.167.221:1080",
            rawPortText = "",
            rawUsername = "",
            rawPassword = ""
        ).getOrThrow()
        assertEquals(ProxyType.SOCKS5, socks.type)
        assertEquals("198.20.167.221", socks.host)
        assertEquals(1080, socks.port)
        assertEquals("userC", socks.username)
        assertEquals("secretC", socks.password)
    }
}

