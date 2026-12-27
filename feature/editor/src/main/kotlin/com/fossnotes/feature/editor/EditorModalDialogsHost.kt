package com.fossnotes.feature.editor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.StrokeWidthSlider
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.CanvasClipboardPayload
import com.fossnotes.core.model.CanvasClipboardStore
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import java.util.UUID

/**
 * Tool configuration sheets and page-management modals (Pen Box, Shapes, Annotations, Layers,
 * Page Overview, Add Page Menu/Studio, PDF Page Range Picker, Split, Merge).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditorToolAndPageSheetsHost(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    launchers: EditorActivityLaunchers,
    context: Context,
    viewModel: EditorViewModel,
) {
    val colors = NoteinTheme.colors

    // Pen Box & Eraser Config Sheet
    if (ui.showPenBoxSheet) {
        ModalBottomSheet(
            onDismissRequest = { ui.showPenBoxSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr("Pen Box & Eraser"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ToolKind.FOUNTAIN, ToolKind.BALLPOINT, ToolKind.PENCIL, ToolKind.HIGHLIGHTER, ToolKind.DASHED, ToolKind.ERASER, ToolKind.LASER).forEach { tk ->
                        FilterChip(
                            selected = state.activeTool == tk,
                            onClick = { viewModel.selectTool(tk) },
                            label = { Text(tr(tk.displayName)) },
                        )
                    }
                }
                if (state.activeTool == ToolKind.ERASER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EraserMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.eraserMode == mode,
                                onClick = { viewModel.setEraserMode(mode) },
                                label = { Text(tr(mode.displayName)) },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Erase Highlighter Only"), color = colors.textPrimary)
                        Switch(checked = state.settings.eraseHighlighterOnly, onCheckedChange = { viewModel.toggleEraseHighlighterOnly() })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Auto-Return to Last Tool"), color = colors.textPrimary)
                        Switch(checked = state.settings.eraserAutoReturn, onCheckedChange = { viewModel.toggleEraserAutoReturn() })
                    }
                    StrokeWidthSlider(
                        label = "Eraser Radius",
                        value = state.settings.eraserRadiusPx,
                        range = 8f..80f,
                        onValueChange = viewModel::setEraserRadius,
                    )
                } else {
                    val preset = state.activePreset
                    val palette = if (state.activeTool == ToolKind.HIGHLIGHTER) InkColorPalette.HIGHLIGHTER_COLORS else InkColorPalette.PEN_COLORS
                    UnifiedColorOpacityPicker(
                        presetColors = palette,
                        selectedColorArgb = preset?.activeColorArgb ?: palette.first(),
                        customColors = state.settings.customPaletteColors,
                        onSelectColor = viewModel::updateActivePresetColor,
                        onSaveCustomColor = viewModel::addCustomPaletteColor,
                        onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                    )
                    StrokeWidthSlider(
                        label = "Stroke Width",
                        value = preset?.activeWidth ?: 4f,
                        range = if (state.activeTool == ToolKind.HIGHLIGHTER) 8f..48f else 1.5f..24f,
                        onValueChange = viewModel::updateActivePresetWidth,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Shape Kind Picker Sheet (Visual Shape Icons)
    if (ui.showShapePickerSheet) {
        val lineShapes = remember {
            listOf(ShapeKind.LINE, ShapeKind.ARROW, ShapeKind.DOUBLE_ARROW, ShapeKind.CURVED_LINE)
        }
        val flatShapes = remember {
            listOf(
                ShapeKind.ELLIPSE, ShapeKind.PLUS, ShapeKind.TRIANGLE, ShapeKind.RECTANGLE,
                ShapeKind.DIAMOND, ShapeKind.PENTAGON, ShapeKind.TRAPEZOID, ShapeKind.CLOUD,
                ShapeKind.STAR, ShapeKind.HEART,
            )
        }
        val solid3DShapes = remember {
            listOf(
                ShapeKind.CUBE_3D, ShapeKind.CYLINDER_3D, ShapeKind.CONE_3D,
                ShapeKind.HEMISPHERE_TOP_3D, ShapeKind.HEMISPHERE_BOTTOM_3D,
            )
        }
        ModalBottomSheet(
            onDismissRequest = { ui.showShapePickerSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr("Select Shape"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                ShapeCategoryGrid(
                    title = "Lines & Arrows",
                    shapes = lineShapes,
                    activeKind = state.activeShapeKind,
                    tileSizeDp = 52,
                    onSelect = { kind ->
                        viewModel.selectShapeKind(kind)
                        ui.showShapePickerSheet = false
                    },
                )
                ShapeCategoryGrid(
                    title = "2D Shapes",
                    shapes = flatShapes,
                    activeKind = state.activeShapeKind,
                    tileSizeDp = 52,
                    onSelect = { kind ->
                        viewModel.selectShapeKind(kind)
                        ui.showShapePickerSheet = false
                    },
                )
                ShapeCategoryGrid(
                    title = "3D Solids",
                    shapes = solid3DShapes,
                    activeKind = state.activeShapeKind,
                    tileSizeDp = 52,
                    onSelect = { kind ->
                        viewModel.selectShapeKind(kind)
                        ui.showShapePickerSheet = false
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Annotation Markup Picker Sheet
    if (ui.showAnnotationSheet) {
        ModalBottomSheet(
            onDismissRequest = { ui.showAnnotationSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("PDF & Page Annotation Style"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuoteMarkupKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.activeAnnotationKind == kind,
                            onClick = { viewModel.selectAnnotationStyle(kind, state.activeAnnotationColorArgb) },
                            label = { Text(tr(kind.displayName)) },
                        )
                    }
                }
                UnifiedColorOpacityPicker(
                    presetColors = InkColorPalette.HIGHLIGHTER_COLORS,
                    selectedColorArgb = state.activeAnnotationColorArgb,
                    customColors = state.settings.customPaletteColors,
                    onSelectColor = { c -> viewModel.selectAnnotationStyle(state.activeAnnotationKind, c) },
                    onSaveCustomColor = viewModel::addCustomPaletteColor,
                    onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                )
                Button(onClick = { ui.showAnnotationSheet = false; ui.showWordStudyDialog = true }) {
                    Text(tr("Open Word Lookup & Translate"))
                }
            }
        }
    }

    // Layers Sheet
    if (ui.showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { ui.showLayersSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Layers"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    TextButton(onClick = { viewModel.addLayer("Layer ${state.layers.size + 1}") }) {
                        Text(tr("+ Add Layer"), color = colors.accentBlue)
                    }
                }
                state.layers.forEach { layer ->
                    val isActive = layer.id == state.activeLayerId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) colors.drawerSelectedItemBg else colors.surfaceBar,
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.setActiveLayer(layer.id) },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(layer.name, modifier = Modifier.weight(1f), color = colors.textPrimary, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
                            IconButton(onClick = { viewModel.toggleLayerVisibility(layer) }) {
                                Icon(if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = "Toggle visibility", tint = colors.iconPrimary)
                            }
                            if (state.layers.size > 1) {
                                IconButton(onClick = { viewModel.deleteLayer(layer.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete layer", tint = colors.iconPrimary)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Page Overview Panel
    if (ui.showOverviewSheet) {
        PageOverviewSheet(
            state = state,
            initialTab = ui.overviewInitialTab,
            onDismiss = { ui.showOverviewSheet = false },
            onRenameNote = { ui.showRenameDialog = true },
            onJumpPage = { idx -> ui.canvasRef?.jumpToPage(idx) },
            onOpenAddPageMenu = { ui.showAddPageMenu = true },
            onReorderPages = viewModel::reorderPages,
            onDuplicatePage = viewModel::duplicatePage,
            onBatchDuplicatePages = viewModel::batchDuplicatePages,
            onRotatePage = { pid -> viewModel.rotatePage(pid) { ui.canvasRef?.invalidatePageVisual(pid) } },
            onToggleBookmark = viewModel::toggleBookmark,
            onMovePagesToTrash = viewModel::movePagesToTrash,
            onRestoreTrashedPage = viewModel::restorePageFromTrash,
            onDeleteTrashedPageForever = viewModel::deleteTrashedPagePermanently,
            onEmptyTrashedPages = viewModel::emptyTrashedPages,
            onCopyPages = viewModel::copyPagesToClipboard,
            onPasteCopiedPages = {
                viewModel.pasteCopiedPages { idx -> ui.canvasRef?.jumpToPage(idx) }
            },
            onOpenSplitPages = { ids -> ui.splitTargetPageIds = ids },
            onOpenMergeNotes = { ui.showMergeNotesDialog = true },
            onExportSinglePage = { idx ->
                ui.exportSinglePageIndex = idx
                ui.showExportDialog = true
            },
            onBatchBookmark = viewModel::batchToggleBookmark,
            onAddOutlineForPage = viewModel::addOutlineForPage,
            onGenerateAiOutline = viewModel::generateAiOutline,
            onDeleteOutline = viewModel::deleteOutline,
            onAddAnnotationForPage = viewModel::addQuickAnnotationForPage,
            onDeleteQuote = viewModel::deleteQuote,
            onDeleteTextBox = viewModel::deleteTextBox,
            onToggleRecordAudio = {
                if (state.isRecordingAudio) viewModel.toggleAudioRecording()
                else launchers.launchMicPermission()
            },
            onAttachAudio = { launchers.launchAudioPicker() },
            onPlayAudio = viewModel::playOrStopAudio,
            onRenameAudio = viewModel::renameAudio,
            onShareAudio = { audio -> shareAudioFile(context, viewModel, audio) },
            onDeleteAudio = viewModel::deleteAudio,
            onSearchQueryChange = viewModel::searchInDocument,
        )
    }

    // Add Page Menu Sheet
    if (ui.showAddPageMenu) {
        AddPageMenuSheet(
            currentTheme = state.currentPage?.paperTheme ?: PaperTheme.WHITE,
            onDismiss = { ui.showAddPageMenu = false },
            onAddTemplatePage = { theme ->
                viewModel.addPageWithTheme(theme) { idx -> ui.canvasRef?.jumpToPage(idx) }
            },
            onOpenTemplateStudio = { ui.showAddPageStudioDialog = true },
            onAddFromPhotoLibrary = launchers.launchAddPhotoAsPage,
            onAddFromCamera = launchers.launchAddCameraAsPage,
            onAddPagesFromPdf = launchers.launchPickPdfPages,
            onAddEntirePdf = launchers.launchAddEntirePdf,
        )
    }

    // Paper Template Studio Dialog for Adding a Customized New Page
    if (ui.showAddPageStudioDialog) {
        PaperTemplateStudioDialog(
            title = "Add Custom Paper Page",
            confirmLabel = "Add Page",
            initialTheme = state.currentPage?.paperTheme ?: PaperTheme.WHITE,
            onDismiss = { ui.showAddPageStudioDialog = false },
            onConfirm = { theme ->
                ui.showAddPageStudioDialog = false
                viewModel.addPageWithTheme(theme) { idx -> ui.canvasRef?.jumpToPage(idx) }
            },
        )
    }

    // Visual PDF Page Range Picker Dialog
    state.pendingPdfPagePicker?.let { pdf ->
        PdfPageRangePickerDialog(
            pdfFile = pdf.localFile,
            displayName = pdf.displayName,
            pageCount = pdf.pdfPageCount,
            onDismiss = viewModel::dismissPdfPageRangePicker,
            onConfirm = { selectedIndices ->
                viewModel.dismissPdfPageRangePicker()
                viewModel.importPdfFilePagesIntoCurrentNote(
                    pdfFile = pdf.localFile,
                    selectedZeroBasedIndices = selectedIndices,
                    onImported = { idx -> ui.canvasRef?.jumpToPage(idx) },
                )
            },
        )
    }

    // Split Selected Pages Dialog
    ui.splitTargetPageIds?.let { ids ->
        SplitPagesDialog(
            currentNoteTitle = state.noteMeta?.title ?: "Note",
            selectedCount = ids.size,
            totalPageCount = state.pages.size,
            onDismiss = { ui.splitTargetPageIds = null },
            onConfirm = { newTitle, removeOriginals ->
                ui.splitTargetPageIds = null
                viewModel.splitPagesToNewNote(ids, newTitle, removeOriginals)
            },
        )
    }

    // Merge Notes Dialog
    if (ui.showMergeNotesDialog) {
        val currentId = state.noteMeta?.id
        val candidates = remember(state.allActiveNotes, currentId) {
            state.allActiveNotes.filter { it.id != currentId && !it.isLocked }
        }
        MergeNotesDialog(
            currentNoteTitle = state.noteMeta?.title ?: "Note",
            candidateNotes = candidates,
            onDismiss = { ui.showMergeNotesDialog = false },
            onAppendIntoCurrent = { sourceIds ->
                ui.showMergeNotesDialog = false
                viewModel.mergeNotesIntoCurrent(sourceIds)
            },
            onCombineIntoNewNote = { sourceIds, newTitle ->
                ui.showMergeNotesDialog = false
                viewModel.mergeNotesIntoNewNote(sourceIds, newTitle)
            },
        )
    }
}

/**
 * Insert, import, export, OCR, AI assistant, margins, template, rename, and go-to-page dialogs.
 */
