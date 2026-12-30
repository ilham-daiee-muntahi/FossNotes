package com.fossnotes.engine.canvas

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import org.junit.Test
import kotlin.random.Random

class UndoRedoManagerTest {

    private fun makeStroke(id: String, color: Int = 0xFF000000.toInt()) = RawStrokeData(
        id = id,
        pageId = "p1",
        layerId = "l1",
        creationTimeMs = 1L,
        brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
        brushSize = 4f,
        brushColorArgb = color,
        points = listOf(StrokeSamplePoint(0f, 0f, 0L), StrokeSamplePoint(50f, 50f, 20L)),
    )

    @Test
    fun randomizedCommandSequence_undoToEmptyAndRedoToIdenticalState() {
        val manager = UndoRedoManager(maxDepth = 200)
        val store = mutableMapOf<String, MutableList<RawStrokeData>>()
        val rng = Random(42)

        repeat(40) { step ->
            val current = store["p1"].orEmpty()
            val choice = if (current.isEmpty()) 0 else rng.nextInt(5)
            when (choice) {
                0 -> manager.execute(CanvasCommand.AddStroke(makeStroke("s_$step")), store)
                1 -> {
                    val target = current.random(rng)
                    manager.execute(
                        CanvasCommand.UpdateStrokeMasks(
                            pageId = "p1",
                            before = mapOf(target.id to target.masks),
                            after = mapOf(target.id to listOf(StrokeMask.clamped(0.1f, 0.4f))),
                        ),
                        store,
                    )
                }
                2 -> {
                    val target = current.random(rng)
                    val next = target.transform.translated(rng.nextInt(-20, 20).toFloat(), rng.nextInt(-20, 20).toFloat())
                    manager.execute(
                        CanvasCommand.TransformStrokes(
                            pageId = "p1",
                            before = mapOf(target.id to target.transform),
                            after = mapOf(target.id to next),
                        ),
                        store,
                    )
                }
                3 -> {
                    val target = current.random(rng)
                    val nextColor = 0xFF000000.toInt() or rng.nextInt(0xFFFFFF)
                    manager.execute(
                        CanvasCommand.RecolorStrokes(
                            pageId = "p1",
                            before = mapOf(target.id to target.brushColorArgb),
                            after = mapOf(target.id to nextColor),
                        ),
                        store,
                    )
                }
                4 -> {
                    val target = current.random(rng)
                    manager.execute(CanvasCommand.DeleteStrokes(listOf(target)), store)
                }
            }
        }

        val finalSnapshot = store["p1"].orEmpty().associateBy { it.id }

        while (manager.canUndo) {
            manager.undo(store)
        }
        assertThat(store["p1"].orEmpty()).isEmpty()

        while (manager.canRedo) {
            manager.redo(store)
        }
        val redoneSnapshot = store["p1"].orEmpty().associateBy { it.id }
        assertThat(redoneSnapshot).isEqualTo(finalSnapshot)
    }

    @Test
    fun calligraphyStrokesAndAutoShape_undoAndRedoInExactLifoOrder() {
        val manager = UndoRedoManager()
        val strokes = mutableMapOf<String, MutableList<RawStrokeData>>()
        val rich = mutableMapOf<String, com.fossnotes.core.model.PageRichElements>()

        val c1 = makeStroke("cal_1").copy(brushFamilyId = RawStrokeData.BRUSH_CALLIGRAPHY)
        val c2 = makeStroke("cal_2").copy(brushFamilyId = RawStrokeData.BRUSH_CALLIGRAPHY)
        val shape = com.fossnotes.core.model.ShapeItem(
            id = "sh_1",
            pageId = "p1",
            layerId = "l1",
            kind = com.fossnotes.core.model.ShapeKind.LINE,
            startX = 0f,
            startY = 0f,
            endX = 120f,
            endY = 0f,
            strokeColorArgb = 0xFF000000.toInt(),
        )

        manager.execute(CanvasCommand.AddStroke(c1), strokes, rich)
        manager.execute(CanvasCommand.AddStroke(c2), strokes, rich)
        manager.execute(CanvasCommand.AddShape(shape), strokes, rich)

        assertThat(strokes["p1"]?.map { it.id }).containsExactly("cal_1", "cal_2").inOrder()
        assertThat(rich["p1"]?.shapes?.map { it.id }).containsExactly("sh_1")

        // First undo removes only the auto-recognized shape, preserving both calligraphy strokes
        val d1 = manager.undo(strokes, rich)
        assertThat(d1?.deletedShapeIds).containsExactly("sh_1")
        assertThat(rich["p1"]?.shapes).isEmpty()
        assertThat(strokes["p1"]?.map { it.id }).containsExactly("cal_1", "cal_2").inOrder()

        // Second undo removes cal_2, preserving cal_1
        val d2 = manager.undo(strokes, rich)
        assertThat(d2?.deletedIds).containsExactly("cal_2")
        assertThat(strokes["p1"]?.map { it.id }).containsExactly("cal_1")

        // Redo restores cal_2 and then sh_1
        manager.redo(strokes, rich)
        assertThat(strokes["p1"]?.map { it.id }).containsExactly("cal_1", "cal_2").inOrder()
        val r2 = manager.redo(strokes, rich)
        assertThat(r2?.upsertedShapes?.map { it.id }).containsExactly("sh_1")
        assertThat(rich["p1"]?.shapes?.map { it.id }).containsExactly("sh_1")
    }

