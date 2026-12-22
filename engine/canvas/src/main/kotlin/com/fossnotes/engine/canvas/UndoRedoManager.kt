package com.fossnotes.engine.canvas

import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.RawStrokeData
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
    ) : CanvasCommand() {
        override val affectedPageIds: Set<String> = setOf(pageId)
    }
}

data class MutationDelta(
    val affectedPageIds: Set<String>,
    val upserted: List<RawStrokeData>,
    val deletedIds: List<String>,
)

/**
 * Pure Kotlin transactional command stack supporting lossless undo/redo across
 * ink additions, deletions, non-destructive mask erasing, transforms, and recolors.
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
    ): MutationDelta {
        val delta = applyForward(command, strokesByPage)
        undoStack.addLast(command)
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        return delta
    }

    fun undo(strokesByPage: MutableMap<String, MutableList<RawStrokeData>>): MutationDelta? {
        val command = undoStack.removeLastOrNull() ?: return null
        val delta = applyBackward(command, strokesByPage)
        redoStack.addLast(command)
        return delta
    }

    fun redo(strokesByPage: MutableMap<String, MutableList<RawStrokeData>>): MutationDelta? {
        val command = redoStack.removeLastOrNull() ?: return null
        val delta = applyForward(command, strokesByPage)
        undoStack.addLast(command)
        return delta
    }

    private fun applyForward(
        command: CanvasCommand,
        store: MutableMap<String, MutableList<RawStrokeData>>,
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
                command.after[s.id]?.let { s.copy(brushColorArgb = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
    }

    private fun applyBackward(
        command: CanvasCommand,
        store: MutableMap<String, MutableList<RawStrokeData>>,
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
                command.before[s.id]?.let { s.copy(brushColorArgb = it) } ?: s
            }
            MutationDelta(command.affectedPageIds, updated, emptyList())
        }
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
}