@Composable
internal fun EditorInsertAndUtilityDialogsHost(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    launchers: EditorActivityLaunchers,
    context: Context,
    viewModel: EditorViewModel,
) {
    // Interactive Table Dimension Picker
    if (ui.showTableGridPicker) {
        InteractiveTableDimensionPickerDialog(
            onDismiss = { ui.showTableGridPicker = false },
            onInsert = { rows, cols ->
                ui.showTableGridPicker = false
                val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
                val pageId = viewCenter?.first ?: state.currentPage?.id ?: return@InteractiveTableDimensionPickerDialog
                val tblW = (cols * 145f).coerceIn(320f, 960f)
                val tblH = (rows * 72f).coerceIn(180f, 640f)
                val page = state.pages.firstOrNull { it.id == pageId }
                val isVert = page?.paperSpec?.isVerticalScroll == true
                val isUnb = !isVert && (page?.paperSpec?.isUnbounded == true || state.content?.unboundedNote == true)
                val rawX = viewCenter?.second?.x?.minus(tblW * 0.5f) ?: 120f
                val rawY = viewCenter?.second?.y?.minus(tblH * 0.5f) ?: 200f
                val tx = when {
                    isUnb -> rawX
                    page != null -> rawX.coerceIn(16f, (page.resolvedSizeWithMargins().first - tblW - 16f).coerceAtLeast(16f))
                    else -> rawX.coerceAtLeast(16f)
                }
                val ty = when {
                    isUnb -> rawY
                    isVert -> rawY.coerceAtLeast(16f)
                    page != null -> rawY.coerceIn(16f, (page.resolvedSizeWithMargins().second - tblH - 16f).coerceAtLeast(16f))
                    else -> rawY.coerceAtLeast(16f)
                }
                val tbl = TableItem(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = state.activeLayerId,
                    x = tx,
                    y = ty,
                    width = tblW,
                    height = tblH,
                    rows = rows,
                    cols = cols,
                    cells = List(rows) { r -> List(cols) { c -> if (r == 0) "Col ${c + 1}" else "" } },
                    fontFamily = state.settings.lastUsedFontFamily,
                    createdAt = System.currentTimeMillis(),
                )
                viewModel.saveTable(tbl)
                ui.canvasRef?.upsertAndSelectRichElement(table = tbl)
                ui.inlineTextBoxId = null
                ui.inlineTableCell = Triple(tbl.id, 0, 0)
                ui.showTableMoveTooltip = true
            },
        )
    }

    // Storage access rationale + Insert Image Popover
    if (ui.showStorageRationale) {
        StorageAccessRationaleDialog(
            onDismiss = {
                ui.showStorageRationale = false
                ui.longPressAnchor = null
            },
            onContinue = {
                ui.showStorageRationale = false
                val imgPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_IMAGES
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }
                launchers.launchStoragePermission(imgPerm)
            },
        )
    }

    if (ui.showImageInsertSheet) {
        val sysClipUri = remember(ui.showImageInsertSheet) { readSystemClipboardImageUri(context) }
        val inAppImg = remember(ui.showImageInsertSheet) { CanvasClipboardStore.current as? CanvasClipboardPayload.ImagePayload }
        InsertImagePopoverSheet(
            hasMediaPermission = ui.hasMediaPermission,
            hasClipboardImage = sysClipUri != null || inAppImg != null,
            onDismiss = { ui.showImageInsertSheet = false },
            onPickImageUri = { uri ->
                val anchor = ui.longPressAnchor
                ui.longPressAnchor = null
                val viewCenter = if (anchor == null) ui.canvasRef?.getViewportCenterPagePoint() else null
                viewModel.insertImageFromUri(
                    uri = uri,
                    pageIdOverride = anchor?.pageId ?: viewCenter?.first,
                    pageX = anchor?.pageX ?: viewCenter?.second?.x,
                    pageY = anchor?.pageY ?: viewCenter?.second?.y,
                ) { img ->
                    ui.canvasRef?.upsertAndSelectRichElement(image = img)
                }
            },
            onOpenPhotoLibrary = launchers.launchImagePicker,
            onTakePhoto = launchers.launchCamera,
            onPasteClipboardImage = {
                val anchor = ui.longPressAnchor
                ui.longPressAnchor = null
                val viewCenter = if (anchor == null) ui.canvasRef?.getViewportCenterPagePoint() else null
                when {
                    inAppImg != null -> {
                        val targetPageId = anchor?.pageId ?: viewCenter?.first ?: state.currentPage?.id
                        val px = anchor?.pageX ?: viewCenter?.second?.x ?: 300f
                        val py = anchor?.pageY ?: viewCenter?.second?.y ?: 340f
                        if (targetPageId != null) ui.canvasRef?.pasteClipboardAt(targetPageId, px, py)
                    }
                    sysClipUri != null -> {
                        viewModel.insertImageFromUri(
                            uri = sysClipUri,
                            pageIdOverride = anchor?.pageId ?: viewCenter?.first,
                            pageX = anchor?.pageX ?: viewCenter?.second?.x,
                            pageY = anchor?.pageY ?: viewCenter?.second?.y,
                        ) { img ->
                            ui.canvasRef?.upsertAndSelectRichElement(image = img)
                        }
                    }
                }
            },
        )
    }

    // 3-Way File Import Choice Dialog
    state.pendingImportedFile?.let { pending ->
        FileImportChoiceDialog(
            fileName = pending.displayName,
            isPdf = pending.isPdf,
            pdfPageCount = pending.pdfPageCount,
            onDismiss = viewModel::dismissPendingFileImport,
            onImportPdfPages = {
                viewModel.importPreparedPdfIntoCurrentNote { firstIdx ->
                    ui.canvasRef?.jumpToPage(firstIdx)
                }
            },
            onInsertFileCard = {
                val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
                viewModel.insertPreparedFileCard(
                    pageIdOverride = viewCenter?.first,
                    pageX = viewCenter?.second?.x,
                    pageY = viewCenter?.second?.y,
                ) { tb ->
                    ui.canvasRef?.upsertAndSelectRichElement(textBox = tb)
                }
            },
            onOpenAsNewNote = viewModel::openPreparedPdfAsNewNote,
        )
    }

    // Recognize Page ([T]) Editable OCR Modal
    if (state.ocrModalVisible) {
        RecognizePageModal(
            loading = state.ocrModalLoading,
            recognizedText = state.ocrModalText,
            onDismiss = viewModel::dismissOcrModal,
            onCopied = { viewModel.showStatusMessage("Recognized text copied") },
            onInsertAsTextBox = { text ->
                val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
                viewModel.insertRecognizedTextAsTextBox(
                    text = text,
                    pageIdOverride = viewCenter?.first,
                    pageX = viewCenter?.second?.x,
                    pageY = viewCenter?.second?.y,
                ) { tb ->
                    ui.canvasRef?.upsertAndSelectRichElement(textBox = tb)
                }
            },
        )
    }

    // Optional Overlay Permission Rationale
    if (ui.showOverlayRationale) {
        OverlayPermissionRationaleDialog(
            onDismiss = { ui.showOverlayRationale = false },
            onOpenOverlaySettings = {
                ui.showOverlayRationale = false
                if (Settings.canDrawOverlays(context)) {
                    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                    if (mpm != null) {
                        runCatching { launchers.launchMediaProjection(mpm.createScreenCaptureIntent()) }
                            .onFailure { ui.showScreenCropOverlay = true }
                    } else {
                        ui.showScreenCropOverlay = true
                    }
                } else {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                    runCatching { context.startActivity(intent) }
                        .onFailure { ui.showScreenCropOverlay = true }
                }
            },
            onSnipInAppNow = {
                ui.showOverlayRationale = false
                ui.showScreenCropOverlay = true
            },
        )
    }

    if (ui.showStickerPicker) {
        StickerPickerDialog(
            customStickers = state.customStickers,
            onDismiss = { ui.showStickerPicker = false },
            onPickCustomSticker = { sticker ->
                ui.showStickerPicker = false
                val anchor = ui.longPressAnchor
                ui.longPressAnchor = null
                val viewCenter = if (anchor == null) ui.canvasRef?.getViewportCenterPagePoint() else null
                viewModel.insertCustomSticker(
                    sticker = sticker,
                    pageX = anchor?.pageX ?: viewCenter?.second?.x,
                    pageY = anchor?.pageY ?: viewCenter?.second?.y,
                    pageIdOverride = anchor?.pageId ?: viewCenter?.first,
                )?.let { img ->
                    ui.canvasRef?.upsertAndSelectRichElement(image = img)
                }
            },
            onRenameCustomSticker = viewModel::renameCustomSticker,
            onDeleteCustomSticker = viewModel::deleteCustomSticker,
        )
    }

    if (ui.showExportDialog) {
        val singleIdx = ui.exportSinglePageIndex
        ExportDialog(
            pageCount = state.pages.size,
            currentPageIndex = state.currentPageIndex,
            initialScope = if (singleIdx != null) ExportScope.SELECTED_PAGES else ExportScope.ALL_PAGES,
            initialSelectedPages = if (singleIdx != null) setOf(singleIdx) else setOf(state.currentPageIndex),
            onDismiss = {
                ui.showExportDialog = false
                ui.exportSinglePageIndex = null
            },
            onExport = { options ->
                ui.showExportDialog = false
                ui.exportSinglePageIndex = null
                val snapshot = ui.canvasRef?.getAllStrokesSnapshot() ?: state.initialStrokesByPage
                viewModel.exportDocument(
                    options = options,
                    strokesSnapshot = snapshot,
                    bitmapRenderer = { page, withBg, withEl, incMargins ->
                        // Synchronously ensure PDF page bitmap is decoded before rendering on Dispatchers.IO
                        if (page.pdfPageIndex >= 0) viewModel.getPdfPageBitmapSync(page)
                        ui.canvasRef?.renderPageBitmap(page, 1400, withBg, withEl, incMargins)
                    },
                    onExported = { exportedFile ->
                        runCatching {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportedFile)
                            val mime = when (exportedFile.extension.lowercase()) {
                                "pdf" -> "application/pdf"
                                "png" -> "image/png"
                                "jpg", "jpeg" -> "image/jpeg"
                                "zip" -> "application/zip"
                                else -> "application/octet-stream"
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Share Exported Note"))
                        }
                    },
                )
            },
        )
    }

    if (ui.showTemplateDialog) {
        val page = state.currentPage
        if (page != null) {
            PaperTemplateStudioDialog(
                title = "Paper Template Studio",
                confirmLabel = "Apply Template",
                initialTheme = page.paperTheme,
                onDismiss = { ui.showTemplateDialog = false },
                onConfirm = { theme ->
                    ui.showTemplateDialog = false
                    viewModel.changePageTemplate(page.id, theme) { ui.canvasRef?.invalidatePageVisual(page.id) }
                },
            )
        }
    }

    if (ui.showMarginsDialog) {
        val page = state.currentPage
        if (page != null) {
            AdjustMarginsDialog(
                page = page,
                totalPageCount = state.pages.size,
                onDismiss = { ui.showMarginsDialog = false },
                onApply = { l, t, r, b, applyAll ->
                    ui.showMarginsDialog = false
                    val curIdx = state.currentPageIndex
                    viewModel.adjustPageMargins(
                        pageId = page.id,
                        left = l,
                        top = t,
                        right = r,
                        bottom = b,
                        applyToAllPages = applyAll,
                        shiftLiveStrokes = { pid, dx, dy ->
                            ui.canvasRef?.shiftPageStrokesInMemory(pid, dx, dy).orEmpty()
                        },
                        onUpdated = {
                            ui.canvasRef?.post {
                                ui.canvasRef?.invalidateAllPages()
                                ui.canvasRef?.refitPageAfterMarginChange(curIdx)
                            }
                        },
                    )
                },
            )
        }
    }

    if (ui.showWordStudyDialog) {
        LaunchedEffect(state.currentPage?.id) {
            viewModel.ensureCurrentPageTextExtracted()
        }
        WordStudyPopupDialog(
            pageText = state.currentPageExtractedText.ifBlank {
                state.currentPage?.let { p ->
                    state.richElementsByPage[p.id]?.textBoxes?.joinToString(" ") { it.text }.orEmpty()
                }.orEmpty()
            },
            instantDictionaryEnabled = state.settings.instantDictionaryEnabled,
            dictionaryResult = state.dictionaryResult,
            translatedText = state.translatedText,
            isTranslating = state.isTranslating,
            defaultTargetLang = state.settings.translationTargetLang,
            initialSelectedText = ui.wordStudyInitialText,
            autoTranslateOnOpen = ui.wordStudyAutoTranslate,
            onDismiss = {
                ui.showWordStudyDialog = false
                ui.wordStudyInitialText = ""
                ui.wordStudyAutoTranslate = false
            },
            onLookupWord = viewModel::lookupDictionary,
            onTranslate = viewModel::translateSelection,
            onMarkupText = { kind, color, quoted, comment ->
                val page = state.currentPage ?: return@WordStudyPopupDialog
                val quote = QuoteMarkupItem(
                    id = UUID.randomUUID().toString(),
                    pageId = page.id,
                    kind = kind,
                    colorArgb = color,
                    rects = listOf(Rect2D(80f, 120f, 520f, 160f)),
                    quotedText = quoted,
                    noteComment = comment,
                    createdAt = System.currentTimeMillis(),
                )
                viewModel.saveQuote(quote)
                ui.showWordStudyDialog = false
                ui.wordStudyInitialText = ""
                ui.wordStudyAutoTranslate = false
            },
        )
    }

    if (ui.showAiSheet) {
        AiAssistantSheet(
            state = state,
            initialTab = ui.aiSheetInitialTab,
            onDismiss = { ui.showAiSheet = false },
            onSendMessage = viewModel::sendAiChatMessage,
            onAttachCurrentPage = viewModel::attachCurrentPageContextToAiChat,
            onClearAttachment = viewModel::clearAiPendingAttachment,
            onClearChatHistory = viewModel::clearAiChatHistory,
            onGenerateSummary = viewModel::generateDocumentSummary,
            onSaveAiConfig = viewModel::setAiConfig,
            onCopiedMessage = { viewModel.showStatusMessage("Copied to clipboard") },
            onInsertAnswerAsTextBox = { answer ->
                val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
                val pageId = viewCenter?.first ?: state.currentPage?.id ?: return@AiAssistantSheet
                val page = state.pages.firstOrNull { it.id == pageId }
                val isVert = page?.paperSpec?.isVerticalScroll == true
                val isUnb = !isVert && (page?.paperSpec?.isUnbounded == true || state.content?.unboundedNote == true)
                val tbW = 640f
                val tbH = 280f
                val rawX = viewCenter?.second?.x?.minus(tbW * 0.5f) ?: 100f
                val rawY = viewCenter?.second?.y?.minus(tbH * 0.5f) ?: 140f
                val bx = when {
                    isUnb -> rawX
                    page != null -> rawX.coerceIn(16f, (page.resolvedSizeWithMargins().first - tbW - 16f).coerceAtLeast(16f))
                    else -> rawX.coerceAtLeast(16f)
                }
                val by = when {
                    isUnb -> rawY
                    isVert -> rawY.coerceAtLeast(16f)
                    page != null -> rawY.coerceIn(16f, (page.resolvedSizeWithMargins().second - tbH - 16f).coerceAtLeast(16f))
                    else -> rawY.coerceAtLeast(16f)
                }
                val now = System.currentTimeMillis()
                val tb = TextBoxItem(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = state.activeLayerId,
                    text = answer,
                    x = bx,
                    y = by,
                    width = tbW,
                    height = tbH,
                    fontFamily = state.settings.lastUsedFontFamily,
                    backgroundColorArgb = 0xEEF3E5F5.toInt(),
                    createdAt = now,
                    modifiedAt = now,
                )
                viewModel.saveTextBox(tb)
                ui.canvasRef?.upsertAndSelectRichElement(textBox = tb)
                ui.showAiSheet = false
            },
        )
    }

    if (ui.showRenameDialog) {
        var title by remember(state.noteMeta?.title) { mutableStateOf(state.noteMeta?.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { ui.showRenameDialog = false },
            title = { Text(tr("Rename Note")) },
            text = { OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { viewModel.renameNote(title); ui.showRenameDialog = false }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { ui.showRenameDialog = false }) { Text(tr("Cancel")) } },
        )
    }

    if (ui.showGoToPageDialog && state.pages.isNotEmpty()) {
        GoToPageDialog(
            currentPage = state.currentPageIndex + 1,
            totalPages = state.pages.size,
            onDismiss = { ui.showGoToPageDialog = false },
            onGoToPage = { oneBasedPage ->
                ui.showGoToPageDialog = false
                ui.canvasRef?.jumpToPage((oneBasedPage - 1).coerceIn(0, state.pages.lastIndex))
            },
        )
    }
}
