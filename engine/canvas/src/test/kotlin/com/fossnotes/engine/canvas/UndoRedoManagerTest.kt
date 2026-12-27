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
}
