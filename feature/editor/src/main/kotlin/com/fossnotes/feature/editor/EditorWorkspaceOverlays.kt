package com.fossnotes.feature.editor

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.CanvasClipboardPayload
import com.fossnotes.core.model.CanvasClipboardStore
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.canvas.PaperStylePainter
import com.fossnotes.engine.canvas.SelectedRichKind
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Top editor header bar (portrait 2-row header / landscape unified single row) and optional
 * open-note tabs bar.
 */
@Composable
internal fun EditorTopHeaderChrome(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    context: Context,
    viewModel: EditorViewModel,
    isLandscape: Boolean,
    penDockExpanded: Boolean,
    onBack: () -> Unit,
    onClickToolbarItem: (ToolbarItemId) -> Unit,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceBar),
    ) {
        if (isLandscape && !state.readingMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(46.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left group: BackArrow, PageGrid (Overview), StylusSquiggle (Pen mode)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(LucideIcons.ArrowLeft, "Back", tint = colors.iconPrimary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = {
                            ui.overviewInitialTab = OverviewTab.PAGES
                            ui.showOverviewSheet = true
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(LucideIcons.LayoutGrid, "Page Overview", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = viewModel::toggleStylusOnly, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = LucideIcons.PenLine,
                            contentDescription = "Stylus-Only Mode",
                            tint = if (state.settings.stylusOnlyMode) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))
                HeaderDocumentTabSwitcher(
                    state = state,
                    context = context,
                    viewModel = viewModel,
                    onBack = onBack,
                    modifier = Modifier.widthIn(max = 164.dp),
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = state.canUndo) { ui.canvasRef?.undo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.Undo2,
                        contentDescription = "Undo",
                        tint = if (state.canUndo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = state.canRedo) { ui.canvasRef?.redo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.Redo2,
                        contentDescription = "Redo",
                        tint = if (state.canRedo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                )
                ScrollableToolbarStrip(
                    items = state.settings.toolbarItems,
                    state = state,
                    penDockExpanded = penDockExpanded,
                    onClickItem = onClickToolbarItem,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable {
                            ui.showMoreMenu = false
                            ui.showQuickAddMenu = false
                            ui.showToolbarMoreMenu = !ui.showToolbarMoreMenu
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.Ellipsis,
                        contentDescription = "More Tools",
                        tint = if (ui.showToolbarMoreMenu) colors.accentBlue else colors.iconPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                )

                // Right group: Split Screen, Plus (Add), ShareExport, MoreHorizontal
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            ui.showMoreMenu = false
                            ui.showQuickAddMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showSplitMenu = !ui.showSplitMenu
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (state.splitScreenEnabled && state.splitOrientation == SplitOrientation.VERTICAL) {
                                LucideIcons.Rows2
                            } else {
                                LucideIcons.Columns2
                            },
                            contentDescription = tr("Split Screen"),
                            tint = if (state.splitScreenEnabled || ui.showSplitMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            ui.showMoreMenu = false
                            ui.showSplitMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showQuickAddMenu = !ui.showQuickAddMenu
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Plus,
                            contentDescription = "Quick Add",
                            tint = if (ui.showQuickAddMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            ui.exportSinglePageIndex = null
                            ui.showExportDialog = true
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(LucideIcons.Share2, "Export", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            ui.showQuickAddMenu = false
                            ui.showSplitMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showMoreMenu = !ui.showMoreMenu
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Ellipsis,
                            contentDescription = "Document Actions",
                            tint = if (ui.showMoreMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        } else {
            // Portrait / Reading mode: symmetric Box layout guarantees the tab switcher pill is
            // mathematically dead-center at screenWidth / 2 regardless of left/right icon counts.
            var leftGroupWidthPx by remember { mutableIntStateOf(0) }
            var rightGroupWidthPx by remember { mutableIntStateOf(0) }
            val symSidePadDp = with(density) { maxOf(leftGroupWidthPx, rightGroupWidthPx).toDp() } + 4.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(46.dp)
                    .padding(horizontal = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .onSizeChanged { leftGroupWidthPx = it.width },
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(LucideIcons.ArrowLeft, "Back", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            ui.overviewInitialTab = OverviewTab.PAGES
                            ui.showOverviewSheet = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(LucideIcons.LayoutGrid, "Page Overview", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = viewModel::toggleStylusOnly, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = LucideIcons.PenLine,
                            contentDescription = "Stylus-Only Mode",
                            tint = if (state.settings.stylusOnlyMode) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = symSidePadDp),
                    contentAlignment = Alignment.Center,
                ) {
                    HeaderDocumentTabSwitcher(
                        state = state,
                        context = context,
                        viewModel = viewModel,
                        onBack = onBack,
                        modifier = Modifier.widthIn(max = 220.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .onSizeChanged { rightGroupWidthPx = it.width },
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            ui.showMoreMenu = false
                            ui.showQuickAddMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showSplitMenu = !ui.showSplitMenu
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (state.splitScreenEnabled && state.splitOrientation == SplitOrientation.VERTICAL) {
                                LucideIcons.Rows2
                            } else {
                                LucideIcons.Columns2
                            },
                            contentDescription = tr("Split Screen"),
                            tint = if (state.splitScreenEnabled || ui.showSplitMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            ui.showMoreMenu = false
                            ui.showSplitMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showQuickAddMenu = !ui.showQuickAddMenu
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Plus,
                            contentDescription = "Quick Add",
                            tint = if (ui.showQuickAddMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            ui.exportSinglePageIndex = null
                            ui.showExportDialog = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(LucideIcons.Share2, "Export", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = {
                            ui.showQuickAddMenu = false
                            ui.showSplitMenu = false
                            ui.showToolbarMoreMenu = false
                            ui.showMoreMenu = !ui.showMoreMenu
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Ellipsis,
                            contentDescription = "Document Actions",
                            tint = if (ui.showMoreMenu) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        // Subtle bottom edge separator matching crop_editor_top.png
        HorizontalDivider(
            color = if (colors.isDark) Color(0xFF19191B) else colors.divider,
            thickness = 0.5.dp,
        )
    }

    // Optional Open-Note Tabs Bar (hidden by default; toggleable via ⋯ -> Tabs Bar)
    if (state.settings.showTabsBar && state.openTabs.isNotEmpty()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (colors.isDark) Color(0xFF232325) else Color(0xFFE9ECF2)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .widthIn(min = maxWidth)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            state.openTabs.forEach { tab ->
                val active = tab.id == state.noteMeta?.id
                val isSplitSecondary = state.splitScreenEnabled && tab.id == state.splitSecondaryNote?.id
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        active -> colors.surfaceBar
                        isSplitSecondary -> colors.surfaceBar.copy(alpha = 0.65f)
                        else -> Color.Transparent
                    },
                    border = when {
                        active -> BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.7f))
                        isSplitSecondary -> BorderStroke(0.75.dp, colors.pillBorder)
                        else -> null
                    },
                    modifier = Modifier.clickable {
                        if (!active) {
                            openOtherNoteWithLockCheck(context, viewModel, tab.id, tab.title) {
                                viewModel.loadNote(tab.id)
                            }
                        }
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Icon(
                            imageVector = if (tab.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                            contentDescription = null,
                            tint = when {
                                active -> colors.accentBlue
                                tab.isPdfDocument -> Color(0xFFE57373)
                                else -> colors.textSecondary
                            },
                            modifier = Modifier.size(13.dp),
                        )
                        if (tab.isLocked) {
                            Icon(
                                imageVector = LucideIcons.Lock,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Text(
                            text = tab.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            color = if (active) colors.textPrimary else colors.textSecondary,
                            modifier = Modifier.widthIn(max = 144.dp),
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable {
                                    viewModel.closeTab(
                                        tabNoteId = tab.id,
                                        onSwitchToNote = { nextTab ->
                                            openOtherNoteWithLockCheck(context, viewModel, nextTab.id, nextTab.title) {
                                                viewModel.loadNote(nextTab.id)
                                            }
                                        },
                                        onNoTabsRemaining = onBack,
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LucideIcons.X,
                                contentDescription = tr("Close Tab"),
                                tint = if (active) colors.textPrimary.copy(alpha = 0.78f) else colors.textSecondary.copy(alpha = 0.72f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Compact Multi-Document Tab Switcher pill placed inside the top editor header toolbar
 * so users can quickly switch between open PDFs and notes, open another document into tabs,
 * close tabs, or toggle the persistent Tabs Bar.
 */
@Composable
private fun HeaderDocumentTabSwitcher(
    state: EditorUiState,
    context: Context,
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val activeMeta = state.noteMeta
    val activeTitle = activeMeta?.title?.ifBlank { tr("Untitled") } ?: tr("Document")
    val isPdf = activeMeta?.isPdfDocument == true
    val openCount = state.openTabs.size.coerceAtLeast(if (activeMeta != null) 1 else 0)
    val openIds = remember(state.openTabs) { state.openTabs.mapTo(HashSet()) { it.id } }
    val otherRecent = remember(state.allActiveNotes, openIds) {
        state.allActiveNotes.filter { it.id !in openIds }.take(6)
    }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(14.dp),
            color = if (colors.isDark) Color(0xFF2B2B30) else Color(0xFFEEF1F6),
            border = BorderStroke(
                width = if (expanded) 1.dp else 0.75.dp,
                color = if (expanded) colors.accentBlue else colors.pillBorder,
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (isPdf) LucideIcons.FileText else LucideIcons.NotebookPen,
                    contentDescription = null,
                    tint = if (isPdf) Color(0xFFE57373) else colors.accentBlue,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = activeTitle,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (openCount > 1) {
                    Surface(
                        shape = CircleShape,
                        color = colors.accentBlue.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "$openCount",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.accentBlue,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Icon(
                    imageVector = LucideIcons.ChevronDown,
                    contentDescription = tr("Switch Document"),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfacePopover,
            modifier = Modifier
                .widthIn(min = 230.dp, max = 300.dp)
                .heightIn(max = 380.dp),
        ) {
            Text(
                text = tr("Open Documents"),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
            state.openTabs.forEach { tab ->
                val isActive = tab.id == activeMeta?.id
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = if (tab.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                                contentDescription = null,
                                tint = when {
                                    isActive -> colors.accentBlue
                                    tab.isPdfDocument -> Color(0xFFE57373)
                                    else -> colors.textSecondary
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            if (tab.isLocked) {
                                Icon(
                                    imageVector = LucideIcons.Lock,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = tab.title.ifBlank { tr("Untitled") },
                                fontSize = 13.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isActive) colors.accentBlue else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            if (state.openTabs.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            viewModel.closeTab(
                                                tabNoteId = tab.id,
                                                onSwitchToNote = { nextTab ->
                                                    openOtherNoteWithLockCheck(context, viewModel, nextTab.id, nextTab.title) {
                                                        viewModel.loadNote(nextTab.id)
                                                    }
                                                },
                                                onNoTabsRemaining = onBack,
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.X,
                                        contentDescription = tr("Close Tab"),
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        if (!isActive) {
                            openOtherNoteWithLockCheck(context, viewModel, tab.id, tab.title) {
                                viewModel.loadNote(tab.id)
                            }
                        }
                    },
                )
            }

            if (otherRecent.isNotEmpty()) {
                HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = tr("Other Documents"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                otherRecent.forEach { doc ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = if (doc.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                                    contentDescription = null,
                                    tint = if (doc.isPdfDocument) Color(0xFFE57373) else colors.textSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = doc.title.ifBlank { tr("Untitled") },
                                    fontSize = 13.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            openOtherNoteWithLockCheck(context, viewModel, doc.id, doc.title) {
                                viewModel.loadNote(doc.id)
                            }
                        },
                    )
                }
            }

            HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = {
                    Text(
                        text = tr(if (state.settings.showTabsBar) "Hide Tabs Bar" else "Show Tabs Bar"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentBlue,
                    )
                },
                onClick = {
                    expanded = false
                    viewModel.toggleTabsBar()
                },
            )
        }
    }
}

/**
 * Primary live document canvas pane with inline rich-element overlays, region capture,
 * long-press paste menu, PDF text selection overlay, internal link back pill, and draggable page handle.
 */
@Composable
internal fun EditorPrimaryCanvasPane(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    context: Context,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    DisposableEffect(viewModel, ui.canvasRef) {
        val canvas = ui.canvasRef
        if (canvas != null) {
            viewModel.onRichElementsMutatedListener = { pid, before, after, coalesceKey ->
                canvas.recordExternalRichMutation(pid, before, after, coalesceKey)
            }
        }
        onDispose {
            if (canvas != null && viewModel.onRichElementsMutatedListener != null) {
                viewModel.onRichElementsMutatedListener = null
            }
        }
    }
    Box(
        modifier = modifier.onSizeChanged { ui.canvasBoxSize = it },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                FossNotesCanvasView(ctx).also { view ->
                    ui.canvasRef = view
                    view.pdfPageBitmapProvider = { pdfIdx -> viewModel.getPdfPageBitmap(pdfIdx) }
                    view.pagePdfBitmapProvider = { page -> viewModel.getPdfPageBitmapForPage(page) }
                    view.pdfZoomTileProvider = { page -> viewModel.getPdfZoomTileForPage(page) }
                    view.callbacks = object : FossNotesCanvasView.Callbacks {
                        override fun onStrokesChanged(delta: MutationDelta) = viewModel.persistStrokesDelta(delta)
                        override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = viewModel.onHistoryStateChanged(canUndo, canRedo)
                        override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onCurrentPageChanged(pageIndex)
                        override fun onSelectionChanged(selectedCount: Int) = viewModel.onSelectionChanged(selectedCount)
                        override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
                            ui.viewportZoom = zoom
                            ui.canvasViewportTick++
                            viewModel.onViewportChanged(pageIndex, zoom, offsetX, offsetY)
                        }

                        override fun onPdfZoomTileNeeded(
                            page: PageModel,
                            normLeft: Float,
                            normTop: Float,
                            normRight: Float,
                            normBottom: Float,
                            tileWidthPx: Int,
                            tileHeightPx: Int,
                            zoom: Float,
                        ) {
                            viewModel.requestPdfZoomTile(
                                page = page,
                                normLeft = normLeft,
                                normTop = normTop,
                                normRight = normRight,
                                normBottom = normBottom,
                                tileWidthPx = tileWidthPx,
                                tileHeightPx = tileHeightPx,
                                zoom = zoom,
                            )
                        }

                        override fun onInfinitePannedAwayChanged(pannedAway: Boolean) {
                            ui.infinitePannedAway = pannedAway
                        }

                        override fun onMiniMapPositionChanged(position: MiniMapPosition) {
                            viewModel.setMiniMapPosition(position)
                        }

                        override fun onEraserStrokeCompleted() {
                            viewModel.onEraserGestureFinished()
                        }

                        override fun onStylusButtonTrigger(action: StylusButtonAction) {
                            viewModel.onStylusButtonTrigger(action)
                        }

                        override fun onSwipeUpAddPage() {
                            viewModel.addPage { idx -> view.jumpToPage(idx) }
                        }

                        override fun onShapeCreated(shape: ShapeItem) = viewModel.saveShape(shape, recordUndo = false)
                        override fun onShapeUpdated(shape: ShapeItem) = viewModel.saveShape(shape, recordUndo = false)
                        override fun onStudyTapeToggled(shape: ShapeItem) = viewModel.saveShape(shape, recordUndo = false)
                        override fun onTapPlaceTextBox(pageId: String, pageX: Float, pageY: Float) {
                            val currentState = viewModel.uiState.value
                            val now = System.currentTimeMillis()
                            val targetPage = currentState.pages.firstOrNull { it.id == pageId }
                            val invPol = targetPage?.let {
                                PaperStylePainter.resolvePageInversion(
                                    it,
                                    currentState.settings.effectiveCanvasInversionMode(),
                                    currentState.settings.effectivePdfInversionMode(),
                                )
                            }
                            val onDark = invPol?.isDarkBackground == true
                            val defaultTextColor = if (onDark) 0xFFF2F2F4.toInt() else 0xFF1A1C1E.toInt()
                            val fresh = TextBoxItem(
                                id = UUID.randomUUID().toString(),
                                pageId = pageId,
                                layerId = currentState.activeLayerId,
                                text = "",
                                x = pageX,
                                y = pageY,
                                textColorArgb = defaultTextColor,
                                fontFamily = currentState.settings.lastUsedFontFamily,
                                createdAt = now,
                                modifiedAt = now,
                                drawnOnDark = onDark,
                            )
                            viewModel.saveTextBox(fresh)
                            view.upsertAndSelectRichElement(textBox = fresh)
                            ui.inlineTableCell = null
                            ui.inlineTextBoxId = fresh.id
                        }

                        override fun onTextBoxTapped(item: TextBoxItem) {
                            if (item.attachmentFilePath.isNotBlank()) {
                                val f = File(item.attachmentFilePath)
                                if (f.exists()) {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, item.attachmentMimeType.ifBlank { "*/*" })
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(openIntent, "Open Attached File"))
                                    }.onFailure {
                                        viewModel.showStatusMessage("No app available to open this file")
                                    }
                                    return
                                }
                            }
                            if (ui.selectedRichKind == SelectedRichKind.TEXT_BOX && ui.selectedRichId == item.id) {
                                if (!item.isLocked) {
                                    ui.inlineTableCell = null
                                    ui.inlineTextBoxId = item.id
                                }
                            } else {
                                view.selectRichElement(SelectedRichKind.TEXT_BOX, item.pageId, item.id)
                                if (!item.isLocked && viewModel.uiState.value.activeTool == ToolKind.TEXT_BOX) {
                                    ui.inlineTableCell = null
                                    ui.inlineTextBoxId = item.id
                                }
                            }
                        }

                        override fun onTextBoxUpdated(item: TextBoxItem) {
                            viewModel.saveTextBox(item, recordUndo = false)
                        }

                        override fun onTableCellTapped(item: TableItem, row: Int, col: Int) {
                            if (!item.isLocked) {
                                ui.inlineTextBoxId = null
                                ui.inlineTableCell = Triple(item.id, row, col)
                                ui.showTableMoveTooltip = false
                            }
                        }

                        override fun onTableTapped(item: TableItem) {
                            if (ui.selectedRichKind != SelectedRichKind.TABLE || ui.selectedRichId != item.id) {
                                view.selectRichElement(SelectedRichKind.TABLE, item.pageId, item.id)
                                ui.showTableMoveTooltip = true
                            }
                        }

                        override fun onTableUpdated(item: TableItem) {
                            viewModel.saveTable(item, recordUndo = false)
                        }

                        override fun onImageTapped(item: ImageItem) {
                            view.selectRichElement(SelectedRichKind.IMAGE, item.pageId, item.id)
                        }

                        override fun onImageUpdated(item: ImageItem) {
                            viewModel.saveImage(item, recordUndo = false)
                        }

                        override fun onRichElementSelected(
                            kind: SelectedRichKind?,
                            pageId: String?,
                            elementId: String?,
                            screenBounds: RectF?,
                        ) {
                            ui.selectedRichKind = kind
                            ui.selectedRichPageId = pageId
                            ui.selectedRichId = elementId
                            ui.selectedRichBounds = screenBounds
                            ui.viewportZoom = view.getViewportZoom()
                            ui.canvasViewportTick++
                            if (ui.inlineTextBoxId != null && (kind != SelectedRichKind.TEXT_BOX || elementId != ui.inlineTextBoxId)) {
                                ui.inlineTextBoxId = null
                            }
                            if (ui.inlineTableCell != null && (kind != SelectedRichKind.TABLE || elementId != ui.inlineTableCell?.first)) {
                                ui.inlineTableCell = null
                            }
                            if (kind == null) {
                                keyboardController?.hide()
                            }
                        }

                        override fun onRichElementsBatchUpdated(
                            pageId: String,
                            shapes: List<ShapeItem>,
                            textBoxes: List<TextBoxItem>,
                            images: List<ImageItem>,
                        ) {
                            viewModel.saveRichElementsBatch(pageId, shapes, textBoxes, images, recordUndo = false)
                        }

                        override fun onRichElementsBatchCreated(
                            pageId: String,
                            shapes: List<ShapeItem>,
                            textBoxes: List<TextBoxItem>,
                            images: List<ImageItem>,
                        ) {
                            viewModel.saveRichElementsBatch(pageId, shapes, textBoxes, images, recordUndo = false)
                        }

                        override fun onRichElementsBatchDeleted(
                            pageId: String,
                            shapeIds: Set<String>,
                            textBoxIds: Set<String>,
                            imageIds: Set<String>,
                        ) {
                            viewModel.deleteRichElementsBatch(pageId, shapeIds, textBoxIds, imageIds, recordUndo = false)
                        }

                        override fun onPageRichElementsReplaced(pageId: String, rich: PageRichElements) {
                            viewModel.replacePageRichElementsAndSyncDb(pageId, rich)
                        }

                        override fun onRichElementCreatedFromPaste(
                            pageId: String,
                            textBox: TextBoxItem?,
                            table: TableItem?,
                            image: ImageItem?,
                        ) {
                            textBox?.let { viewModel.saveTextBox(it, recordUndo = false) }
                            table?.let { viewModel.saveTable(it, recordUndo = false) }
                            image?.let { viewModel.saveImage(it, recordUndo = false) }
                        }

                        override fun onTryFollowPdfLink(pageId: String, pageX: Float, pageY: Float): Boolean {
                            val targetIdx = viewModel.tryFollowInternalPdfLink(pageId, pageX, pageY) ?: return false
                            view.jumpToPage(targetIdx)
                            return true
                        }

                        override fun onPageLongPressed(
                            pageId: String,
                            pageX: Float,
                            pageY: Float,
                            screenX: Float,
                            screenY: Float,
                        ) {
                            viewModel.trySelectPdfWordAt(pageId, pageX, pageY, isSecondaryPane = false) {
                                if (!viewModel.uiState.value.readingMode) {
                                    ui.longPressAnchor = LongPressAnchor(pageId, pageX, pageY, screenX, screenY)
                                }
                            }
                        }

                        override fun onSyncedStrokeTapped(offsetMs: Long) {
                            if (viewModel.uiState.value.playingAudioId != null) {
                                viewModel.seekAudio(offsetMs)
                            }
                        }

                        override fun onDualLinkTapped(item: DualLinkItem) {
                            val currentState = viewModel.uiState.value
                            if (item.sourceNoteId == currentState.noteMeta?.id) {
                                val idx = currentState.pages.indexOfFirst { it.id == item.sourcePageId }
                                if (idx >= 0) view.jumpToPage(idx)
                            } else {
                                openOtherNoteWithLockCheck(context, viewModel, item.sourceNoteId, item.label.ifBlank { "Linked Note" }) {
                                    viewModel.loadNote(item.sourceNoteId)
                                }
                            }
                        }

                        override fun onAnnotationCreated(quote: QuoteMarkupItem) = viewModel.saveQuote(quote)
                        override fun onDeleteShape(shapeId: String) = viewModel.deleteShape(shapeId, recordUndo = false)
                        override fun onDeleteQuote(quoteId: String) = viewModel.deleteQuote(quoteId, recordUndo = false)

                        override fun onRegionSnipped(pageId: String, pageRect: Rect2D, croppedBitmap: Bitmap?, isCircleToAsk: Boolean) {
                            viewModel.onRegionSnipped(pageId, pageRect, croppedBitmap, isCircleToAsk)
                            if (isCircleToAsk) {
                                ui.aiSheetInitialTab = 0
                                ui.showAiSheet = true
                            }
                        }
                    }
                }
            },
            update = { view ->
                val meta = state.noteMeta ?: return@AndroidView
                val content = state.content ?: return@AndroidView
                view.bindDocument(
                    noteId = meta.id,
                    newPages = state.pages,
                    newLayers = state.layers,
                    newActiveLayerId = state.activeLayerId,
                    newStrokes = state.initialStrokesByPage,
                    newRichElements = state.richElementsByPage,
                    unbounded = content.unboundedNote,
                    savedPageIndex = content.savedPageIndex,
                    savedZoom = content.zoom,
                    savedOffsetX = content.offsetX,
                    savedOffsetY = content.offsetY,
                )
                val preset = state.activePreset
                val hlPreset = state.presets.firstOrNull { it.toolKind == ToolKind.HIGHLIGHTER }
                view.setToolState(
                    toolKind = state.activeTool,
                    colorArgb = preset?.activeColorArgb ?: 0xFF000000.toInt(),
                    brushSize = preset?.activeWidth ?: 4f,
                    newEraserMode = state.settings.eraserMode,
                    newEraseHighlighterOnly = state.settings.eraseHighlighterOnly,
                    newEraserRadiusPx = state.settings.eraserRadiusPx,
                    shapeKind = state.activeShapeKind,
                    annotationKind = state.activeAnnotationKind,
                    annotationColorArgb = state.activeAnnotationColorArgb,
                    newEraseTapeOnly = state.settings.eraseTapeOnly,
                    newHoldToErase = state.settings.holdToErase,
                    newHoldToEraseSensitivity = state.settings.holdToEraseSensitivity,
                    newScribbleToErase = state.settings.scribbleToErase,
                    newStrokeLineStyle = state.settings.strokeLineStyle,
                    newPressureSensitivity = state.settings.fountainPressureSensitivity,
                    newInkFlow = state.settings.fountainInkFlow,
                    newStrokeStability = state.settings.strokeStability,
                    newCalligraphyNibAngleDeg = state.settings.calligraphyNibAngleDeg,
                    newCalligraphyNibWidthRatio = state.settings.calligraphyNibWidthRatio,
                    newPencilMode = state.settings.pencilMode,
                    newHighlighterTipStyle = state.settings.highlighterTipStyle,
                    newHighlighterStraightLine = state.settings.highlighterStraightLine,
                    newAutoShapeRecognition = state.settings.autoShapeRecognition,
                    newLassoMode = state.settings.lassoMode,
                    newLassoIncludeShapes = state.settings.lassoIncludeShapes,
                    newLassoIncludeTextBoxes = state.settings.lassoIncludeTextBoxes,
                    newLassoIncludeImages = state.settings.lassoIncludeImages,
                    newShapeLineStyle = state.settings.shapeLineStyle,
                    newShapeFillEnabled = state.settings.shapeFillEnabled,
                    newShapeStrokeWidth = state.settings.shapeStrokeWidth,
                    newStudyTapeColorArgb = state.settings.studyTapeColorArgb,
                    newHighlighterPresetColorArgb = hlPreset?.activeColorArgb ?: 0x66FFEB3B,
                    newHighlighterPresetSize = hlPreset?.activeWidth ?: 16f,
                    newLaserMode = state.settings.laserMode,
                    newLaserColorArgb = state.settings.laserColorArgb,
                    newLaserFadeSeconds = state.settings.laserFadeSeconds,
                )
                view.setEditorOptions(
                    darkInversion = state.settings.darkCanvasInversion,
                    stylusOnly = state.settings.stylusOnlyMode,
                    undoGestureEnabled = state.settings.undoGestureEnabled,
                    readingMode = state.readingMode,
                    freeMovingPage = state.settings.freeMovingPage,
                    dragResistance = state.settings.dragResistance,
                    adaptiveStrokeWidth = state.settings.adaptiveStrokeWidth,
                    swipeUpToAddPage = state.settings.addPageMode == AddPageMode.SWIPE_UP,
                    showMiniMap = state.settings.showMiniMap,
                    canvasInversionMode = state.settings.effectiveCanvasInversionMode(),
                    pdfInversionMode = state.settings.effectivePdfInversionMode(),
                    miniMapPosition = state.settings.miniMapPosition,
                    stylusButtonAction = state.settings.stylusButtonAction,
                    stylusSecondaryButtonAction = state.settings.stylusSecondaryButtonAction,
                )
                view.setRulerVisible(state.rulerVisible)
            },
        )

        InlineOnDocumentRichOverlays(
            state = state,
            viewModel = viewModel,
            canvasRef = ui.canvasRef,
            canvasBoxSize = ui.canvasBoxSize,
            viewportZoom = ui.viewportZoom,
            canvasViewportTick = ui.canvasViewportTick,
            selectedRichKind = ui.selectedRichKind,
            selectedRichPageId = ui.selectedRichPageId,
            selectedRichId = ui.selectedRichId,
            selectedRichBounds = ui.selectedRichBounds,
            inlineTextBoxId = ui.inlineTextBoxId,
            inlineTableCell = ui.inlineTableCell,
            onInlineTableCellChanged = { ui.inlineTableCell = it },
            onCropImage = { ui.croppingImage = it },
        )

        // In-Canvas Region Screenshot/Capture Overlay (1:1 aligned with canvas viewport!)
        if (ui.showScreenCropOverlay) {
            InCanvasRegionCaptureOverlay(
                onCaptureRect = { norm ->
                    val full = ui.canvasRef?.captureCurrentViewportBitmap() ?: return@InCanvasRegionCaptureOverlay null
                    val cropped = cropBitmapWithNormRect(full, norm)
                    full.recycle()
                    cropped
                },
                onCaptureLasso = { pts ->
                    val full = ui.canvasRef?.captureCurrentViewportBitmap() ?: return@InCanvasRegionCaptureOverlay null
                    val cropped = cropBitmapWithLasso(full, pts)
                    full.recycle()
                    cropped
                },
                onInsertOntoPage = { bmp ->
                    val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
                    viewModel.insertBitmapAsImage(
                        bitmap = bmp,
                        label = "Region Capture",
                        pageIdOverride = viewCenter?.first,
                        pageX = viewCenter?.second?.x,
                        pageY = viewCenter?.second?.y,
                    ) { img ->
                        ui.canvasRef?.upsertAndSelectRichElement(image = img)
                    }
                },
                onCopyToClipboard = { bmp -> viewModel.copyBitmapToSystemClipboard(bmp) },
                onSaveAsSticker = { bmp -> viewModel.saveBitmapAsCustomSticker(bmp, "Capture") },
                onSaveToAlbum = { bmp -> viewModel.saveBitmapToAlbum(bmp, "FossNotes_Capture") },
                onRequestOverOtherApps = {
                    ui.showScreenCropOverlay = false
                    ui.showOverlayRationale = true
                },
                onCancel = { ui.showScreenCropOverlay = false },
            )
        }

        // Long-Press Paste & Quick-Insert Popup anchored at exact press point
        ui.longPressAnchor?.let { anchor ->
            val inAppClip = CanvasClipboardStore.current
            val sysImgUri = remember(anchor) { readSystemClipboardImageUri(context) }
            val sysText = remember(anchor) { readSystemClipboardText(context) }
            val pasteLabel = when {
                inAppClip is CanvasClipboardPayload.LassoGroupPayload -> "Paste Selection"
                inAppClip is CanvasClipboardPayload.TextBoxPayload -> "Paste Text Box"
                inAppClip is CanvasClipboardPayload.TablePayload -> "Paste Table"
                inAppClip is CanvasClipboardPayload.ImagePayload -> "Paste Image"
                sysImgUri != null -> "Paste Image"
                sysText != null -> "Paste Text"
                else -> null
            }
            // Dismiss scrim inside canvas box
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { ui.longPressAnchor = null },
            )
            val pxX = (anchor.screenX - 180f).takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(16) ?: 16
            val pxY = (anchor.screenY - 96f).takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(16) ?: 16
            LongPressPastePopup(
                pasteLabel = pasteLabel,
                onPaste = {
                    when {
                        inAppClip != null -> {
                            ui.canvasRef?.pasteClipboardAt(anchor.pageId, anchor.pageX, anchor.pageY)
                            viewModel.showStatusMessage("Pasted onto page")
                        }
                        sysImgUri != null -> {
                            viewModel.insertImageFromUri(
                                uri = sysImgUri,
                                pageIdOverride = anchor.pageId,
                                pageX = anchor.pageX,
                                pageY = anchor.pageY,
                                onInserted = { img ->
                                    ui.canvasRef?.upsertAndSelectRichElement(image = img)
                                },
                            )
                        }
                        sysText != null -> {
                            val now = System.currentTimeMillis()
                            val isInfinite2D = state.pages.firstOrNull()?.paperSpec?.isUnbounded == true
                            val targetPage = state.pages.firstOrNull { it.id == anchor.pageId }
                            val invPol = targetPage?.let {
                                PaperStylePainter.resolvePageInversion(
                                    it,
                                    state.settings.effectiveCanvasInversionMode(),
                                    state.settings.effectivePdfInversionMode(),
                                )
                            }
                            val onDark = invPol?.isDarkBackground == true
                            val defaultTextColor = if (onDark) 0xFFF2F2F4.toInt() else 0xFF1A1C1E.toInt()
                            val tb = TextBoxItem(
                                id = UUID.randomUUID().toString(),
                                pageId = anchor.pageId,
                                layerId = state.activeLayerId,
                                text = sysText,
                                x = if (isInfinite2D) anchor.pageX - 160f else (anchor.pageX - 160f).coerceAtLeast(20f),
                                y = if (isInfinite2D) anchor.pageY - 50f else (anchor.pageY - 50f).coerceAtLeast(20f),
                                width = 420f,
                                height = 140f,
                                textColorArgb = defaultTextColor,
                                fontFamily = state.settings.lastUsedFontFamily,
                                createdAt = now,
                                modifiedAt = now,
                                drawnOnDark = onDark,
                            )
                            viewModel.saveTextBox(tb)
                            ui.canvasRef?.upsertAndSelectRichElement(textBox = tb)
                            ui.inlineTableCell = null
                            ui.inlineTextBoxId = tb.id
                        }
                    }
                },
                onInsertTextBox = {
                    val now = System.currentTimeMillis()
                    val targetPage = state.pages.firstOrNull { it.id == anchor.pageId }
                    val invPol = targetPage?.let {
                        PaperStylePainter.resolvePageInversion(
                            it,
                            state.settings.effectiveCanvasInversionMode(),
                            state.settings.effectivePdfInversionMode(),
                        )
                    }
                    val onDark = invPol?.isDarkBackground == true
                    val defaultTextColor = if (onDark) 0xFFF2F2F4.toInt() else 0xFF1A1C1E.toInt()
                    val tb = TextBoxItem(
                        id = UUID.randomUUID().toString(),
                        pageId = anchor.pageId,
                        layerId = state.activeLayerId,
                        text = "",
                        x = anchor.pageX,
                        y = anchor.pageY,
                        textColorArgb = defaultTextColor,
                        fontFamily = state.settings.lastUsedFontFamily,
                        createdAt = now,
                        modifiedAt = now,
                        drawnOnDark = onDark,
                    )
                    viewModel.saveTextBox(tb)
                    ui.canvasRef?.upsertAndSelectRichElement(textBox = tb)
                    ui.inlineTableCell = null
                    ui.inlineTextBoxId = tb.id
                },
                onInsertImage = {
                    ui.hasMediaPermission = checkMediaImagesPermission(context)
                    if (ui.hasMediaPermission) {
                        ui.showImageInsertSheet = true
                    } else {
                        ui.showStorageRationale = true
                    }
                },
                onInsertSticker = { ui.showStickerPicker = true },
                onDismiss = { ui.longPressAnchor = null },
                modifier = Modifier.offset { IntOffset(pxX, pxY) },
            )
        }

        // Primary Pane PDF Text Selection Overlay (Ask AI, Highlight, Underline, Copy, Translate, Dictionary)
        val primarySelection = state.activePdfTextSelection?.takeIf { !it.isSecondaryPane }
        val primarySelPage = primarySelection?.let { sel -> state.pages.firstOrNull { it.id == sel.pageId } }
        if (primarySelection != null && primarySelPage != null) {
            val pageOneBased = state.pages.indexOfFirst { it.id == primarySelPage.id }.takeIf { it >= 0 }?.plus(1)
            PdfTextSelectionOverlay(
                selection = primarySelection,
                page = primarySelPage,
                canvasView = ui.canvasRef,
                canvasBoxSize = ui.canvasBoxSize,
                viewportTick = ui.canvasViewportTick,
                onUpdateRange = viewModel::updatePdfTextSelectionRange,
                onExpandLine = viewModel::expandPdfTextSelectionToLine,
                onExpandSentence = viewModel::expandPdfTextSelectionToSentence,
                onAskAi = { txt ->
                    viewModel.attachSelectedTextToAiChat(txt, pageOneBased)
                    ui.aiSheetInitialTab = 0
                    ui.showAiSheet = true
                },
                onHighlight = { viewModel.markupActivePdfSelection(QuoteMarkupKind.HIGHLIGHT, 0x66FFEB3B) },
                onUnderline = { viewModel.markupActivePdfSelection(QuoteMarkupKind.UNDERLINE, 0xFF3E7BFA.toInt()) },
                onCopy = { txt ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", txt))
                    viewModel.clearPdfTextSelection()
                    viewModel.showStatusMessage("Copied to clipboard")
                },
                onTranslate = { txt ->
                    ui.wordStudyInitialText = txt
                    ui.wordStudyAutoTranslate = true
                    viewModel.clearPdfTextSelection()
                    ui.showWordStudyDialog = true
                },
                onDictionary = { txt ->
                    ui.wordStudyInitialText = txt
                    ui.wordStudyAutoTranslate = false
                    viewModel.clearPdfTextSelection()
                    ui.showWordStudyDialog = true
                },
                onDismiss = viewModel::clearPdfTextSelection,
            )
        }

        // Brief "← Back to p. X" pill after following an internal PDF link
        state.linkBackJumpPageIndex?.let { returnIdx ->
            InternalPdfLinkBackPill(
                returnPageIndex = returnIdx,
                onJumpBack = { idx ->
                    ui.canvasRef?.jumpToPage(idx)
                    viewModel.clearLinkBackJump()
                },
                onDismiss = viewModel::clearLinkBackJump,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp),
            )
        }

        // Primary Pane Independent Draggable Page / Vertical-Infinite Scroll Handle
        // (Horizontal Split -> Left edge to avoid center divider; Vertical Split -> Right edge)
        val isVerticalInfinite = state.pages.firstOrNull()?.paperSpec?.isVerticalScroll == true
        val isLeftScrollEdge = when {
            state.splitScreenEnabled && state.splitOrientation == SplitOrientation.HORIZONTAL -> true
            state.splitScreenEnabled -> false
            else -> state.settings.pageNumberPosition == PageNumberPosition.REVERSED
        }
        if (state.content?.unboundedNote == false &&
            state.pages.isNotEmpty() &&
            state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
        ) {
            DraggablePageScrollHandle(
                currentPageIndex = state.currentPageIndex,
                totalPages = state.pages.size,
                isLeftEdge = isLeftScrollEdge,
                isActivelyScrolling = ui.showPageBadge,
                onJumpToPage = { idx -> ui.canvasRef?.jumpToPage(idx) },
                onOpenOverview = {
                    ui.overviewInitialTab = OverviewTab.PAGES
                    ui.showOverviewSheet = true
                },
                onDoubleTapGoToPage = { ui.showGoToPageDialog = true },
                modifier = Modifier
                    .align(if (isLeftScrollEdge) Alignment.CenterStart else Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        top = if (state.splitScreenEnabled) 24.dp else 64.dp,
                        bottom = if (state.splitScreenEnabled) 24.dp else 72.dp,
                    ),
            )
        } else if (isVerticalInfinite &&
            state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
        ) {
            val (topWorldY, vhWorld, contentBottomWorldY) = remember(ui.canvasViewportTick, state.richElementsByPage) {
                ui.canvasRef?.getVerticalScrollMetrics() ?: Triple(0f, 1200f, 2400f)
            }
            DraggableVerticalInfiniteScrollHandle(
                topWorldY = topWorldY,
                viewportHeightWorld = vhWorld,
                contentBottomWorldY = contentBottomWorldY,
                isLeftEdge = isLeftScrollEdge,
                isActivelyScrolling = ui.showPageBadge,
                onScrollToWorldY = { wy -> ui.canvasRef?.scrollToVerticalWorldY(wy) },
                modifier = Modifier
                    .align(if (isLeftScrollEdge) Alignment.CenterStart else Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        top = if (state.splitScreenEnabled) 24.dp else 64.dp,
                        bottom = if (state.splitScreenEnabled) 24.dp else 72.dp,
                    ),
            )
        }
    }
}

/**
 * Floating on-canvas controls layered over the workspace box: contextual tool hints,
 * movable Pen Box dock, recenter pill, focus/reading exit pill, pending snip bar,
 * lasso selection bar, bottom rich formatting bars, and floating audio recorder/player.
 */
@Composable
internal fun BoxScope.EditorFloatingOverlaysLayer(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    launchers: EditorActivityLaunchers,
    context: Context,
    viewModel: EditorViewModel,
    isLandscape: Boolean,
    penDockExpanded: Boolean,
    onSetPenDockExpanded: (Boolean) -> Unit,
) {
    val colors = NoteinTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current

    // Top clearance below Portrait FloatingPillCoreToolbar (+ optional QuickPenFavoritesStrip)
    val topBarClearanceDp = when {
        state.focusMode || isLandscape -> 10.dp
        state.favoritePresets.isNotEmpty() -> 98.dp
        else -> 64.dp
    }

    // Contextual on-canvas tool hints: positioned below top bar, auto-dismiss after 2.8s, and dismiss on tap
    val canvasHint = when (state.activeTool) {
        ToolKind.TEXT_BOX -> tr("Tap to insert text · Long-press page to paste")
        ToolKind.SHAPE -> tr("Long-press with one finger to select shape")
        ToolKind.LASSO -> "${tr("Lasso")} (${tr(state.settings.lassoMode.displayName)})"
        ToolKind.LASER -> "${tr("Laser Pointer")} (${tr(state.settings.laserMode.displayName)})"
        else -> null
    }
    var hintDismissed by remember(state.activeTool, state.settings.laserMode, state.settings.lassoMode) {
        mutableStateOf(false)
    }
    LaunchedEffect(canvasHint, state.activeTool, state.settings.laserMode, state.settings.lassoMode) {
        if (canvasHint != null) {
            hintDismissed = false
            delay(2800L)
            hintDismissed = true
        }
    }
    if (canvasHint != null && !hintDismissed && !state.focusMode && !state.readingMode) {
        Surface(
            onClick = { hintDismissed = true },
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topBarClearanceDp, start = 16.dp, end = 16.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = canvasHint,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = tr("Dismiss"),
                    tint = colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }

    // Floating Left-Side Collapsible Vertical Tool Dock & Popovers
    if (!state.focusMode && !state.readingMode && !state.isLoading && state.noteMeta != null) {
        val popoverCallbacks = remember(viewModel, ui.canvasRef, state.currentPage) {
            ToolPopoverCallbacks(
                onSelectColor = viewModel::updateActivePresetColor,
                onSelectWidth = viewModel::updateActivePresetWidth,
                onSetStrokeLineStyle = viewModel::setStrokeLineStyle,
                onSetFountainPressure = viewModel::setFountainPressureSensitivity,
                onSetFountainInkFlow = viewModel::setFountainInkFlow,
                onSetStrokeStability = viewModel::setStrokeStability,
                onSetCalligraphyNibAngle = viewModel::setCalligraphyNibAngle,
                onSetCalligraphyNibWidth = viewModel::setCalligraphyNibWidth,
                onSetPencilMode = viewModel::setPencilMode,
                onSetHighlighterTipStyle = viewModel::setHighlighterTipStyle,
                onToggleHighlighterStraightLine = viewModel::toggleHighlighterStraightLine,
                onToggleAutoShapeRecognition = viewModel::toggleAutoShapeRecognition,
                onSetEraserMode = viewModel::setEraserMode,
                onSetEraserRadius = viewModel::setEraserRadius,
                onToggleEraseHighlighterOnly = viewModel::toggleEraseHighlighterOnly,
                onToggleEraseTapeOnly = viewModel::toggleEraseTapeOnly,
                onToggleHoldToErase = viewModel::toggleHoldToErase,
                onSetHoldToEraseSensitivity = viewModel::setHoldToEraseSensitivity,
                onToggleScribbleToErase = viewModel::toggleScribbleToErase,
                onClearCurrentPage = {
                    val pageId = viewModel.uiState.value.currentPage?.id ?: return@ToolPopoverCallbacks
                    val canvas = ui.canvasRef
                    if (canvas != null) {
                        canvas.clearPageAllContent(pageId)
                        viewModel.showStatusMessage("Cleared current page")
                    } else {
                        viewModel.clearPageRichElements(pageId)
                    }
                },
                onSetLassoMode = viewModel::setLassoMode,
                onToggleLassoIncludeShapes = viewModel::toggleLassoIncludeShapes,
                onToggleLassoIncludeTextBoxes = viewModel::toggleLassoIncludeTextBoxes,
                onToggleLassoIncludeImages = viewModel::toggleLassoIncludeImages,
                onSelectShapeKind = viewModel::selectShapeKind,
                onSetShapeLineStyle = viewModel::setShapeLineStyle,
                onToggleShapeFillEnabled = viewModel::toggleShapeFillEnabled,
                onSetShapeStrokeWidth = viewModel::setShapeStrokeWidth,
                onToggleFavoriteTool = viewModel::toggleFavoriteTool,
                onPinFavoriteBrushPreset = viewModel::pinCurrentBrushAsFavorite,
                onSaveCustomColor = viewModel::addCustomPaletteColor,
                onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                onSetLaserMode = viewModel::setLaserMode,
                onSetLaserColor = viewModel::setLaserColor,
                onSetLaserFadeSeconds = viewModel::setLaserFadeSeconds,
                onSetStudyTapeColor = viewModel::setStudyTapeColor,
                onSelectQuickColor = viewModel::selectQuickColor,
                onUpdateQuickColorSlot = viewModel::updateQuickColorSlot,
                onResetQuickColors = viewModel::resetQuickColors,
                onToggleEraserAutoReturn = viewModel::toggleEraserAutoReturn,
            )
        }
        CollapsiblePenBoxDock(
            state = state,
            expanded = penDockExpanded,
            onExpandedChange = onSetPenDockExpanded,
            onSelectTool = viewModel::selectTool,
            popoverCallbacks = popoverCallbacks,
            freeXFraction = state.settings.penDockFreeX,
            freeYFraction = state.settings.penDockFreeY,
            isHorizontal = state.settings.penDockHorizontal,
            onFreePositionChanged = { xFrac, yFrac, horiz ->
                viewModel.setPenDockFreePosition(xFrac, yFrac, horiz)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    // Floating Recenter / Fit Content pill for 2D Infinite & Vertical Scroll notes
    val firstPageSpec = state.pages.firstOrNull()?.paperSpec
    if (ui.infinitePannedAway && firstPageSpec?.isInfinite == true && !state.isLoading) {
        val miniAtBottomRight = state.settings.miniMapPosition == MiniMapPosition.BOTTOM_RIGHT ||
            state.settings.miniMapPosition == MiniMapPosition.BOTTOM
        val recenterBottomPad = if (firstPageSpec.isUnbounded && state.settings.showMiniMap && miniAtBottomRight) 168.dp else 24.dp
        Surface(
            onClick = { ui.canvasRef?.recenterInfiniteCanvas() },
            shape = RoundedCornerShape(20.dp),
            color = colors.surfacePopover.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.65f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = recenterBottomPad)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Default.CenterFocusStrong,
                    contentDescription = "Recenter",
                    tint = colors.accentBlue,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = tr(if (firstPageSpec.isVerticalScroll) "Back to Top" else "Fit Content"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
            }
        }
    }

    // Compact, freely repositionable Floating Reading / Focus Mode pill
    if (state.focusMode || state.readingMode) {
        FloatingReadingFocusPill(
            readingMode = state.readingMode,
            focusMode = state.focusMode,
            onOpenWordStudy = { ui.showWordStudyDialog = true },
            onExitReading = viewModel::toggleReadingMode,
            onExitFocus = viewModel::toggleFocusMode,
            modifier = Modifier.fillMaxSize(),
        )
    }

    // Pending Snip & Bidi-Link Floating Action Bar
    state.pendingSnip?.let {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(if (state.focusMode) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
                .padding(top = topBarClearanceDp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("Snip ready"), fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                TextButton(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = false) }) {
                    Text(tr("Insert Bidi-Link Here"), color = colors.accentBlue)
                }
                if (state.splitScreenEnabled) {
                    Button(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) }) {
                        Text(tr("Drop to Split Pane"))
                    }
                }
                IconButton(onClick = viewModel::clearPendingSnip) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel Snip", tint = colors.iconPrimary)
                }
            }
        }
    }

    // Upgraded Lasso Selection Floating Bar (Recolor+Opacity %, Duplicate, Copy, Cut, Save as Sticker, Delete)
    if (state.selectedStrokeCount > 0) {
        LassoFloatingBar(
            selectedCount = state.selectedStrokeCount,
            customColors = state.settings.customPaletteColors,
            onRecolor = { c -> ui.canvasRef?.recolorSelection(c) },
            onSaveCustomColor = viewModel::addCustomPaletteColor,
            onRemoveCustomColor = viewModel::removeCustomPaletteColor,
            onDuplicate = { ui.canvasRef?.duplicateSelection() },
            onCopy = {
                if (ui.canvasRef?.copySelectionToClipboard() == true) {
                    viewModel.showStatusMessage("Copied · Long-press page to paste")
                }
            },
            onCut = {
                if (ui.canvasRef?.cutSelectionToClipboard() == true) {
                    viewModel.showStatusMessage("Cut · Long-press page to paste")
                }
            },
            onSaveAsSticker = {
                val bmp = ui.canvasRef?.renderSelectionAsTransparentBitmap()
                if (bmp != null) {
                    viewModel.saveBitmapAsCustomSticker(bmp, "Ink Sticker")
                } else {
                    viewModel.showStatusMessage("Could not render selection as sticker")
                }
            },
            onDelete = { ui.canvasRef?.deleteSelection() },
            onClear = { ui.canvasRef?.clearSelection() },
            onBringToFront = {
                ui.canvasRef?.bringSelectionToFront()
                viewModel.showStatusMessage("Brought to front")
            },
            onSendToBack = {
                ui.canvasRef?.sendSelectionToBack()
                viewModel.showStatusMessage("Sent to back")
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(if (state.focusMode) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
                .padding(top = topBarClearanceDp, start = 12.dp, end = 12.dp),
        )
    }

    EditorRichBottomFormattingBars(
        state = state,
        viewModel = viewModel,
        canvasRef = ui.canvasRef,
        keyboardController = keyboardController,
        selectedRichKind = ui.selectedRichKind,
        selectedRichPageId = ui.selectedRichPageId,
        selectedRichId = ui.selectedRichId,
        inlineTextBoxId = ui.inlineTextBoxId,
        inlineTableCell = ui.inlineTableCell,
        showTableMoveTooltip = ui.showTableMoveTooltip,
        onInlineTextBoxIdChanged = { ui.inlineTextBoxId = it },
        onInlineTableCellChanged = { ui.inlineTableCell = it },
    )

    // Draggable Floating Audio Recording Pill Bar (Ready or Recording) / Playback Bar
    if (state.isRecordingAudio || ui.showAudioRecorderPill) {
        FloatingAudioRecordingBar(
            isRecording = state.isRecordingAudio,
            elapsedMs = state.recordingElapsedMs,
            onStartRecording = {
                val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    viewModel.startAudioRecording()
                } else {
                    launchers.launchMicPermission()
                }
            },
            onStop = {
                viewModel.toggleAudioRecording()
                ui.showAudioRecorderPill = false
            },
            onDismiss = {
                ui.showAudioRecorderPill = false
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        )
    } else {
        state.playingAudio?.let { activeAudio ->
            FloatingAudioPlayerBar(
                audio = activeAudio,
                positionMs = state.audioPositionMs,
                durationMs = state.audioDurationMs,
                isPaused = state.audioPaused,
                speed = state.audioPlaybackSpeed,
                inkSyncEnabled = state.settings.audioInkSyncEnabled,
                hasSyncedStrokes = state.activeAudioSyncMap.isNotEmpty(),
                onTogglePlayPause = viewModel::togglePauseResumeAudio,
                onSeekTo = viewModel::seekAudio,
                onSkipBy = viewModel::skipAudioBy,
                onSelectSpeed = viewModel::setAudioSpeed,
                onToggleInkSync = viewModel::toggleAudioInkSync,
                onRename = { newName -> viewModel.renameAudio(activeAudio, newName) },
                onJumpToPage = {
                    val idx = state.pages.indexOfFirst { it.id == activeAudio.pageId }
                    if (idx >= 0) ui.canvasRef?.jumpToPage(idx)
                },
                onShare = { shareAudioFile(context, viewModel, activeAudio) },
                onDelete = { viewModel.deleteAudio(activeAudio) },
                onClose = viewModel::stopAudioPlayback,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

private class PillCoordsRef(var value: LayoutCoordinates? = null)

/**
 * Compact, freely draggable Study/Reading & Focus Mode floating pill.
 * Starts neatly in the top-right corner and can be repositioned anywhere on screen.
 */
@Composable
private fun FloatingReadingFocusPill(
    readingMode: Boolean,
    focusMode: Boolean,
    onOpenWordStudy: () -> Unit,
    onExitReading: () -> Unit,
    onExitFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    var pillSize by remember { mutableStateOf(IntSize.Zero) }
    var xFrac by remember { mutableFloatStateOf(1f) }
    var yFrac by remember { mutableFloatStateOf(0f) }
    val containerRef = remember { PillCoordsRef() }
    val pillRef = remember { PillCoordsRef() }

    BoxWithConstraints(
        modifier = modifier
            .then(if (focusMode) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
            .navigationBarsPadding()
            .onGloballyPositioned { containerRef.value = it },
    ) {
        val padPx = with(density) { 10.dp.toPx() }
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val effW = pillSize.width.toFloat().coerceAtLeast(with(density) { 120.dp.toPx() })
        val effH = pillSize.height.toFloat().coerceAtLeast(with(density) { 34.dp.toPx() })
        val availX = (containerW - effW - padPx * 2f).coerceAtLeast(1f)
        val availY = (containerH - effH - padPx * 2f).coerceAtLeast(1f)
        val curX = padPx + xFrac.coerceIn(0f, 1f) * availX
        val curY = padPx + yFrac.coerceIn(0f, 1f) * availY
        val latestCurX by rememberUpdatedState(curX)
        val latestCurY by rememberUpdatedState(curY)
        val latestAvailX by rememberUpdatedState(availX)
        val latestAvailY by rememberUpdatedState(availY)

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surfacePopover.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 6.dp,
            modifier = Modifier
                .offset { IntOffset(curX.roundToInt(), curY.roundToInt()) }
                .onSizeChanged { pillSize = it }
                .onGloballyPositioned { pillRef.value = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cCoords = containerRef.value
                        val pCoords = pillRef.value
                        if (cCoords == null || pCoords == null || !cCoords.isAttached || !pCoords.isAttached) {
                            return@awaitEachGesture
                        }
                        val startInContainer = runCatching {
                            cCoords.localPositionOf(pCoords, down.position)
                        }.getOrNull() ?: return@awaitEachGesture
                        val startX = latestCurX
                        val startY = latestCurY
                        val slop = viewConfiguration.touchSlop
                        var dragged = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragged) change.consume()
                                break
                            }
                            val cc = containerRef.value
                            val pc = pillRef.value
                            if (cc == null || pc == null || !cc.isAttached || !pc.isAttached) continue
                            val nowInContainer = runCatching {
                                cc.localPositionOf(pc, change.position)
                            }.getOrNull() ?: continue
                            val delta = nowInContainer - startInContainer
                            if (!dragged && delta.getDistance() > slop) {
                                dragged = true
                            }
                            if (dragged) {
                                change.consume()
                                val ax = latestAvailX.coerceAtLeast(1f)
                                val ay = latestAvailY.coerceAtLeast(1f)
                                val nx = (startX + delta.x).coerceIn(padPx, padPx + ax)
                                val ny = (startY + delta.y).coerceIn(padPx, padPx + ay)
                                xFrac = ((nx - padPx) / ax).coerceIn(0f, 1f)
                                yFrac = ((ny - padPx) / ay).coerceIn(0f, 1f)
                            }
                        }
                    }
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = LucideIcons.GripVertical,
                    contentDescription = tr("Drag to move"),
                    tint = colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
                if (readingMode) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenWordStudy)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = tr("Study / Translate"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accentBlue,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(colors.popoverDivider),
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onExitReading)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = tr("Exit"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
                if (focusMode) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onExitFocus),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = "Exit Focus",
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating overflow popover menus anchored at the top-right of the editor workspace
 * (Document Actions `⋯`, Quick Add `+`, and Toolbar More Tools `⋯`).
 */
@Composable
internal fun BoxScope.EditorPopoverMenusLayer(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    viewModel: EditorViewModel,
    onOpenSettings: () -> Unit,
) {
    val colors = NoteinTheme.colors

    // Dismiss scrim for any floating popover menu
    if (ui.showMoreMenu || ui.showQuickAddMenu || ui.showSplitMenu || ui.showToolbarMoreMenu) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { ui.dismissPopovers() },
        )
    }

    val isInfiniteNote = state.content?.unboundedNote == true

    // Exact Top-Right ⋯ Overflow Popover Menu
    if (ui.showMoreMenu) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 12.dp)
                .width(256.dp)
                .heightIn(max = 430.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                // Top 3-column mode bar: Reading | Focus | Tabs Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PopoverModeItem(
                        icon = NoteinIcons.BookOpen,
                        label = "Reading",
                        active = state.readingMode,
                        onClick = { ui.showMoreMenu = false; viewModel.toggleReadingMode() },
                        modifier = Modifier.weight(1f),
                    )
                    PopoverModeItem(
                        icon = NoteinIcons.FocusExpand,
                        label = "Focus",
                        active = state.focusMode,
                        onClick = { ui.showMoreMenu = false; viewModel.toggleFocusMode() },
                        modifier = Modifier.weight(1f),
                    )
                    PopoverModeItem(
                        icon = NoteinIcons.TabsBar,
                        label = "Tabs Bar",
                        active = state.settings.showTabsBar,
                        onClick = { ui.showMoreMenu = false; viewModel.toggleTabsBar() },
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(
                    color = colors.popoverDivider,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                // Page section
                Text(
                    text = tr("Page"),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                )
                PopoverActionRow(
                    icon = NoteinIcons.ChangeTemplate,
                    label = "Change Template",
                    onClick = { ui.showMoreMenu = false; ui.showTemplateDialog = true },
                )
                if (!isInfiniteNote) {
                    PopoverActionRow(
                        icon = NoteinIcons.AdjustMargins,
                        label = "Adjust Margins",
                        onClick = { ui.showMoreMenu = false; ui.showMarginsDialog = true },
                    )
                    PopoverActionRow(
                        icon = NoteinIcons.RotatePage,
                        label = "Rotate Page",
                        onClick = {
                            ui.showMoreMenu = false
                            state.currentPage?.let { p ->
                                viewModel.rotatePage(p.id) { ui.canvasRef?.invalidatePageVisual(p.id) }
                            }
                        },
                    )
                }
                val isCanvasInverted = state.settings.effectiveCanvasInversionMode() != CanvasInversionMode.OFF
                PopoverActionRow(
                    icon = if (isCanvasInverted) Icons.Default.DarkMode else Icons.Default.LightMode,
                    label = if (isCanvasInverted) "Canvas Inversion: On" else "Canvas Inversion: Off",
                    onClick = { viewModel.toggleDarkInversion() },
                )

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(
                    color = colors.popoverDivider,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                // Document section
                Text(
                    text = tr("Document"),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                )
                PopoverActionRow(
                    icon = NoteinIcons.SettingsGear,
                    label = "Settings",
                    onClick = { ui.showMoreMenu = false; onOpenSettings() },
                )
                PopoverActionRow(
                    icon = NoteinIcons.CloudOutline,
                    label = "Cloud Sync",
                    onClick = { ui.showMoreMenu = false; viewModel.triggerCloudSync() },
                )
                PopoverActionRow(
                    icon = NoteinIcons.LockOutline,
                    label = if (state.noteMeta?.isLocked == true) "Unlock Note" else "Lock Note",
                    onClick = { ui.showMoreMenu = false; viewModel.toggleNoteLocked() },
                )
                PopoverActionRow(
                    icon = Icons.Default.BugReport,
                    label = if (state.settings.debugOverlayEnabled) "Hide Debug Overlay" else "Debug Trace Overlay",
                    onClick = { ui.showMoreMenu = false; viewModel.toggleDebugOverlay() },
                )

                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Dedicated Top-Right Split Screen Popover (anchored under the Split button beside +)
    if (ui.showSplitMenu) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 104.dp)
                .width(228.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                val isHorizActive = state.splitScreenEnabled && state.splitOrientation == SplitOrientation.HORIZONTAL
                val isVertActive = state.splitScreenEnabled && state.splitOrientation == SplitOrientation.VERTICAL
                PopoverActionRow(
                    icon = LucideIcons.Columns2,
                    label = if (isHorizActive) "Horizontal Split ✓" else "Horizontal Split",
                    onClick = {
                        ui.showSplitMenu = false
                        if (!state.splitScreenEnabled) {
                            viewModel.toggleSplitScreen(SplitOrientation.HORIZONTAL)
                        } else if (!isHorizActive) {
                            viewModel.setSplitOrientation(SplitOrientation.HORIZONTAL)
                        }
                    },
                )
                PopoverActionRow(
                    icon = LucideIcons.Rows2,
                    label = if (isVertActive) "Vertical Split ✓" else "Vertical Split",
                    onClick = {
                        ui.showSplitMenu = false
                        if (!state.splitScreenEnabled) {
                            viewModel.toggleSplitScreen(SplitOrientation.VERTICAL)
                        } else if (!isVertActive) {
                            viewModel.setSplitOrientation(SplitOrientation.VERTICAL)
                        }
                    },
                )
                if (state.splitScreenEnabled) {
                    HorizontalDivider(
                        color = colors.popoverDivider,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                    PopoverActionRow(LucideIcons.ArrowLeftRight, "Swap Panes") {
                        ui.showSplitMenu = false
                        viewModel.swapSplitPanes()
                    }
                    PopoverActionRow(LucideIcons.X, "Close Split Screen") {
                        ui.showSplitMenu = false
                        viewModel.toggleSplitScreen()
                    }
                }
            }
        }
    }

    // Top-Right + Quick Add Popover (no split options; Add/Duplicate Page hidden on infinite notes)
    if (ui.showQuickAddMenu) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 64.dp)
                .width(220.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                if (!isInfiniteNote) {
                    PopoverActionRow(NoteinIcons.Plus, "Add Page…") {
                        ui.showQuickAddMenu = false
                        ui.showAddPageMenu = true
                    }
                    PopoverActionRow(Icons.Default.ContentCopy, "Duplicate Page") {
                        ui.showQuickAddMenu = false
                        state.currentPage?.let { viewModel.duplicatePage(it.id) }
                    }
                }
                PopoverActionRow(Icons.Default.Layers, "Layers") {
                    ui.showQuickAddMenu = false
                    ui.showLayersSheet = true
                }
                PopoverActionRow(Icons.Default.Edit, "Rename Note") {
                    ui.showQuickAddMenu = false
                    ui.showRenameDialog = true
                }
            }
        }
    }

    // Toolbar (⋯) More Tools Popover
    if (ui.showToolbarMoreMenu) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 54.dp, end = 16.dp)
                .width(256.dp)
                .heightIn(max = 440.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                PopoverActionRow(Icons.Default.Edit, "Shapes") {
                    ui.showToolbarMoreMenu = false
                    if (state.activeTool == ToolKind.SHAPE) {
                        ui.showShapePickerSheet = true
                    } else {
                        viewModel.selectTool(ToolKind.SHAPE)
                    }
                }
                PopoverActionRow(Icons.Default.Highlight, "Study Tape") {
                    ui.showToolbarMoreMenu = false
                    viewModel.selectTool(ToolKind.STUDY_TAPE)
                }
                PopoverActionRow(Icons.Default.BorderColor, "Annotation") {
                    ui.showToolbarMoreMenu = false
                    if (state.activeTool == ToolKind.ANNOTATION) {
                        ui.showAnnotationSheet = true
                    } else {
                        viewModel.selectTool(ToolKind.ANNOTATION)
                    }
                }
                PopoverActionRow(Icons.Default.Screenshot, "Region Capture") {
                    ui.showToolbarMoreMenu = false
                    ui.showScreenCropOverlay = true
                }
                PopoverActionRow(Icons.Default.Highlight, "Laser Pointer") {
                    ui.showToolbarMoreMenu = false
                    viewModel.selectTool(ToolKind.LASER)
                }
                PopoverActionRow(Icons.Default.PanTool, "Hand / Pan") {
                    ui.showToolbarMoreMenu = false
                    viewModel.selectTool(ToolKind.HAND)
                }
                HorizontalDivider(
                    color = colors.popoverDivider,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                // Canvas Dark Inversion Mode selector (Off / Background Only / Full)
                val activeCanvasMode = state.settings.effectiveCanvasInversionMode()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (activeCanvasMode != CanvasInversionMode.OFF) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = if (activeCanvasMode != CanvasInversionMode.OFF) colors.accentBlue else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = tr("Canvas Inversion"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        listOf(
                            CanvasInversionMode.OFF to "Off",
                            CanvasInversionMode.BACKGROUND_ONLY to "Bg Only",
                            CanvasInversionMode.FULL_SMART to "Smart",
                        ).forEach { (mode, label) ->
                            CompactInversionPill(
                                label = tr(label),
                                selected = activeCanvasMode == mode,
                                onClick = { viewModel.setCanvasInversionMode(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Separate PDF Inversion Mode selector (compare raw setting so "Follow" highlights cleanly)
                    val selectedPdfMode = state.settings.pdfInversionMode
                    Text(
                        text = tr("PDF Inversion"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            PdfInversionMode.FOLLOW_CANVAS to "Follow",
                            PdfInversionMode.OFF to "Off",
                            PdfInversionMode.BACKGROUND_ONLY to "Bg",
                            PdfInversionMode.BACKGROUND_AND_ANNOTATIONS to "All",
                        ).forEach { (mode, label) ->
                            CompactInversionPill(
                                label = tr(label),
                                selected = selectedPdfMode == mode,
                                onClick = { viewModel.setPdfInversionMode(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                HorizontalDivider(
                    color = colors.popoverDivider,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                PopoverActionRow(Icons.Default.Translate, "Dictionary & Translate") {
                    ui.showToolbarMoreMenu = false
                    ui.showWordStudyDialog = true
                }
                PopoverActionRow(Icons.Default.AutoAwesome, "AI Document Summary") {
                    ui.showToolbarMoreMenu = false
                    ui.aiSheetInitialTab = 1
                    ui.showAiSheet = true
                }
                HorizontalDivider(
                    color = colors.popoverDivider,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                PopoverActionRow(NoteinIcons.SettingsGear, "Customize Toolbar") {
                    ui.showToolbarMoreMenu = false
                    onOpenSettings()
                }
            }
        }
    }
}

@Composable
private fun CompactInversionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.drawerSelectedItemBg else Color.Transparent,
        border = BorderStroke(
            width = if (selected) 1.2.dp else 0.75.dp,
            color = if (selected) colors.accentBlue else colors.pillBorder,
        ),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.accentBlue else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
