package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.part.PartVectors
import io.github.vlsergey.recommend4me.piece.PieceProjections
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.WorkTagUniverses
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TextTags::class.java)

/**
 * A user's answer on a tag offered by a passage was kept: the model of the closeness is fitted anew after the quiet.
 */
data class TagTextAnswerEvent(private val source: String)

/** A place of a tag in a work's text: the pieces [from] until [to] of the part [partId]. */
class TagPlace(val partId: String, val from: Int, val to: Int)

/**
 * The tags offered by a work's text, whether some of its chapters' windows and pieces are still to be made, and whether
 * the model is fitted.
 */
class TextTagList(val pending: Boolean, val fitted: Boolean, val tags: List<TextTag>)

/**
 * THE TAGS A WORK'S OWN TEXT IS CLOSEST TO — a list apart from the model's chances, which come of a matrix of features
 * and ids (the user, 2026-10-21): every tag's place in the work's chapters found at the asking, of the vectors kept —
 * the windows' and the pieces' the chapters are encoded with for the search by meaning
 * ([io.github.vlsergey.recommend4me.part.PartVectors]), the tags' names' and their pieces' ([TagPlaces]); no vector
 * made for this alone (owner, 2026-12-02: "remove the paragraphs' vectors, replace the tags by the text by the search
 * by meaning"; "find the closest pieces, not a wide window"). Not offered: a tag the site gives the work, one answered
 * on, one ignored, and a place answered on for that tag. Of a type with no projection of the pieces, none.
 *
 * The user's three answers on a tag and its place ([TagTextVerdict]) teach the model of the closeness ([TagTextModel]),
 * fitted in the queue of the computations once they pause; fitted, it gives every tag its chance by the closeness of
 * its place, and the tags are ordered by it.
 */
