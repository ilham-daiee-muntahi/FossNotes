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
}
