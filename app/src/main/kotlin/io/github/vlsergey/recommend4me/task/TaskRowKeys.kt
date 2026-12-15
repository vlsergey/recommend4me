package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.database.app.tables.references.TASK
import io.github.vlsergey.recommend4me.source.Source
import org.jooq.Condition

/**
 * THE KEY OF THE ROW OF A WORK in the queue (`task`; owner, 2026-12-15: "the key is the code, the type of the source
 * and the key of the source"): its kind, the content type it is of — a work of a source of the type of its source, of
 * the [sources] installed — and its source.
 */
internal class TaskRowKeys(private val sources: List<Source>) {
    /** The row of the [work]. */
    fun of(work: Task<*>): Condition =
        TASK.WHAT.eq(work.what.value)
            .and(TASK.TYPE_ID.isNotDistinctFrom(typeOf(work)))
            .and(TASK.SOURCE_ID.isNotDistinctFrom(work.source))

    /** The content type of the [work]: the one it names, or its source's. */
    fun typeOf(work: Task<*>): String? =
        work.type
            ?: work.source?.let { s ->
                sources.firstOrNull { it.id == s }?.contentType ?: error("No source $s of the work $work")
            }

    companion object {
        /** The scope of the [work]: of a source, of a content type, or common to every work and site. */
        fun scopeOf(work: Task<*>): String =
            when {
                work.source != null -> "source"
                work.type != null -> "type"
                else -> "common"
            }
    }
}
