package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.textvector.PhraseVectors
import java.time.Instant
import kotlin.math.sqrt
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(TagVectors::class.java)

/**
 * THE VECTORS OF THE TAGS, MADE IN THE BACKGROUND: of every normalized tag that has none by the text encoder in use —
 * found by a join, not by reading every tag — one of every name of it, its sites' tags' and its entries', kept in the
 * dictionaries ([TagVectorRepository.vectors]): a tag is alike by the best of its names, so a synonym added finds more
 * and blurs nothing. A tag whose names change loses its vectors there ([TagVectorRepository.forgetVectors]) and is made
 * again here. The pieces of the names, what the tags by a work's text find the place of a tag in its chapters by, are
 * read as they are asked for and kept nowhere ([io.github.vlsergey.recommend4me.tagtext.TextTags]).
 *
 * Made after any change of the tags — the user's word on them, the sites' tags bound anew as works come — once the
 * changes have paused, and five minutes after the start. The screen of the tags reads the vectors kept; a tag without
 * one yet is alike nothing for a while.
 */
@Component
class TagVectors(
    private val normalization: TagNormalization,
    private val plugins: Plugins,
    private val phrases: PhraseVectors,
    private val tasks: Tasks,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(VECTORS.kind) { _, reason -> schedule(START_DELAY_SECONDS, reason) }
    }

    @EventListener(TagChangeEvent::class) fun tagsChanged() = schedule(QUIET_SECONDS, "tags")

    /**
     * Works came with sites' tags not bound yet, bound now ([TagNormalization]): new tags among them, or a name more of
     * a tag. A work changed or removed otherwise makes no tag nor name (owner, 2026-12-15: "why does a removal of works
     * touch the vectors of the tags?").
     */
    @EventListener(SiteTagBindingChangeEvent::class) fun tagsBound() = schedule(QUIET_SECONDS, "items")

    /**
     * A site named the synonyms of its tags: bound to their tags at once ([TagNormalization]), each a name more of its
     * tag.
     */
    @EventListener(SiteTagSynonymChangeEvent::class) fun synonymsSet() = schedule(QUIET_SECONDS, "synonyms")

    /**
     * The vectors made after the quiet, in the queue of the works; the [reason], a key the interface words, told there.
     * A failure is told in the log, and the next change plans it again.
     */
    private fun schedule(delaySeconds: Long, reason: String) =
        tasks.plan(VECTORS, Instant.now().plusSeconds(delaySeconds), reason) { fill() }

    /** Makes the vector of every tag that has none by the encoder in use; how many tags' vectors were made. */
    fun fill(): Int {
        val encoder = plugins.textEncoder()
        val scope = normalization.scope()
        if (encoder == null || scope == null) return 0
        return fill(scope, encoder)
    }

    private fun fill(scope: TagScope, encoder: TextEncoder): Int {
        val plugin = plugins.pluginOf(encoder)
        val missing = scope.tags.vectors.withoutVectors(plugin, encoder.id).toSet()
        if (missing.isEmpty()) return 0
        val started = System.currentTimeMillis()
        val ofTag = TagNameVectors(scope, encoder, normalization, phrases).of(missing)
        // Every tag without a vector is kept with one — of no name, an empty one — not asked again till its names
        // change
        missing.chunked(KEEP).forEach { chunk ->
            scope.tags.vectors.keepVectors(
                plugin,
                encoder.id,
                chunk.associateWith { tag -> ofTag[tag].orEmpty().mapNotNull(::unit) },
            )
        }
        log.info(
            "Vectors of {} tags made by {} ({}) in {} ms",
            missing.size,
            encoder.id,
            plugin,
            System.currentTimeMillis() - started,
        )
        return missing.size
    }

    companion object {
        /** After the start: the sources read, the encoder loaded, the first fittings under way. */
        private const val START_DELAY_SECONDS = 5 * 60L

        /** The quiet after a change: a page is sent several times as it grows, the user answers in a row. */
        private const val QUIET_SECONDS = 10L

        /** Tags written at once. */
        private const val KEEP = 500

        /** The making of the vectors, as the queue of the works tells it. */
        private val VECTORS = Task(KeyedKind.ENCODE_TAG_NAMES)

        /** [v] of unit length; null of a vector of nought. */
        fun unit(v: FloatArray): FloatArray? {
            val norm = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().takeIf { it > 0 } ?: return null
            return FloatArray(v.size) { v[it] / norm }
        }

        /**
         * How alike two sets of names are: the best cosine of a name of one and a name of the other; nought of an empty
         * one.
         */
        fun likeness(a: List<FloatArray>, b: List<FloatArray>): Double =
            a.maxOfOrNull { x -> b.maxOfOrNull { y -> x.indices.sumOf { (x[it] * y[it]).toDouble() } } ?: 0.0 } ?: 0.0
    }
}