    @Test
    fun replaceRichElements_undoesAndRedoesAllRichKindsAndAttachments() {
        val manager = UndoRedoManager()
        val strokes = mutableMapOf<String, MutableList<RawStrokeData>>()
        val rich = mutableMapOf<String, com.fossnotes.core.model.PageRichElements>()

        val image = com.fossnotes.core.model.ImageItem(
            id = "img_1",
            pageId = "p1",
            layerId = "l1",
            filePath = "/data/images/photo.png",
            x = 40f,
            y = 60f,
        )
        val sticker = com.fossnotes.core.model.ImageItem(
            id = "stk_1",
            pageId = "p1",
            layerId = "l1",
            x = 120f,
            y = 140f,
            isSticker = true,
            stickerEmoji = "⭐",
        )
        val attachment = com.fossnotes.core.model.TextBoxItem(
            id = "att_1",
            pageId = "p1",
            layerId = "l1",
            text = "lecture.pdf",
            x = 80f,
            y = 90f,
            attachmentFilePath = "/data/attachments/lecture.pdf",
            attachmentMimeType = "application/pdf",
        )
        val table = com.fossnotes.core.model.TableItem(
            id = "tbl_1",
            pageId = "p1",
            layerId = "l1",
            x = 100f,
            y = 200f,
            rows = 2,
            cols = 2,
            cells = listOf(listOf("A", "B"), listOf("C", "D")),
        )
        val quote = com.fossnotes.core.model.QuoteMarkupItem(
            id = "q_1",
            pageId = "p1",
            kind = com.fossnotes.core.model.QuoteMarkupKind.HIGHLIGHT,
            colorArgb = 0x55FFEB3B,
            rects = listOf(com.fossnotes.core.model.Rect2D(0f, 0f, 100f, 20f)),
            quotedText = "Important",
        )
        val link = com.fossnotes.core.model.DualLinkItem(
            id = "dl_1",
            sourceNoteId = "n0",
            sourcePageId = "p0",
            sourceRect = com.fossnotes.core.model.Rect2D(0f, 0f, 50f, 50f),
            targetNoteId = "n1",
            targetPageId = "p1",
            targetX = 120f,
            targetY = 140f,
            label = "Snip Link",
        )

        val empty = com.fossnotes.core.model.PageRichElements()
        val populated = com.fossnotes.core.model.PageRichElements(
            textBoxes = listOf(attachment),
            images = listOf(image, sticker),
            tables = listOf(table),
            quotes = listOf(quote),
            dualLinks = listOf(link),
        )

        // Simulate ViewModel-applied insertion followed by canvas deletion
        rich["p1"] = populated
        manager.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(
                beforeByPage = mapOf("p1" to empty),
                afterByPage = mapOf("p1" to populated),
            ),
        )
        assertThat(manager.canUndo).isTrue()

        val undoDelta = manager.undo(strokes, rich)
        assertThat(undoDelta?.richUpdatedByPage?.get("p1")).isEqualTo(empty)
        assertThat(rich["p1"]).isEqualTo(empty)
        assertThat(manager.canUndo).isFalse()
        assertThat(manager.canRedo).isTrue()

