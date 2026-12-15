package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
import io.github.vlsergey.recommend4me.piece.PieceProjectionFitEvent
import io.github.vlsergey.recommend4me.piece.PieceProjections
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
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
 * again here.
 *
 * And of every name its pieces' vectors, by the projection of the pieces of every type of the tags that has one
 * ([TagVectorRepository.piecesModel]): what the tags by a work's text find the place of a tag in its chapters by — a
 * projection learnt anew ([PieceProjectionFitEvent]), every tag's pieces made again by it.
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
    private val stores: Stores,
    private val projections: PieceProjections,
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

    /** The projection of the pieces of a type learnt anew: the pieces of the tags' names made again by it. */
    @EventListener(PieceProjectionFitEvent::class) fun projectionFitted() = schedule(QUIET_SECONDS, "encoder")

    /**
     * The vectors made after the quiet, in the queue of the works; the [reason], a key the interface words, told there.
     * A failure is told in the log, and the next change plans it again.
     */
    private fun schedule(delaySeconds: Long, reason: String) =
        tasks.plan(VECTORS, Instant.now().plusSeconds(delaySeconds), reason) { fill() }

    /**
     * Makes the vector of every tag that has none by the encoder in use, and the pieces of its names by every
     * projection of the pieces; how many tags' vectors were made.
     */
    fun fill(): Int {
        val encoder = plugins.textEncoder()
        val scope = normalization.scope()
        if (encoder == null || scope == null) return 0
        val made = fill(scope, encoder)
        fillPieces(scope, encoder)
        return made
    }

    /**
     * Of every type of the [scope] with a projection of the pieces, the pieces of the names of every tag that has none
     * by it: the names read whole, as a line searched for is, a batch at a time.
     */
    private fun fillPieces(scope: TagScope, encoder: TextEncoder) {
        val pieces = projections.encoder() ?: return
        val plugin = plugins.pluginOf(encoder)
        scope.types
            .mapNotNull { stores.type(it)?.let(projections::of) }
            .distinctBy { it.projection.key }
            .forEach { fitted ->
                val model = TagVectorRepository.piecesModel(fitted.projection.key)
                val missing = scope.tags.vectors.withoutVectors(plugin, model).toSet()
                if (missing.isEmpty()) return@forEach
                val started = System.currentTimeMillis()
                val names = TagNameVectors(scope, encoder, normalization, phrases).names(missing)
                val all = names.values.flatten().distinct()
                val read = HashMap<String, List<FloatArray>>()
                all.chunked(KEEP).forEach { chunk ->
                    chunk.zip(pieces.encodeWhole(chunk, fitted.projection)) { name, e -> read[name] = e.pieces }
                }
                missing.chunked(KEEP).forEach { chunk ->
                    scope.tags.vectors.keepPieces(
                        plugin,
                        model,
                        chunk.associateWith { tag ->
                            names[tag].orEmpty().mapNotNull { n -> read[n]?.takeIf { it.isNotEmpty() } }
                        },
                    )
                }
                log.info(
                    "The pieces of {} names of {} tags read by {} in {} ms",
                    all.size,
                    missing.size,
                    model,
                    System.currentTimeMillis() - started,
                )
            }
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
