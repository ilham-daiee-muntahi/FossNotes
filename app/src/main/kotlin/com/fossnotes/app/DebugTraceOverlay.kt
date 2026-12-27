package com.fossnotes.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.DebugTraceEvent
import com.fossnotes.core.model.DebugTraceLogger
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val DebugFilterTags = listOf("ALL", "Canvas", "Ink", "Lasso", "Editor", "Share", "Settings")

/**
 * Floating draggable Debug Trace Overlay for beta testing and GitHub issue reporting.
 * Shows live timestamped function call traces, lets testers copy the formatted Markdown log,
 * and opens a prefilled GitHub new-issue page so they can paste the trace + attach a screenshot.
 */
@Composable
fun DebugTraceOverlay(
    onDisableOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = NoteinTheme.colors

    var expanded by remember { mutableStateOf(false) }
    var selectedTag by remember { mutableStateOf("ALL") }
    var events by remember { mutableStateOf<List<DebugTraceEvent>>(DebugTraceLogger.snapshot()) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener: () -> Unit = {
            events = DebugTraceLogger.snapshot()
        }
        DebugTraceLogger.addListener(listener)
        events = DebugTraceLogger.snapshot()
        onDispose {
            DebugTraceLogger.removeListener(listener)
        }
    }

    LaunchedEffect(copiedNotice) {
        if (copiedNotice != null) {
            delay(2200L)
            copiedNotice = null
        }
    }

    val filteredEvents = remember(events, selectedTag) {
        if (selectedTag == "ALL") events else events.filter { it.tag.equals(selectedTag, ignoreCase = true) }
    }

    val appVersion = remember(context) {
        runCatching {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            pi.versionName ?: "unknown"
        }.getOrDefault("unknown")
    }
    val deviceSummary = remember {
        "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
    }

    fun copyFullBugReportToClipboard(): String {
        val report = DebugTraceLogger.formatGitHubBugReport(
            appVersion = appVersion,
            deviceSummary = deviceSummary,
            maxEvents = 250,
        )
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Debug Trace", report))
        return report
    }

    fun openGitHubIssueWithTrace() {
        copyFullBugReportToClipboard()
        val shortReport = DebugTraceLogger.formatGitHubBugReport(
            appVersion = appVersion,
            deviceSummary = deviceSummary,
            maxEvents = 35,
        )
        val body = buildString {
            append(shortReport)
            append("\n_(Full trace log has also been copied to your clipboard — paste it here if truncated, and attach your screenshot.)_\n")
        }
        val uri = Uri.parse(DebugTraceLogger.GITHUB_NEW_ISSUE_URL).buildUpon()
            .appendQueryParameter("title", "[Bug] ")
            .appendQueryParameter("body", body)
            .build()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        copiedNotice = "Log copied · Opening GitHub"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val maxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val maxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val pillW = with(density) { 112.dp.toPx() }
        val pillH = with(density) { 36.dp.toPx() }
        val panelW = with(density) { 340.dp.toPx() }.coerceAtMost(maxW - 16f)
        val panelH = with(density) { 340.dp.toPx() }.coerceAtMost(maxH - 32f)

        var offsetX by remember { mutableFloatStateOf((maxW - pillW - 16f).coerceAtLeast(12f)) }
        var offsetY by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }

        val activeW = if (expanded) panelW else pillW
        val activeH = if (expanded) panelH else pillH
        val clampedX = offsetX.coerceIn(8f, (maxW - activeW - 8f).coerceAtLeast(8f))
        val clampedY = offsetY.coerceIn(8f, (maxH - activeH - 8f).coerceAtLeast(8f))

        val dragModifier = Modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                offsetX = (offsetX + dragAmount.x).coerceIn(8f, (maxW - activeW - 8f).coerceAtLeast(8f))
                offsetY = (offsetY + dragAmount.y).coerceIn(8f, (maxH - activeH - 8f).coerceAtLeast(8f))
            }
        }

        if (!expanded) {
            Surface(
                shape = CircleShape,
                color = Color(0xEE181A20),
                border = BorderStroke(1.dp, Color(0xFF4C8DFF)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .then(dragModifier)
                    .clickable { expanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = tr("Debug Trace Overlay"),
                        tint = Color(0xFF66B2FF),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "DBG · ${events.size}",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        } else {
            val listState = rememberLazyListState()
            val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

            LaunchedEffect(filteredEvents.size) {
                if (filteredEvents.isNotEmpty()) {
                    listState.scrollToItem(filteredEvents.lastIndex)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xF015171C),
                border = BorderStroke(1.dp, Color(0xFF3A4354)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .widthIn(min = 290.dp, max = 340.dp)
                    .heightIn(min = 240.dp, max = 350.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Draggable header bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1F232C))
                            .then(dragModifier)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = null,
                            tint = Color(0xFF66B2FF),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${tr("Debug Trace")} (${filteredEvents.size})",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (copiedNotice != null) {
                            Text(
                                text = copiedNotice!!,
                                color = Color(0xFF81C784),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        IconButton(
                            onClick = { expanded = false },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = tr("Minimize"),
                                tint = Color(0xFFB8C0CC),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = onDisableOverlay,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = tr("Hide Debug Overlay"),
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    // Tag filter strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        DebugFilterTags.forEach { tag ->
                            val isSel = selectedTag == tag
                            Surface(
                                onClick = { selectedTag = tag },
                                shape = RoundedCornerShape(7.dp),
                                color = if (isSel) colors.accentBlue else Color(0xFF262B35),
                            ) {
                                Text(
                                    text = tag,
                                    color = if (isSel) Color.White else Color(0xFFB8C0CC),
                                    fontSize = 10.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF2C3240))

                    // Live trace feed
                    if (filteredEvents.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("Waiting for traced events… Interact with the canvas or menus."),
                                color = Color(0xFF9AA3B2),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(filteredEvents, key = { it.id }) { ev ->
                                val ts = timeFmt.format(Date(ev.timestampMs))
                                val detailPart = if (ev.details.isNotBlank()) " ${ev.details}" else ""
                                Text(
                                    text = "[$ts] ${ev.tag}.${ev.function}$detailPart",
                                    color = Color(0xFFE4E9F2),
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF2C3240))

                    // Action bar: Copy Log | Clear | GitHub Issue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyFullBugReportToClipboard()
                                copiedNotice = "Copied!"
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, Color(0xFF4A5568)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentCopy, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Copy Log"), color = Color.White, fontSize = 11.sp, maxLines = 1)
                        }
                        IconButton(
                            onClick = {
                                DebugTraceLogger.clear()
                                events = emptyList()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF262B35)),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = tr("Clear"),
                                tint = Color(0xFFB8C0CC),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Button(
                            onClick = { openGitHubIssueWithTrace() },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1.15f),
                        ) {
                            Icon(Icons.Default.OpenInNew, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Report Bug"), color = Color.White, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
