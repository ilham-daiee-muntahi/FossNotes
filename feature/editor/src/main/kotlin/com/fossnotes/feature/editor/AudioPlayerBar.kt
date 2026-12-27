package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pages
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.AudioAttachment
import kotlin.math.roundToInt

private val AUDIO_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

fun formatAudioTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

/**
 * Draggable Floating Audio Player Bar with:
 * - Playback speed selector (0.5x – 2x)
 * - Interactive scrubber with live elapsed / total time
 * - True Play / Pause, Skip -10s / +10s
 * - Audio-Synced Ink Replay toggle
 * - More (⋯) menu: Rename, Jump to Page, Share / Export, Delete
 */
@Composable
fun FloatingAudioPlayerBar(
    audio: AudioAttachment,
    positionMs: Long,
    durationMs: Long,
    isPaused: Boolean,
    speed: Float,
    inkSyncEnabled: Boolean,
    hasSyncedStrokes: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleInkSync: () -> Unit,
    onRename: (String) -> Unit,
    onJumpToPage: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableFloatStateOf(0f) }

    val effectiveDuration = durationMs.coerceAtLeast(audio.durationMs).coerceAtLeast(1000L)
    val displayedPosition = if (isScrubbing) scrubPreviewMs.toLong() else positionMs.coerceIn(0L, effectiveDuration)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfacePopover.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 12.dp,
        modifier = modifier
            .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
            .widthIn(min = 290.dp, max = 380.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-360f, 360f)
                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-680f, 120f)
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Top Row: Drag handle | Title | Ink-Sync badge | More (⋯) | Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = "Drag audio bar",
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = audio.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Ink-Sync Replay Toggle chip
                Surface(
                    shape = CircleShape,
                    color = if (inkSyncEnabled) colors.accentBlue.copy(alpha = 0.22f) else colors.surfaceBar,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (inkSyncEnabled) colors.accentBlue else colors.pillBorder,
                    ),
                    modifier = Modifier.clickable(onClick = onToggleInkSync),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Draw,
                            contentDescription = "Ink-Sync Replay",
                            tint = if (inkSyncEnabled) colors.accentBlue else colors.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (hasSyncedStrokes) "Ink Sync" else "Sync",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (inkSyncEnabled) colors.accentBlue else colors.textSecondary,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { moreMenuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Audio options", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = moreMenuOpen,
                        onDismissRequest = { moreMenuOpen = false },
                        containerColor = colors.surfacePopover,
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = colors.iconPrimary) },
                            text = { Text(tr("Rename Clip"), color = colors.textPrimary) },
                            onClick = { moreMenuOpen = false; showRenameDialog = true },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Pages, null, tint = colors.iconPrimary) },
                            text = { Text(tr("Jump to Page"), color = colors.textPrimary) },
                            onClick = { moreMenuOpen = false; onJumpToPage() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Share, null, tint = colors.iconPrimary) },
                            text = { Text(tr("Share / Export Audio"), color = colors.textPrimary) },
                            onClick = { moreMenuOpen = false; onShare() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF6B63)) },
                            text = { Text(tr("Delete Recording"), color = Color(0xFFFF6B63)) },
                            onClick = { moreMenuOpen = false; onDelete() },
                        )
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close player", tint = colors.textSecondary, modifier = Modifier.size(17.dp))
                }
            }

            // Scrubber Row with live mm:ss / mm:ss
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatAudioTime(displayedPosition),
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                )
                Slider(
                    value = displayedPosition.toFloat(),
                    onValueChange = { v ->
                        isScrubbing = true
                        scrubPreviewMs = v
                    },
                    onValueChangeFinished = {
                        isScrubbing = false
                        onSeekTo(scrubPreviewMs.toLong())
                    },
                    valueRange = 0f..effectiveDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentBlue,
                        activeTrackColor = colors.accentBlue,
                        inactiveTrackColor = colors.pillBorder,
                    ),
                    modifier = Modifier.weight(1f).height(26.dp),
                )
                Text(
                    text = formatAudioTime(effectiveDuration),
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                )
            }

            // Transport Controls Row: Speed | -10s | Play/Pause | +10s | Tap-stroke hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    val speedLabel = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(0.75.dp, colors.pillBorder),
                        modifier = Modifier.clickable { speedMenuOpen = true },
                    ) {
                        Text(
                            text = speedLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false },
                        containerColor = colors.surfacePopover,
                    ) {
                        AUDIO_SPEED_PRESETS.forEach { presetSpeed ->
                            val lbl = if (presetSpeed % 1f == 0f) "${presetSpeed.toInt()}.0x" else "${presetSpeed}x"
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = lbl,
                                        color = if (kotlin.math.abs(speed - presetSpeed) < 0.05f) colors.accentBlue else colors.textPrimary,
                                        fontWeight = if (kotlin.math.abs(speed - presetSpeed) < 0.05f) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    speedMenuOpen = false
                                    onSelectSpeed(presetSpeed)
                                },
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(onClick = { onSkipBy(-10_000L) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Replay10, contentDescription = "Back 10 seconds", tint = colors.iconPrimary, modifier = Modifier.size(22.dp))
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.accentBlue,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(onClick = onTogglePlayPause),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Play" else "Pause",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    IconButton(onClick = { onSkipBy(10_000L) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds", tint = colors.iconPrimary, modifier = Modifier.size(22.dp))
                    }
                }

                Text(
                    text = if (inkSyncEnabled && hasSyncedStrokes) "Tap ink to seek" else "",
                    fontSize = 10.sp,
                    color = colors.textMuted,
                    modifier = Modifier.width(68.dp),
                    maxLines = 2,
                )
            }
        }
    }

    if (showRenameDialog) {
        var newTitle by remember(audio.id) { mutableStateOf(audio.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(tr("Rename Audio Clip")) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text(tr("Clip title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRenameDialog = false
                    onRename(newTitle)
                }) { Text(tr("Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(tr("Cancel")) }
            },
        )
    }
}

/**
 * Draggable Recording Pill Bar supporting both Ready (idle) and Active Recording states.
 * Pressing the toolbar Record button opens this floating pill first; recording begins only
 * when the user presses the Record button inside the pill.
 */
@Composable
fun FloatingAudioRecordingBar(
    isRecording: Boolean,
    elapsedMs: Long,
    onStartRecording: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isRecording) Color(0xFFB71C1C) else colors.surfacePopover.copy(alpha = 0.97f),
        border = if (isRecording) null else BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 10.dp,
        modifier = modifier
            .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-360f, 360f)
                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-680f, 120f)
                }
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "Drag recording bar",
                tint = if (isRecording) Color.White.copy(alpha = 0.7f) else colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF8A80)),
                )
                Column {
                    Text(
                        text = tr("Recording · Syncing Ink"),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = formatAudioTime(elapsedMs),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.width(2.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onStop),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop recording", tint = Color(0xFFB71C1C), modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFD32F2F),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onStartRecording),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }
                Column {
                    Text(
                        text = tr("Tap to Record"),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "00:00 · ${tr("Syncs with Ink")}",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close recorder bar",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
