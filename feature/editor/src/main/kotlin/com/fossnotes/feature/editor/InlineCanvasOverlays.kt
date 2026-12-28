package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.CanvasClipboardPayload
import com.fossnotes.core.model.CanvasClipboardStore
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.PaperStylePainter
import com.fossnotes.engine.canvas.SelectedRichKind
import kotlin.math.roundToInt

/**
 * Renders on-document live inline editors (Text Box BasicTextField & Table Cell BasicTextField)
 * and the anchored Image editing toolbar directly inside the canvas Box.
 */
@Composable
fun InlineOnDocumentRichOverlays(
    state: EditorUiState,
    viewModel: EditorViewModel,
    canvasRef: FossNotesCanvasView?,
    canvasBoxSize: IntSize,
    viewportZoom: Float,
    canvasViewportTick: Int,
    selectedRichKind: SelectedRichKind?,
    selectedRichPageId: String?,
    selectedRichId: String?,
    selectedRichBounds: RectF?,
    inlineTextBoxId: String?,
    inlineTableCell: Triple<String, Int, Int>?,
    onInlineTableCellChanged: (Triple<String, Int, Int>?) -> Unit,
    onCropImage: (ImageItem) -> Unit,
) {
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    val densityGlobal = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(densityGlobal)
    val formatBarReservePx = with(densityGlobal) { 64.dp.toPx() }

    // 1. On-Document Inline Text Box Editor (live formatted typing directly on the page)
    if (
        selectedRichKind == SelectedRichKind.TEXT_BOX &&
        selectedRichPageId != null &&
        selectedRichId != null &&
        inlineTextBoxId == selectedRichId
    ) {
        val activeTb = state.richElementsByPage[selectedRichPageId]?.textBoxes
            ?.firstOrNull { it.id == selectedRichId }
        val tbBounds = remember(selectedRichBounds, canvasViewportTick, activeTb) {
            selectedRichBounds ?: canvasRef?.getSelectedRichScreenBounds()
        }
        if (activeTb != null && tbBounds != null && tbBounds.width() > 8f && tbBounds.height() > 8f) {
            val density = LocalDensity.current
            val zoom = viewportZoom.coerceAtLeast(0.15f)
            val focusRequester = remember(activeTb.id) { FocusRequester() }
            var tfValue by remember(activeTb.id) {
                mutableStateOf(TextFieldValue(activeTb.text, TextRange(activeTb.text.length)))
            }
            LaunchedEffect(activeTb.id) {
                focusRequester.requestFocus()
            }
            LaunchedEffect(activeTb.id, imeBottomPx) {
                if (imeBottomPx > 0 && canvasBoxSize.height > 0) {
                    val visibleBottom = (canvasBoxSize.height - imeBottomPx - formatBarReservePx).coerceAtLeast(80f)
                    canvasRef?.ensureScreenRectVisibleAbove(visibleBottom, tbBounds)
                }
            }
            LaunchedEffect(activeTb.text) {
                if (tfValue.text != activeTb.text) {
                    tfValue = TextFieldValue(activeTb.text, TextRange(activeTb.text.length))
                }
            }
            val pageForTb = state.pages.firstOrNull { it.id == activeTb.pageId }
            val tbPolicy = if (pageForTb != null) {
                PaperStylePainter.resolvePageInversion(
                    pageForTb,
                    state.settings.effectiveCanvasInversionMode(),
                    state.settings.effectivePdfInversionMode(),
                )
            } else {
                com.fossnotes.engine.canvas.PageInversionPolicy.NONE
            }
            val resolvedColorArgb = PaperStylePainter.resolveElementColor(
                colorArgb = activeTb.textColorArgb,
                drawnOnDark = activeTb.drawnOnDark,
                policy = tbPolicy,
                isRichElement = true,
            )
            val fontFamily = remember(activeTb.fontFamily, activeTb.isBold, activeTb.isItalic) {
                resolveComposeFontFamily(context, activeTb.fontFamily, activeTb.isBold, activeTb.isItalic)
            }
            val fontSizeSp = with(density) {
                ((activeTb.fontSizeSp * 1.45f).coerceIn(14f, 84f) * zoom).toSp()
            }
            val padDp = with(density) { (8f * zoom).coerceIn(2f, 24f).toDp() }
            val align = when (activeTb.alignment) {
                TextAlignment.START -> TextAlign.Start
                TextAlignment.CENTER -> TextAlign.Center
                TextAlignment.END -> TextAlign.End
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(tbBounds.left.roundToInt(), tbBounds.top.roundToInt()) }
                    .size(
                        width = with(density) { tbBounds.width().coerceAtLeast(48f).toDp() },
                        height = with(density) { tbBounds.height().coerceAtLeast(36f).toDp() },
                    )
                    .padding(padDp),
            ) {
                BasicTextField(
                    value = tfValue,
                    onValueChange = { updated ->
                        tfValue = updated
                        if (updated.text != activeTb.text) {
                            viewModel.saveTextBox(
                                activeTb.copy(
                                    text = updated.text,
                                    modifiedAt = System.currentTimeMillis(),
                                ),
                            )
                        }
                    },
                    textStyle = TextStyle(
                        color = Color(resolvedColorArgb),
                        fontFamily = fontFamily,
                        fontSize = fontSizeSp,
                        lineHeight = fontSizeSp * activeTb.lineSpacingMult.coerceIn(0.8f, 2.5f),
                        textAlign = align,
                        textDecoration = if (activeTb.isUnderline) TextDecoration.Underline else TextDecoration.None,
                    ),
                    cursorBrush = SolidColor(colors.accentBlue),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(focusRequester),
                )
            }
        }
    }

    // 2. On-Document Inline Table Cell Editor (live cell typing directly inside the table grid)
    val activeCellTarget = inlineTableCell
    if (
        selectedRichKind == SelectedRichKind.TABLE &&
        selectedRichPageId != null &&
        selectedRichId != null &&
        activeCellTarget != null &&
        activeCellTarget.first == selectedRichId
    ) {
        val activeTbl = state.richElementsByPage[selectedRichPageId]?.tables
            ?.firstOrNull { it.id == selectedRichId }
        val editRow = activeCellTarget.second
        val editCol = activeCellTarget.third
        val cellRect = remember(activeTbl, editRow, editCol, canvasViewportTick, selectedRichBounds) {
            activeTbl?.let { canvasRef?.getTableCellScreenRect(it.pageId, it.id, editRow, editCol) }
        }
        if (
            activeTbl != null &&
            cellRect != null &&
            editRow in 0 until activeTbl.rows &&
            editCol in 0 until activeTbl.cols &&
            cellRect.width() > 8f &&
            cellRect.height() > 8f
        ) {
            val density = LocalDensity.current
            val zoom = viewportZoom.coerceAtLeast(0.15f)
            val cellKey = Triple(activeTbl.id, editRow, editCol)
            val focusRequester = remember(cellKey) { FocusRequester() }
            val currentCellText = activeTbl.cells.getOrNull(editRow)?.getOrNull(editCol).orEmpty()
            var cellTf by remember(cellKey) {
                mutableStateOf(TextFieldValue(currentCellText, TextRange(currentCellText.length)))
            }
            LaunchedEffect(cellKey) {
                focusRequester.requestFocus()
            }
            LaunchedEffect(cellKey, imeBottomPx) {
                if (imeBottomPx > 0 && canvasBoxSize.height > 0) {
                    val visibleBottom = (canvasBoxSize.height - imeBottomPx - formatBarReservePx).coerceAtLeast(80f)
                    canvasRef?.ensureScreenRectVisibleAbove(visibleBottom, cellRect)
                }
            }
            LaunchedEffect(currentCellText) {
                if (cellTf.text != currentCellText) {
                    cellTf = TextFieldValue(currentCellText, TextRange(currentCellText.length))
                }
            }
            val pageForTbl = state.pages.firstOrNull { it.id == activeTbl.pageId }
            val tblPolicy = if (pageForTbl != null) {
                PaperStylePainter.resolvePageInversion(
                    pageForTbl,
                    state.settings.effectiveCanvasInversionMode(),
                    state.settings.effectivePdfInversionMode(),
                )
            } else {
                com.fossnotes.engine.canvas.PageInversionPolicy.NONE
            }
            val resolvedColorArgb = PaperStylePainter.resolveElementColor(
                colorArgb = activeTbl.textColorArgb,
                drawnOnDark = activeTbl.drawnOnDark,
                policy = tblPolicy,
                isRichElement = true,
            )
            val fontFamily = remember(activeTbl.fontFamily, editRow == 0) {
                resolveComposeFontFamily(context, activeTbl.fontFamily, isBold = (editRow == 0))
            }
            val rowH = activeTbl.height / activeTbl.rows.coerceAtLeast(1)
            val cellFontSp = with(density) {
                ((activeTbl.fontSizeSp * 1.25f).coerceIn(12f, maxOf(16f, rowH * 0.56f)) * zoom).toSp()
            }
            val horizPadDp = with(density) { (8f * zoom).coerceIn(2f, 18f).toDp() }

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .offset { IntOffset(cellRect.left.roundToInt(), cellRect.top.roundToInt()) }
                    .size(
                        width = with(density) { cellRect.width().coerceAtLeast(24f).toDp() },
                        height = with(density) { cellRect.height().coerceAtLeast(20f).toDp() },
                    )
                    .padding(horizontal = horizPadDp),
            ) {
                BasicTextField(
                    value = cellTf,
                    onValueChange = { updated ->
                        cellTf = updated
                        if (updated.text != currentCellText) {
                            val newCells = List(activeTbl.rows) { r ->
                                List(activeTbl.cols) { c ->
                                    if (r == editRow && c == editCol) updated.text
                                    else activeTbl.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                                }
                            }
                            viewModel.saveTable(activeTbl.copy(cells = newCells))
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color(resolvedColorArgb),
                        fontFamily = fontFamily,
                        fontSize = cellFontSp,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            val nextCol = editCol + 1
                            if (nextCol < activeTbl.cols) {
                                onInlineTableCellChanged(Triple(activeTbl.id, editRow, nextCol))
                            } else if (editRow + 1 < activeTbl.rows) {
                                onInlineTableCellChanged(Triple(activeTbl.id, editRow + 1, 0))
                            } else if (activeTbl.rows < 16) {
                                val grown = viewModel.updateTableDimensions(activeTbl, activeTbl.rows + 1, activeTbl.cols)
                                canvasRef?.upsertAndSelectRichElement(table = grown)
                                onInlineTableCellChanged(Triple(grown.id, editRow + 1, 0))
                            } else {
                                onInlineTableCellChanged(Triple(activeTbl.id, 0, 0))
                            }
                        },
                    ),
                    cursorBrush = SolidColor(colors.accentBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        }
    }

    // 3. Selected Image Floating Bar anchored cleanly above (or below) the selected Image
    if (selectedRichKind == SelectedRichKind.IMAGE && selectedRichPageId != null && selectedRichId != null) {
        val selectedImg = state.richElementsByPage[selectedRichPageId]?.images
            ?.firstOrNull { it.id == selectedRichId }
        if (selectedImg != null) {
            val density = LocalDensity.current
            var barSize by remember { mutableStateOf(IntSize.Zero) }
            val imgBounds = selectedRichBounds ?: canvasRef?.getSelectedRichScreenBounds()
            val padPx = with(density) { 10.dp.roundToPx() }
            val gapAbovePx = with(density) { 16.dp.roundToPx() }
            val gapBelowPx = with(density) { 44.dp.roundToPx() }
            val barW = if (barSize.width > 0) barSize.width else with(density) { 290.dp.roundToPx() }
            val barH = if (barSize.height > 0) barSize.height else with(density) { 44.dp.roundToPx() }
            val maxX = (canvasBoxSize.width - barW - padPx).coerceAtLeast(padPx)
            val maxY = (canvasBoxSize.height - barH - padPx).coerceAtLeast(padPx)
            val posX = if (imgBounds != null && canvasBoxSize.width > 0) {
                (imgBounds.centerX().roundToInt() - barW / 2).coerceIn(padPx, maxX)
            } else {
                ((canvasBoxSize.width - barW) / 2).coerceAtLeast(padPx)
            }
            val posY = if (imgBounds != null && canvasBoxSize.height > 0) {
                val aboveY = imgBounds.top.roundToInt() - barH - gapAbovePx
                if (aboveY >= padPx) aboveY.coerceIn(padPx, maxY)
                else (imgBounds.bottom.roundToInt() + gapBelowPx).coerceIn(padPx, maxY)
            } else {
                padPx
            }
            ImageFloatingBar(
                image = selectedImg,
                onCrop = {
                    if (selectedImg.filePath.isNotBlank()) {
                        onCropImage(selectedImg)
                    }
                },
                onDuplicate = {
                    val copy = viewModel.duplicateImage(selectedImg)
                    canvasRef?.upsertAndSelectRichElement(image = copy)
                },
                onCut = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.ImagePayload(selectedImg))
                    viewModel.deleteImage(selectedImg.pageId, selectedImg.id)
                    canvasRef?.selectRichElement(null, null, null)
                    viewModel.showStatusMessage("Cut · Long-press page to paste")
                },
                onCopy = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.ImagePayload(selectedImg))
                    viewModel.showStatusMessage("Copied · Long-press page to paste")
                },
                onToggleLock = {
                    viewModel.saveImage(selectedImg.copy(isLocked = !selectedImg.isLocked))
                },
                onDelete = {
                    viewModel.deleteImage(selectedImg.pageId, selectedImg.id)
                    canvasRef?.selectRichElement(null, null, null)
                },
                onResetAspectRatio = { viewModel.resetImageAspectRatio(selectedImg) },
                onFlipHorizontal = { viewModel.flipImageHorizontal(selectedImg) },
                onFlipVertical = { viewModel.flipImageVertical(selectedImg) },
                onSaveAsSticker = { viewModel.saveImageAsSticker(selectedImg) },
                onSaveToAlbum = { viewModel.saveImageToAlbum(selectedImg) },
                onBringToFront = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.IMAGE, selectedImg.pageId, selectedImg.id, toFront = true)
                    viewModel.showStatusMessage("Brought to front")
                },
                onSendToBack = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.IMAGE, selectedImg.pageId, selectedImg.id, toFront = false)
                    viewModel.showStatusMessage("Sent to back")
                },
                modifier = Modifier
                    .offset { IntOffset(posX, posY) }
                    .onSizeChanged { barSize = it },
            )
        }
    }
}

