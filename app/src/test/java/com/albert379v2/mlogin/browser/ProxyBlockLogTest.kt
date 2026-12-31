package com.albert379v2.mlogin.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProxyBlockLogTest {

    @Before
    fun setUp() {
        ProxyBlockLog.clear()
    }

    @Test
    fun recordsNewestFirstAndRespectsMaxCapacity() {
        for (i in 1..110) {
            ProxyBlockLog.record(
                message = "Bloqueo $i",
                detail = "type=xmlhttprequest tabId=-1 host=h$i.example",
                source = "proxy.onRequest",
                suppressed = (i % 2 == 0),
                timestampMs = 1000L + i
            )
        }
        val items = ProxyBlockLog.events.value
        assertEquals(ProxyBlockLog.MAX_EVENTS, items.size)
        assertEquals("Bloqueo 110", items.first().message)
        assertEquals("Bloqueo 11", items.last().message)
    }

    @Test
    fun formatForClipboardIncludesSourceDetailAndFlag() {
        ProxyBlockLog.record(
            message = "No se pudo atribuir la petición",
            detail = "type=sub_frame tabId=-1 store=none host=www.google.com doc=none orig=none anc=0",
            source = "proxy.onRequest",
            suppressed = false,
            timestampMs = 1_700_000_000_000L
        )
        ProxyBlockLog.record(
            message = "No se pudo atribuir la petición",
            detail = "type=other tabId=-1 store=none host=telemetry.example doc=none orig=none anc=0",
            source = "proxy.onRequest",
            suppressed = true,
            timestampMs = 1_700_000_001_000L
        )
        val text = ProxyBlockLog.formatForClipboard()
        assertTrue(text.contains("[proxy.onRequest]"))
        assertTrue(text.contains("BLOQUEO"))
        assertTrue(text.contains("FONDO"))
        assertTrue(text.contains("host=www.google.com"))
        assertTrue(text.contains("host=telemetry.example"))
    }

    @Test
    fun clearRemovesAllEvents() {
        ProxyBlockLog.record(message = "Test", detail = "host=a.example")
        assertFalse(ProxyBlockLog.events.value.isEmpty())
        ProxyBlockLog.clear()
        assertTrue(ProxyBlockLog.events.value.isEmpty())
        assertEquals("Sin bloqueos registrados.", ProxyBlockLog.formatForClipboard())
    }
}
