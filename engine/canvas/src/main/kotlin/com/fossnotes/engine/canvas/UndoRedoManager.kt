package com.fossnotes.engine.canvas

import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.StrokeMask

sealed class CanvasCommand {
    abstract val affectedPageIds: Set<String>

    data class AddStroke(val stroke: RawStrokeData) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(stroke.pageId)
    }

    data class AddStrokes(val strokes: List<RawStrokeData>) : CanvasCommand() {
        override val affectedPageIds: Set<String> = strokes.mapTo(LinkedHashSet()) { it.pageId }
    }

    data class DeleteStrokes(val strokes: List<RawStrokeData>) : CanvasCommand() {
        override val affectedPageIds: Set<String> = strokes.mapTo(LinkedHashSet()) { it.pageId }
    }

    data class UpdateStrokeMasks(
        val pageId: String,
        val before: Map<String, List<StrokeMask>>,
        val after: Map<String, List<StrokeMask>>,
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(pageId)
    }

    data class TransformStrokes(
        val pageId: String,
        val before: Map<String, DisplayTransform>,
        val after: Map<String, DisplayTransform>,
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(pageId)
    }

    data class RecolorStrokes(
        val pageId: String,
        val before: Map<String, Int>,
        val after: Map<String, Int>,
        val beforeBehavior: Map<String, Map<String, Float>> = emptyMap(),
        val afterBehavior: Map<String, Map<String, Float>> = emptyMap(),
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(pageId)
    }

    data class ReorderStrokesZOrder(
        val pageId: String,
        val before: Map<String, Long>,
        val after: Map<String, Long>,
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(pageId)
    }

    data class AddShape(val shape: ShapeItem) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(shape.pageId)
    }

    data class ReplaceRichElements(
        val beforeByPage: Map<String, PageRichElements>,
        val afterByPage: Map<String, PageRichElements>,
        val coalesceKey: String? = null,
        val recordedAtMs: Long = System.currentTimeMillis(),
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = LinkedHashSet<String>().apply {
            addAll(beforeByPage.keys)
            addAll(afterByPage.keys)
        }
    }

    data class CompositeCommand(
        val commands: List<CanvasCommand>,
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = LinkedHashSet<String>().apply {
            for (cmd in commands) addAll(cmd.affectedPageIds)
        }
    }
}

data class MutationDelta(
    val affectedPageIds: Set<String>,
    val upserted: List<RawStrokeData>,
    val deletedIds: List<String>,
    val upsertedShapes: List<ShapeItem> = emptyList(),
    val deletedShapeIds: List<String> = emptyList(),
    val richUpdatedByPage: Map<String, PageRichElements> = emptyMap(),
)

/**
 * Pure Kotlin transactional command stack supporting lossless undo/redo across
 * ink additions, deletions, non-destructive mask erasing, transforms, recolors, z-order,
 * vector shapes, and all page rich elements (images, stickers, text boxes, tables, quotes, dual links).
 */
