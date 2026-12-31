package com.albert379v2.mlogin.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Safe diagnostic entry for a fail-closed proxy block or proxy error.
 * Contains only safe metadata (timestamp, source, host/type/tabId/store),
 * never credentials, cookies, or full query strings.
 */
data class ProxyBlockEvent(
    val id: Long,
    val timestampMs: Long,
    val message: String,
    val detail: String = "",
    val source: String = "",
    val suppressed: Boolean = false
)

/**
 * Bounded in-memory ring buffer so users can inspect and copy recent
 * proxy attribution blocks directly from the app without ADB/Logcat.
 */
object ProxyBlockLog {
    const val MAX_EVENTS = 100

    private val nextId = AtomicLong(1L)
    private val lock = Any()
    private val eventsFlow = MutableStateFlow<List<ProxyBlockEvent>>(emptyList())
    val events: StateFlow<List<ProxyBlockEvent>> = eventsFlow.asStateFlow()

    fun record(
        message: String,
        detail: String = "",
        source: String = "",
        suppressed: Boolean = false,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cleanMessage = message.trim()
        val cleanDetail = detail.trim()
        val cleanSource = source.trim()
        if (cleanMessage.isEmpty() && cleanDetail.isEmpty()) return
        val event = ProxyBlockEvent(
            id = nextId.getAndIncrement(),
            timestampMs = timestampMs,
            message = cleanMessage,
            detail = cleanDetail,
            source = cleanSource,
            suppressed = suppressed
        )
        synchronized(lock) {
            val updated = buildList(minOf(eventsFlow.value.size + 1, MAX_EVENTS)) {
                add(event)
                for (existing in eventsFlow.value) {
                    if (size >= MAX_EVENTS) break
                    add(existing)
                }
            }
            eventsFlow.value = updated
        }
    }

    fun clear() {
        synchronized(lock) {
            eventsFlow.value = emptyList()
        }
    }

    fun formatTimestamp(timestampMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    fun formatForClipboard(items: List<ProxyBlockEvent> = eventsFlow.value): String {
        if (items.isEmpty()) return "Sin bloqueos registrados."
        return buildString {
            appendLine("MLogin - Registro de bloqueos de proxy (${items.size})")
            for (event in items) {
                val tag = if (event.suppressed) "FONDO" else "BLOQUEO"
                val src = if (event.source.isNotEmpty()) " [${event.source}]" else ""
                append(formatTimestamp(event.timestampMs))
                append(" ")
                append(tag)
                append(src)
                if (event.detail.isNotEmpty()) {
                    append(" ")
                    append(event.detail)
                }
                if (event.message.isNotEmpty()) {
                    append(" | ")
                    append(event.message)
                }
                appendLine()
            }
        }.trimEnd()
    }
}
