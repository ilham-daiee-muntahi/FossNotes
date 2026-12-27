package com.fossnotes.core.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

data class DebugTraceEvent(
    val id: Long,
    val timestampMs: Long,
    val tag: String,
    val function: String,
    val details: String,
    val threadName: String,
) {
    fun formatLine(): String {
        val time = TIME_FORMAT.get()?.format(Date(timestampMs)) ?: timestampMs.toString()
        val detailSuffix = if (details.isNotBlank()) " | $details" else ""
        return "[$time] [$tag] $function()$detailSuffix"
    }

    companion object {
        private val TIME_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat =
                SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        }
    }
}

/**
 * Lightweight, zero-allocation-when-disabled thread-safe function trace ring buffer
 * powering the optional Debug Overlay & GitHub bug report log exporter.
 */
object DebugTraceLogger {

    const val GITHUB_NEW_ISSUE_URL = "https://github.com/ilham-daiee-muntahi/FossNotes/issues/new"
    private const val MAX_EVENTS = 400

    @Volatile
    var enabled: Boolean = false

    private val lock = Any()
    private val ring = ArrayDeque<DebugTraceEvent>(MAX_EVENTS)
    private val seq = AtomicLong(0L)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun log(tag: String, function: String, details: String = "") {
        if (!enabled) return
        val event = DebugTraceEvent(
            id = seq.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            tag = tag,
            function = function,
            details = details,
            threadName = Thread.currentThread().name,
        )
        synchronized(lock) {
            if (ring.size >= MAX_EVENTS) {
                ring.removeFirst()
            }
            ring.addLast(event)
        }
        for (listener in listeners) {
            listener.invoke()
        }
    }

    fun snapshot(): List<DebugTraceEvent> = synchronized(lock) { ring.toList() }

    fun count(): Int = synchronized(lock) { ring.size }

    fun clear() {
        synchronized(lock) {
            ring.clear()
        }
        for (listener in listeners) {
            listener.invoke()
        }
    }

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun formatPlainLog(filterTag: String? = null, maxEvents: Int = MAX_EVENTS): String {
        val items = snapshot().let { all ->
            if (filterTag.isNullOrBlank() || filterTag.equals("ALL", ignoreCase = true)) all
            else all.filter { it.tag.equals(filterTag, ignoreCase = true) }
        }.takeLast(maxEvents.coerceAtLeast(1))
        if (items.isEmpty()) return "(no trace events recorded)"
        return items.joinToString("\n") { it.formatLine() }
    }

    fun formatGitHubBugReport(
        appVersion: String,
        deviceSummary: String,
        filterTag: String? = null,
        maxEvents: Int = MAX_EVENTS,
    ): String {
        val logText = formatPlainLog(filterTag = filterTag, maxEvents = maxEvents)
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("## Bug Description")
            appendLine("<!-- Describe what happened and attach a screenshot if available -->")
            appendLine()
            appendLine("## Environment")
            appendLine("- **App**: FossNotes $appVersion")
            appendLine("- **Device**: $deviceSummary")
            appendLine("- **Captured**: $generatedAt")
            appendLine()
            appendLine("## Function Trace Log")
            appendLine("```text")
            appendLine(logText)
            appendLine("```")
        }
    }
}