        val redoDelta = manager.redo(strokes, rich)
        assertThat(redoDelta?.richUpdatedByPage?.get("p1")).isEqualTo(populated)
        assertThat(rich["p1"]).isEqualTo(populated)
        assertThat(rich["p1"]?.images?.map { it.id }).containsExactly("img_1", "stk_1").inOrder()
        assertThat(rich["p1"]?.textBoxes?.single()?.attachmentFilePath).isEqualTo("/data/attachments/lecture.pdf")
        assertThat(rich["p1"]?.tables?.single()?.cells).containsExactly(listOf("A", "B"), listOf("C", "D")).inOrder()
        assertThat(rich["p1"]?.quotes?.single()?.id).isEqualTo("q_1")
        assertThat(rich["p1"]?.dualLinks?.single()?.id).isEqualTo("dl_1")
    }

    @Test
    fun compositeCommand_clearPageAndMixedDelete_undoAndRedoAtomically() {
        val manager = UndoRedoManager()
        val stroke = makeStroke("s_1")
        val image = com.fossnotes.core.model.ImageItem(id = "img_1", pageId = "p1", layerId = "l1", filePath = "/tmp/a.png", x = 10f, y = 20f)
        val textBox = com.fossnotes.core.model.TextBoxItem(id = "tb_1", pageId = "p1", layerId = "l1", text = "Hello", x = 30f, y = 40f)
        val initialRich = com.fossnotes.core.model.PageRichElements(textBoxes = listOf(textBox), images = listOf(image))
        val emptyRich = com.fossnotes.core.model.PageRichElements()

        val strokes = mutableMapOf("p1" to mutableListOf(stroke))
        val rich = mutableMapOf("p1" to initialRich)

        val clearCmd = CanvasCommand.CompositeCommand(
            listOf(
                CanvasCommand.DeleteStrokes(listOf(stroke)),
                CanvasCommand.ReplaceRichElements(
                    beforeByPage = mapOf("p1" to initialRich),
                    afterByPage = mapOf("p1" to emptyRich),
                ),
            ),
        )
        val execDelta = manager.execute(clearCmd, strokes, rich)
        assertThat(execDelta.deletedIds).containsExactly("s_1")
        assertThat(execDelta.richUpdatedByPage["p1"]).isEqualTo(emptyRich)
        assertThat(strokes["p1"]).isEmpty()
        assertThat(rich["p1"]).isEqualTo(emptyRich)

        val undoDelta = manager.undo(strokes, rich)
        assertThat(undoDelta?.upserted?.map { it.id }).containsExactly("s_1")
        assertThat(undoDelta?.richUpdatedByPage?.get("p1")).isEqualTo(initialRich)
        assertThat(strokes["p1"]?.map { it.id }).containsExactly("s_1")
        assertThat(rich["p1"]).isEqualTo(initialRich)

        val redoDelta = manager.redo(strokes, rich)
        assertThat(redoDelta?.deletedIds).containsExactly("s_1")
        assertThat(redoDelta?.richUpdatedByPage?.get("p1")).isEqualTo(emptyRich)
        assertThat(strokes["p1"]).isEmpty()
        assertThat(rich["p1"]).isEqualTo(emptyRich)
    }

    @Test
    fun recordAlreadyApplied_coalescesRapidTextBoxEditsWithinWindow() {
        val manager = UndoRedoManager()
        val strokes = mutableMapOf<String, MutableList<RawStrokeData>>()
        val rich = mutableMapOf<String, com.fossnotes.core.model.PageRichElements>()

        val v0 = com.fossnotes.core.model.PageRichElements(
            textBoxes = listOf(com.fossnotes.core.model.TextBoxItem(id = "tb_1", pageId = "p1", layerId = "l1", text = "", x = 10f, y = 20f)),
        )
        val v1 = v0.copy(textBoxes = listOf(v0.textBoxes.single().copy(text = "H")))
        val v2 = v0.copy(textBoxes = listOf(v0.textBoxes.single().copy(text = "He")))
        val v3 = v0.copy(textBoxes = listOf(v0.textBoxes.single().copy(text = "Hello")))
        val v4 = v0.copy(textBoxes = listOf(v0.textBoxes.single().copy(text = "Hello!")))

        rich["p1"] = v4
        manager.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(mapOf("p1" to v0), mapOf("p1" to v1), coalesceKey = "tb_tb_1", recordedAtMs = 1_000L),
        )
        manager.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(mapOf("p1" to v1), mapOf("p1" to v2), coalesceKey = "tb_tb_1", recordedAtMs = 1_400L),
        )
        manager.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(mapOf("p1" to v2), mapOf("p1" to v3), coalesceKey = "tb_tb_1", recordedAtMs = 2_000L),
        )
        // Beyond the 1500 ms window from previous edit (2000 -> 4000) => separate undo step
        manager.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(mapOf("p1" to v3), mapOf("p1" to v4), coalesceKey = "tb_tb_1", recordedAtMs = 4_000L),
        )

        manager.undo(strokes, rich)
        assertThat(rich["p1"]?.textBoxes?.single()?.text).isEqualTo("Hello")

        manager.undo(strokes, rich)
        assertThat(rich["p1"]?.textBoxes?.single()?.text).isEqualTo("")
        assertThat(manager.canUndo).isFalse()

        manager.redo(strokes, rich)
        assertThat(rich["p1"]?.textBoxes?.single()?.text).isEqualTo("Hello")
        manager.redo(strokes, rich)
        assertThat(rich["p1"]?.textBoxes?.single()?.text).isEqualTo("Hello!")
    }
}
