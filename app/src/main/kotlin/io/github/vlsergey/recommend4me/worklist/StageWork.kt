package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.TaskCursor

/**
 * THE OWNER OF A STAGE OF THE TASKS OVER THE WORKS ([WorkStage]), as the queue does it: the work of the queue doing it
 * of the works of a scope of a type (of its [kind]), and its planning ([plan]) — what the stage does of a work, the
 * dates it keeps in the index of the list ([StageSweeps]), its own.
 */
interface StageWork {
    /** The stage it does. */
    val stage: WorkStage

    /** The kind of the works of the queue doing it: of the works of a scope of a type, each its own. */
    val kind: KeyedKind

    /** The stage of the works of the [scope] of the [typeId] planned, for the [reason], from the [cursor] on. */
    fun plan(typeId: String, scope: WorkScope, reason: String, cursor: TaskCursor)
}