/**
 * Renders the unified bottom-docked formatting bars for selected Text Boxes and Tables above the keyboard.
 */
@Composable
fun BoxScope.EditorRichBottomFormattingBars(
    state: EditorUiState,
    viewModel: EditorViewModel,
    canvasRef: FossNotesCanvasView?,
    keyboardController: SoftwareKeyboardController?,
    selectedRichKind: SelectedRichKind?,
    selectedRichPageId: String?,
    selectedRichId: String?,
    inlineTextBoxId: String?,
    inlineTableCell: Triple<String, Int, Int>?,
    showTableMoveTooltip: Boolean,
    onInlineTextBoxIdChanged: (String?) -> Unit,
    onInlineTableCellChanged: (Triple<String, Int, Int>?) -> Unit,
) {
    val context = LocalContext.current

    if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichPageId != null && selectedRichId != null) {
        val selectedTb = state.richElementsByPage[selectedRichPageId]?.textBoxes
            ?.firstOrNull { it.id == selectedRichId }
        if (selectedTb != null) {
            val tbPage = state.pages.firstOrNull { it.id == selectedTb.pageId }
            val tbOnDark = tbPage != null && PaperStylePainter.resolvePageInversion(
                tbPage,
                state.settings.effectiveCanvasInversionMode(),
                state.settings.effectivePdfInversionMode(),
            ).isDarkBackground
            InlineTextFormattingBottomBar(
                item = selectedTb,
                isInlineEditing = inlineTextBoxId == selectedTb.id,
                onUpdate = { updated ->
                    val colorChanged = updated.textColorArgb != selectedTb.textColorArgb ||
                        updated.backgroundColorArgb != selectedTb.backgroundColorArgb
                    viewModel.saveTextBox(if (colorChanged) updated.copy(drawnOnDark = tbOnDark) else updated)
                },
                onFontChanged = viewModel::setLastUsedFontFamily,
                onToggleInlineEdit = {
                    if (inlineTextBoxId == selectedTb.id) {
                        onInlineTextBoxIdChanged(null)
                        keyboardController?.hide()
                    } else if (!selectedTb.isLocked) {
                        onInlineTableCellChanged(null)
                        onInlineTextBoxIdChanged(selectedTb.id)
                    }
                },
                onCut = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.TextBoxPayload(selectedTb))
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Text", selectedTb.text))
                    onInlineTextBoxIdChanged(null)
                    keyboardController?.hide()
                    viewModel.deleteTextBox(selectedTb.pageId, selectedTb.id)
                    canvasRef?.selectRichElement(null, null, null)
                    viewModel.showStatusMessage("Cut · Long-press page to paste")
                },
                onDuplicate = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.TextBoxPayload(selectedTb))
                    val copy = viewModel.duplicateTextBox(selectedTb)
                    canvasRef?.upsertAndSelectRichElement(textBox = copy)
                    onInlineTextBoxIdChanged(copy.id)
                },
                onBringToFront = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.TEXT_BOX, selectedTb.pageId, selectedTb.id, toFront = true)
                    viewModel.showStatusMessage("Brought to front")
                },
                onSendToBack = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.TEXT_BOX, selectedTb.pageId, selectedTb.id, toFront = false)
                    viewModel.showStatusMessage("Sent to back")
                },
                onDelete = {
                    onInlineTextBoxIdChanged(null)
                    keyboardController?.hide()
                    viewModel.deleteTextBox(selectedTb.pageId, selectedTb.id)
                    canvasRef?.selectRichElement(null, null, null)
                },
                onDone = {
                    onInlineTextBoxIdChanged(null)
                    keyboardController?.hide()
                    canvasRef?.selectRichElement(null, null, null)
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (selectedRichKind == SelectedRichKind.TABLE && selectedRichPageId != null && selectedRichId != null) {
        val selectedTbl = state.richElementsByPage[selectedRichPageId]?.tables
            ?.firstOrNull { it.id == selectedRichId }
        if (selectedTbl != null) {
            val tblPage = state.pages.firstOrNull { it.id == selectedTbl.pageId }
            val tblOnDark = tblPage != null && PaperStylePainter.resolvePageInversion(
                tblPage,
                state.settings.effectiveCanvasInversionMode(),
                state.settings.effectivePdfInversionMode(),
            ).isDarkBackground
            val activeCellPair = inlineTableCell
                ?.takeIf { it.first == selectedTbl.id }
                ?.let { it.second to it.third }
            InlineTableFormattingBottomBar(
                table = selectedTbl,
                activeCell = activeCellPair,
                showMoveTooltip = showTableMoveTooltip,
                onUpdate = { updated ->
                    val colorChanged = updated.textColorArgb != selectedTbl.textColorArgb ||
                        updated.headerColorArgb != selectedTbl.headerColorArgb ||
                        updated.borderColorArgb != selectedTbl.borderColorArgb
                    viewModel.saveTable(if (colorChanged) updated.copy(drawnOnDark = tblOnDark) else updated)
                },
                onFontChanged = viewModel::setLastUsedFontFamily,
                onUpdateDimensions = { r, c ->
                    val updated = viewModel.updateTableDimensions(selectedTbl, r, c)
                    canvasRef?.upsertAndSelectRichElement(table = updated)
                    inlineTableCell?.takeIf { it.first == updated.id }?.let { (_, cr, cc) ->
                        onInlineTableCellChanged(
                            Triple(
                                updated.id,
                                cr.coerceIn(0, updated.rows - 1),
                                cc.coerceIn(0, updated.cols - 1),
                            ),
                        )
                    }
                },
                onResizeToFitContent = {
                    val updated = viewModel.resizeTableToFitContent(selectedTbl)
                    canvasRef?.upsertAndSelectRichElement(table = updated)
                },
                onNextCell = {
                    if (selectedTbl.isLocked) return@InlineTableFormattingBottomBar
                    val cur = activeCellPair
                    if (cur == null) {
                        onInlineTableCellChanged(Triple(selectedTbl.id, 0, 0))
                    } else {
                        val (r, c) = cur
                        if (c + 1 < selectedTbl.cols) {
                            onInlineTableCellChanged(Triple(selectedTbl.id, r, c + 1))
                        } else if (r + 1 < selectedTbl.rows) {
                            onInlineTableCellChanged(Triple(selectedTbl.id, r + 1, 0))
                        } else if (selectedTbl.rows < 16) {
                            val grown = viewModel.updateTableDimensions(selectedTbl, selectedTbl.rows + 1, selectedTbl.cols)
                            canvasRef?.upsertAndSelectRichElement(table = grown)
                            onInlineTableCellChanged(Triple(grown.id, r + 1, 0))
                        } else {
                            onInlineTableCellChanged(Triple(selectedTbl.id, 0, 0))
                        }
                    }
                },
                onCut = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.TablePayload(selectedTbl))
                    val summary = selectedTbl.cells.joinToString("\n") { it.joinToString("\t") }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Table", summary))
                    onInlineTableCellChanged(null)
                    keyboardController?.hide()
                    viewModel.deleteTable(selectedTbl.pageId, selectedTbl.id)
                    canvasRef?.selectRichElement(null, null, null)
                    viewModel.showStatusMessage("Cut · Long-press page to paste")
                },
                onDuplicate = {
                    CanvasClipboardStore.set(CanvasClipboardPayload.TablePayload(selectedTbl))
                    val copy = viewModel.duplicateTable(selectedTbl)
                    canvasRef?.upsertAndSelectRichElement(table = copy)
                    onInlineTableCellChanged(Triple(copy.id, 0, 0))
                },
                onBringToFront = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.TABLE, selectedTbl.pageId, selectedTbl.id, toFront = true)
                    viewModel.showStatusMessage("Brought to front")
                },
                onSendToBack = {
                    canvasRef?.reorderSingleRichElement(SelectedRichKind.TABLE, selectedTbl.pageId, selectedTbl.id, toFront = false)
                    viewModel.showStatusMessage("Sent to back")
                },
                onDelete = {
                    onInlineTableCellChanged(null)
                    keyboardController?.hide()
                    viewModel.deleteTable(selectedTbl.pageId, selectedTbl.id)
                    canvasRef?.selectRichElement(null, null, null)
                },
                onDone = {
                    onInlineTableCellChanged(null)
                    keyboardController?.hide()
                    canvasRef?.selectRichElement(null, null, null)
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