@Service
class TextTags(
    private val stores: Stores,
    private val plugins: Plugins,
    databases: Databases,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
    private val projections: PieceProjections,
    private val universes: WorkTagUniverses,
    private val chapters: PartVectors,
) {
    private val models = TagTextModelRepository(databases.dictionaries.dsl)

    /** The tags offered by the text of the item; null when its source has no tags. */
    fun of(store: SourceStore, itemId: Long): TextTagList? =
        store.tagFacets.firstOrNull()?.let { facet ->
            readingOf(store)?.let { offered(store, facet, itemId, it) }
                ?: TextTagList(pending = false, fitted = false, tags = emptyList())
        }

    /** The tags of the [facet] offered by the text of the item, their places found by the [reading]. */
    private fun offered(store: SourceStore, facet: String, itemId: Long, reading: PieceReading): TextTagList {
        val model = models.read()
        val started = System.currentTimeMillis()
        val left = leftOut(store, facet, itemId)
        val held =
            store.tags.vectors.vectors(reading.plugin, reading.encoder.id).filterKeys {
                TagRepository.idOf(it) !in left
            }
        // A tag of a universe the work is not of, never offered
        val barred = universes.barred(store, itemId, held.keys.mapNotNull(TagRepository::idOf))
        val vectors = held.filterKeys { TagRepository.idOf(it) !in barred }
        var windows = 0
        val tags =
            TagPlaces(store, itemId, reading, store.tagTextAnswers.ofItem(itemId)).found(vectors, model) {
                windows = it
            }
        val waiting = store.parts.workWindows.pending(itemId, reading.windowsSince, reading.fitted.projection.key)
        log.info(
            "{}: {} tags held against {} windows of {}, their places by the pieces, in {} ms",
            store.id,
            vectors.size,
            windows,
            itemId,
            System.currentTimeMillis() - started,
        )
        return TextTagList(waiting, model != null, tags)
    }

    /**
     * What the pieces of the works of the [store]'s type and of the tags' names are read with; null of no encoder of
     * texts or of pieces, or of a type with no projection of the pieces learnt.
     */
    private fun readingOf(store: SourceStore): PieceReading? {
        val encoder = plugins.textEncoder()
        val pieces = projections.encoder()
        val fitted = stores.type(store.type)?.let(projections::of)
        return if (encoder == null || pieces == null || fitted == null) null
        else
            PieceReading(encoder, pieces, fitted, plugins.pluginOf(encoder), chapters.windowsSince(store.type, encoder))
    }

    /**
     * The tags not offered for the item: the site's, those answered on, those ignored — and of the tags' hierarchy,
     * those its answers tell already: above a tag it has, under a tag it has not.
     */
    private fun leftOut(store: SourceStore, facet: String, itemId: Long): Set<Long> {
        val from = store.schema.facet(facet)?.examplesFrom
        // The work's own site's tags alone, and their bindings by their keys
        val own = from?.let { f -> store.items.facetsOf(listOf(itemId))[itemId]?.get(f) }.orEmpty()
        val bound = store.tags.bindingsOf(store.id, own)
        val site = own.mapNotNull { bound[it] }
        val answers = store.corrections.facetsOf(itemId).filter { it.facet == facet }
        val answered = answers.mapNotNull { it.key.tag }
        val rejected = answers.filter { !it.added }.mapNotNull { it.key.tag }.toSet()
        // Of the tags' hierarchy: a tag above one the work has — the site's or the user's yes — it has
        // too; a tag under one the user said it has not, it has not either. Neither is asked again
        val hierarchy = store.hierarchies()[facet]
        val has = (site.filter { it !in rejected } + answers.filter { it.added }.mapNotNull { it.key.tag }).toSet()
        val implied = hierarchy?.let { h -> has.flatMap(h::ancestors) }.orEmpty()
        val denied = hierarchy?.let { h -> rejected.flatMap(h::descendants) }.orEmpty()
        val ignored = store.ignoredTags()[facet].orEmpty().mapNotNull { it.tag }
        return (site + answered + ignored + implied + denied).toSet()
    }

    /**
     * The user's [verdict] on the tag [key] by the place [from] until [to] of the part [partId] (its pieces): kept with
     * the closeness of the two now; of [TagTextVerdict.YES], the tag answered on the work as added beside. False when
     * there is no such tag or place.
     */
    fun answer(store: SourceStore, itemId: Long, key: String, place: TagPlace, verdict: TagTextVerdict): Boolean {
        val facet = store.tagFacets.firstOrNull()
        val tag = key.toLongOrNull()
        val held = if (facet != null && tag != null) heldAgainst(store, itemId, tag, place) else null
        if (facet != null && tag != null && held != null) {
            val (hash, closeness) = held
            val now = Instant.now()
            store.tagTextAnswers.answer(
                TagTextAnswer(itemId, tag, place.partId, place.from, hash, verdict, closeness.toFloat()),
                now,
            )
            if (verdict == TagTextVerdict.YES) {
                store.corrections.setNormative(itemId, facet, ValueKey.Tag(tag), true, now, saidBy = null)
                events.publishEvent(WorkFieldChangeEvent(store.type, store.id, listOf(itemId), facet))
            }
            events.publishEvent(TagTextAnswerEvent(store.id))
        }
        return held != null
    }

    /**
     * The hash of the text of the [place] and its closeness to the [tag] now, by the pieces of the tag's closest name;
     * null when the pieces are not read, the part has no such pieces or its text changed, or no name of the tag has
     * pieces.
     */
    private fun heldAgainst(store: SourceStore, itemId: Long, tag: Long, place: TagPlace): Pair<String, Double>? {
        val reading = readingOf(store) ?: return null
        val own = store.parts.pieces.ofParts(itemId, listOf(place.partId), reading.fitted.projection.key)[place.partId]
        val text = own?.let { store.parts.text(itemId, place.partId, TextForm.ORIGINAL)?.second }
        // The text as its pieces were made of it: as many pieces
        val said = text?.let { t ->
            reading.pieces
                .pieceSpans(t)
                .takeIf { it.size == own.size / reading.fitted.codebook.bytes }
                ?.let {
                    spanText(t, it, place.from, place.to)
                }
        }
        val names = said?.let { reading.namesOf(store, listOf(tag))[tag] }.orEmpty()
        val closeness = own?.let { ClosestSpans.scoreOf(reading.fitted.codebook, it, place.from, place.to, names) }
        return if (said == null || closeness == null) null else Vectors.hash(said) to closeness
    }

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(FITTING.kind) { _, _ -> answered() }
    }

    /** An answer kept ([TagTextAnswerEvent]): the model fitted anew once the answers pause. */
    @EventListener(TagTextAnswerEvent::class)
    fun answered() = tasks.plan(FITTING, Instant.now().plusSeconds(QUIET_SECONDS), REASON) { fit() }

    /** The model fitted of every source's answers and kept; none while there are not answers of both kinds. */
    fun fit() {
        val answers = stores.sources.flatMap { it.tagTextAnswers.teaching() }
        val model = TagTextModel.fit(answers)
        models.keep(model, answers.groupingBy { it.tag }.eachCount(), Instant.now())
        log.info(
            "The model of the tags' closeness to the texts fitted of {} answers: {}",
            answers.size,
            model?.let {
                "slope %.2f, intercept %.2f, %d tags' own biases".format(it.slope, it.intercept, it.bias.size)
            } ?: "none, not answers of both kinds",
        )
    }

    private companion object {
        /** The quiet after an answer before the model is fitted: the user answers in a row. */
        const val QUIET_SECONDS = 10L

        private val FITTING = Task(WholeKind.FIT_TAG_TEXT_MODEL)

        /** Why the model is fitted, as the queue of the works tells it. */
        const val REASON = "tagByText"
    }
}