class UndoRedoManager(
    private val maxDepth: Int = 100,
) {
    private val undoStack = ArrayDeque<CanvasCommand>()
    private val redoStack = ArrayDeque<CanvasCommand>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    fun execute(
        command: CanvasCommand,
        strokesByPage: MutableMap<String, MutableList<RawStrokeData>>,
        richByPage: MutableMap<String, PageRichElements>? = null,
    ): MutationDelta {
        val delta = applyForward(command, strokesByPage, richByPage)
        pushCommand(command)
        return delta
    }

    /**
     * Records a command that has already been applied to backing stores (for example,
     * ViewModel-initiated rich element insertions, deletions, or inline text edits).
     * Consecutive [CanvasCommand.ReplaceRichElements] with the same non-null [coalesceKey]
     * within [COALESCE_WINDOW_MS] merge into a single undo entry.
     */
    fun recordAlreadyApplied(command: CanvasCommand) {
        if (command is CanvasCommand.ReplaceRichElements && command.coalesceKey != null) {
            val top = undoStack.lastOrNull()
            if (
                top is CanvasCommand.ReplaceRichElements &&
                top.coalesceKey == command.coalesceKey &&
                (command.recordedAtMs - top.recordedAtMs) in 0L..COALESCE_WINDOW_MS
            ) {
                val mergedBefore = LinkedHashMap<String, PageRichElements>(top.beforeByPage)
                for ((pid, snap) in command.beforeByPage) {
                    if (pid !in mergedBefore) mergedBefore[pid] = snap
                }
                val mergedAfter = LinkedHashMap<String, PageRichElements>(top.afterByPage)
                mergedAfter.putAll(command.afterByPage)
                undoStack.removeLast()
                undoStack.addLast(
                    top.copy(
                        beforeByPage = mergedBefore,
                        afterByPage = mergedAfter,
                        recordedAtMs = command.recordedAtMs,
                    ),
                )
                redoStack.clear()
                return
            }
        }
        pushCommand(command)
    }

    private fun pushCommand(command: CanvasCommand) {
        undoStack.addLast(command)
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(
        strokesByPage: MutableMap<String, MutableList<RawStrokeData>>,
        richByPage: MutableMap<String, PageRichElements>? = null,
    ): MutationDelta? {
        val command = undoStack.removeLastOrNull() ?: return null
        val delta = applyBackward(command, strokesByPage, richByPage)
        redoStack.addLast(command)
        return delta
    }

    fun redo(
        strokesByPage: MutableMap<String, MutableList<RawStrokeData>>,
        richByPage: MutableMap<String, PageRichElements>? = null,
    ): MutationDelta? {
        val command = redoStack.removeLastOrNull() ?: return null
        val delta = applyForward(command, strokesByPage, richByPage)
        undoStack.addLast(command)
        return delta
    }

    private fun applyForward(
        command: CanvasCommand,
        store: MutableMap<String, MutableList<RawStrokeData>>,
        richStore: MutableMap<String, PageRichElements>?,
    ): MutationDelta = when (command) {
        is CanvasCommand.AddStroke -> {
            store.getOrPut(command.stroke.pageId) { mutableListOf() }.add(command.stroke)
            MutationDelta(command.affectedPageIds, listOf(command.stroke), emptyList())
        }
        is CanvasCommand.AddStrokes -> {
            for (s in command.strokes) {
                store.getOrPut(s.pageId) { mutableListOf() }.add(s)
            }
            MutationDelta(command.affectedPageIds, command.strokes, emptyList())
        }
        is CanvasCommand.DeleteStrokes -> {
            val ids = command.strokes.map { it.id }.toSet()
            for (pageId in command.affectedPageIds) {
                store[pageId]?.removeAll { it.id in ids }
            }
            MutationDelta(command.affectedPageIds, emptyList(), ids.toList())
        }
        is CanvasCommand.UpdateStrokeMasks -> {
            val updated = mutatePage(store, command.pageId, command.after.keys) { s ->
                command.after[s.id]?.let { s.copy(masks = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.TransformStrokes -> {
            val updated = mutatePage(store, command.pageId, command.after.keys) { s ->
                command.after[s.id]?.let { s.copy(transform = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.RecolorStrokes -> {
            val updated = mutatePage(store, command.pageId, command.after.keys) { s ->
                val nextColor = command.after[s.id] ?: s.brushColorArgb
                val nextBehavior = command.afterBehavior[s.id] ?: s.behaviorParams
                s.copy(brushColorArgb = nextColor, behaviorParams = nextBehavior)
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.ReorderStrokesZOrder -> {
            val updated = mutatePage(store, command.pageId, command.after.keys) { s ->
                command.after[s.id]?.let { s.copy(zOrder = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.AddShape -> {
            if (richStore != null) {
                val rich = richStore[command.shape.pageId] ?: PageRichElements()
                if (rich.shapes.none { it.id == command.shape.id }) {
                    richStore[command.shape.pageId] = rich.copy(shapes = rich.shapes + command.shape)
                }
            }
            MutationDelta(
                affectedPageIds = command.affectedPageIds,
                upserted = emptyList(),
                deletedIds = emptyList(),
                upsertedShapes = listOf(command.shape),
            )
        }
        is CanvasCommand.ReplaceRichElements -> {
            val updatedRich = LinkedHashMap<String, PageRichElements>(command.afterByPage.size)
            for ((pid, snap) in command.afterByPage) {
                richStore?.set(pid, snap)
                updatedRich[pid] = snap
            }
            MutationDelta(
                affectedPageIds = command.affectedPageIds,
                upserted = emptyList(),
                deletedIds = emptyList(),
                richUpdatedByPage = updatedRich,
            )
        }
        is CanvasCommand.CompositeCommand -> {
            val deltas = command.commands.map { applyForward(it, store, richStore) }
            mergeDeltas(deltas)
        }
    }

    private fun applyBackward(
        command: CanvasCommand,
        store: MutableMap<String, MutableList<RawStrokeData>>,
        richStore: MutableMap<String, PageRichElements>?,
    ): MutationDelta = when (command) {
        is CanvasCommand.AddStroke -> {
            store[command.stroke.pageId]?.removeAll { it.id == command.stroke.id }
            MutationDelta(command.affectedPageIds, emptyList(), listOf(command.stroke.id))
        }
        is CanvasCommand.AddStrokes -> {
            val ids = command.strokes.map { it.id }.toSet()
            for (pageId in command.affectedPageIds) {
                store[pageId]?.removeAll { it.id in ids }
            }
            MutationDelta(command.affectedPageIds, emptyList(), ids.toList())
        }
        is CanvasCommand.DeleteStrokes -> {
            for (stroke in command.strokes) {
                val list = store.getOrPut(stroke.pageId) { mutableListOf() }
                if (list.none { it.id == stroke.id }) {
                    list.add(stroke)
                }
            }
            MutationDelta(command.affectedPageIds, command.strokes, emptyList())
        }
        is CanvasCommand.UpdateStrokeMasks -> {
            val updated = mutatePage(store, command.pageId, command.before.keys) { s ->
                command.before[s.id]?.let { s.copy(masks = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.TransformStrokes -> {
            val updated = mutatePage(store, command.pageId, command.before.keys) { s ->
                command.before[s.id]?.let { s.copy(transform = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.RecolorStrokes -> {
            val updated = mutatePage(store, command.pageId, command.before.keys) { s ->
                val prevColor = command.before[s.id] ?: s.brushColorArgb
                val prevBehavior = command.beforeBehavior[s.id] ?: s.behaviorParams
                s.copy(brushColorArgb = prevColor, behaviorParams = prevBehavior)
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.ReorderStrokesZOrder -> {
            val updated = mutatePage(store, command.pageId, command.before.keys) { s ->
                command.before[s.id]?.let { s.copy(zOrder = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
        is CanvasCommand.AddShape -> {
            if (richStore != null) {
                val rich = richStore[command.shape.pageId]
                if (rich != null) {
                    richStore[command.shape.pageId] = rich.copy(
                        shapes = rich.shapes.filterNot { it.id == command.shape.id },
                    )
                }
            }
            MutationDelta(
                affectedPageIds = command.affectedPageIds,
                upserted = emptyList(),
                deletedIds = emptyList(),
                deletedShapeIds = listOf(command.shape.id),
            )
        }
        is CanvasCommand.ReplaceRichElements -> {
            val updatedRich = LinkedHashMap<String, PageRichElements>(command.beforeByPage.size)
            for ((pid, snap) in command.beforeByPage) {
                richStore?.set(pid, snap)
                updatedRich[pid] = snap
            }
            MutationDelta(
                affectedPageIds = command.affectedPageIds,
                upserted = emptyList(),
                deletedIds = emptyList(),
                richUpdatedByPage = updatedRich,
            )
        }
        is CanvasCommand.CompositeCommand -> {
            val deltas = ArrayList<MutationDelta>(command.commands.size)
            for (i in command.commands.lastIndex downTo 0) {
                deltas.add(applyBackward(command.commands[i], store, richStore))
            }
            mergeDeltas(deltas)
        }
    }

    private fun mergeDeltas(deltas: List<MutationDelta>): MutationDelta {
        if (deltas.isEmpty()) return MutationDelta(emptySet(), emptyList(), emptyList())
        if (deltas.size == 1) return deltas.first()
        val affectedPages = LinkedHashSet<String>()
        val upsertedById = LinkedHashMap<String, RawStrokeData>()
        val deletedIds = LinkedHashSet<String>()
        val upsertedShapesById = LinkedHashMap<String, ShapeItem>()
        val deletedShapeIds = LinkedHashSet<String>()
        val richByPage = LinkedHashMap<String, PageRichElements>()
        for (d in deltas) {
            affectedPages.addAll(d.affectedPageIds)
            for (s in d.upserted) {
                deletedIds.remove(s.id)
                upsertedById[s.id] = s
            }
            for (id in d.deletedIds) {
                upsertedById.remove(id)
                deletedIds.add(id)
            }
            for (sh in d.upsertedShapes) {
                deletedShapeIds.remove(sh.id)
                upsertedShapesById[sh.id] = sh
            }
            for (shId in d.deletedShapeIds) {
                upsertedShapesById.remove(shId)
                deletedShapeIds.add(shId)
            }
            richByPage.putAll(d.richUpdatedByPage)
        }
        return MutationDelta(
            affectedPageIds = affectedPages,
            upserted = upsertedById.values.toList(),
            deletedIds = deletedIds.toList(),
            upsertedShapes = upsertedShapesById.values.toList(),
            deletedShapeIds = deletedShapeIds.toList(),
            richUpdatedByPage = richByPage,
        )
    }

    private fun mutatePage(
        store: MutableMap<String, MutableList<RawStrokeData>>,
        pageId: String,
        targetIds: Set<String>,
        transform: (RawStrokeData) -> RawStrokeData,
    ): List<RawStrokeData> {
        val list = store[pageId] ?: return emptyList()
        val updated = mutableListOf<RawStrokeData>()
        for (i in list.indices) {
            val item = list[i]
            if (item.id in targetIds) {
                val next = transform(item)
                list[i] = next
                updated.add(next)
            }
        }
        return updated
    }

    companion object {
        const val COALESCE_WINDOW_MS: Long = 1500L
    }
}
