package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(OtherEncoderVectors::class.java)

/**
 * THE VECTORS OF THE ENCODERS NO LONGER IN USE DROPPED, IN THE BACKGROUND: of a source, every vector of a short text,
 * of a value's name and of a review ([PhraseVectorRepository],
 * [io.github.vlsergey.recommend4me.suggestion.ValueNameRepository],
 * [io.github.vlsergey.recommend4me.review.ReviewVectorRepository]) of an encoder other than the one in use
 * ([Plugins.textEncoder]). Nothing reads them, and a text encoded anew replaces its vector whatever encoder it was of
 * (owner, 2026-12-05: f95zone kept a million vectors of reviews by multilingual-e5-small, 777 MB, after bge-m3 took its
 * place). Planned of every source keeping some — what the data say, found by the index of the encoders
 * ([VectorsByEncoder]) — at the start and as its texts are encoded, dropped a portion at a time, how far told in the
 * log, giving way between its portions to a work the user asked for ([Tasks.outranked]).
 */
@Component
class OtherEncoderVectors(private val plugins: Plugins, private val stores: Stores, private val tasks: Tasks) {

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KeyedKind.DROP_OTHER_ENCODER_VECTORS) { left, reason ->
            left.work.source?.let { plan(it, reason) }
        }
    }

    /** Of a site keeping vectors of an encoder other than the one in use, they planned to be dropped. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val encoder = plugins.textEncoder()?.id ?: return
        val s = stores.source(event.source) ?: return
        if (keepsOther(s, encoder)) plan(s.id, "encoder")
    }

    /**
     * Texts of a source encoded by the encoder in use — every one of them anew once it took another's place: the
     * vectors of another the source keeps planned to be dropped.
     */
    @EventListener
    fun textsEncoded(event: SiteItemTextVectorChangeEvent) {
        val encoder = plugins.textEncoder()?.id ?: return
        stores.source(event.source)?.takeIf { keepsOther(it, encoder) }?.let { plan(it.id, "texts") }
    }

    /**
     * Whether the [store] keeps a vector of an encoder other than the [encoder], found by the index of the encoders.
     */
    private fun keepsOther(store: SourceStore, encoder: String) = tables(store).any { it.otherEncoder(encoder) != null }

    private fun plan(source: String, reason: String) =
        tasks.plan(Task(KeyedKind.DROP_OTHER_ENCODER_VECTORS, source = source), null, reason) { drop(source) }

    /**
     * Of the [source], the vectors of every encoder but the one in use dropped, one table after another; given way to a
     * work the user asked for, planned again to go on.
     */
    private fun drop(source: String) {
        val store = stores.source(source)
        val encoder = plugins.textEncoder()?.id
        if (store == null || encoder == null) return
        if (!tables(store).all { dropEvery(source, it, encoder) }) tasks.again("yielded")
    }

    /** Of the [table], the vectors of every encoder but the [encoder] dropped; false when it gave way before. */
    private fun dropEvery(source: String, table: VectorsByEncoder, encoder: String): Boolean {
        var other = table.otherEncoder(encoder)
        while (other != null) {
            if (!dropAll(source, table, other)) return false
            other = table.otherEncoder(encoder)
        }
        return true
    }

    /** Every vector of the [encoder] of the [table] dropped, a [PORTION] at a time; false when it gave way before. */
    private fun dropAll(source: String, table: VectorsByEncoder, encoder: String): Boolean {
        val progress = LoggedProgress(log, "$source: the vectors of $encoder dropped", table.countOf(encoder).toLong())
        var dropped = table.dropOf(encoder, PORTION)
        while (dropped > 0) {
            progress.advance(dropped.toLong())
            if (tasks.outranked) return false
            dropped = table.dropOf(encoder, PORTION)
        }
        progress.ended()
        return true
    }

    private fun tables(store: SourceStore): List<VectorsByEncoder> =
        listOf(store.textVectors.phrases, store.valueNames, store.reviewVectors)

    private companion object {
        /** The vectors dropped at a time. */
        const val PORTION = 5000
    }
}
