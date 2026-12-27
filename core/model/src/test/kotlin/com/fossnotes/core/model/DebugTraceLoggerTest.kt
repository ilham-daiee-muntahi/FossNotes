package com.fossnotes.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test

class DebugTraceLoggerTest {

    @Before
    fun setUp() {
        DebugTraceLogger.clear()
        DebugTraceLogger.enabled = false
    }

    @After
    fun tearDown() {
        DebugTraceLogger.clear()
        DebugTraceLogger.enabled = false
    }

    @Test
    fun log_isNoOpWhenDisabled_andCapturesWhenEnabled() {
        DebugTraceLogger.log("Canvas", "shouldIgnore", "disabled")
        assertThat(DebugTraceLogger.snapshot()).isEmpty()

        var notified = 0
        val listener: () -> Unit = { notified++ }
        DebugTraceLogger.addListener(listener)
        try {
            DebugTraceLogger.enabled = true
            DebugTraceLogger.log("Canvas", "onDown", "tool=FOUNTAIN")
            DebugTraceLogger.log("Ink", "recognize", "result=null")

            val snap = DebugTraceLogger.snapshot()
            assertThat(snap).hasSize(2)
            assertThat(snap[0].tag).isEqualTo("Canvas")
            assertThat(snap[0].function).isEqualTo("onDown")
            assertThat(snap[1].tag).isEqualTo("Ink")
            assertThat(notified).isEqualTo(2)

            assertThat(DebugTraceLogger.formatPlainLog(filterTag = "Canvas")).contains("onDown()")
            assertThat(DebugTraceLogger.formatPlainLog(filterTag = "Canvas")).doesNotContain("recognize()")
        } finally {
            DebugTraceLogger.removeListener(listener)
        }
    }

    @Test
    fun ringBuffer_capsAtMaxEvents_andFormatsGitHubBugReport() {
        DebugTraceLogger.enabled = true
        for (i in 1..450) {
            DebugTraceLogger.log("Editor", "step", "i=$i")
        }
        val snap = DebugTraceLogger.snapshot()
        assertThat(snap).hasSize(400)
        assertThat(snap.first().details).isEqualTo("i=51")
        assertThat(snap.last().details).isEqualTo("i=450")

        val report = DebugTraceLogger.formatGitHubBugReport(
            appVersion = "0.5.0-beta.7",
            deviceSummary = "TestDevice",
            maxEvents = 5,
        )
        assertThat(report).contains("FossNotes 0.5.0-beta.7")
        assertThat(report).contains("TestDevice")
        assertThat(report).contains("i=450")
        assertThat(report).doesNotContain("i=440")
    }

    @Test
    fun rawStrokeData_isDrawnOnDark_readsBehaviorParamFlag() {
        val lightStroke = RawStrokeData(
            id = "s1",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 1L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 4f,
            brushColorArgb = 0xFF1A1C1E.toInt(),
            points = emptyList(),
        )
        assertThat(lightStroke.isDrawnOnDark()).isFalse()

        val darkStroke = lightStroke.copy(
            brushColorArgb = 0xFFFFFFFF.toInt(),
            behaviorParams = mapOf(RawStrokeData.PARAM_DRAWN_ON_DARK to 1f),
        )
        assertThat(darkStroke.isDrawnOnDark()).isTrue()
    }
}
