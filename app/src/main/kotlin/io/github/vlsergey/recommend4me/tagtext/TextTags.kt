package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.vector.Vectors
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TextTags::class.java)

/**
 * A user's answer on a tag offered by a passage was kept: the model of the closeness is fitted anew after the quiet.
 */
data class TagTextAnswerEvent(val source: String)

/**
 * A tag offered by the text: its key, closeness, chance when the model is fitted, the passage quoted, and the address
 * it is read at on the site ([url]).
 */
class TextTag(
    val key: String,
    val closeness: Double,
    val chance: Double?,
    val partId: String,
    val partTitle: String?,
    val passage: Int,
    val quote: String,
    val url: String,
)

/** A tag of the [key] found close to a work's [passage]: its [closeness], and its [chance] by the model when fitted. */
private class TextTagFound(val key: String, val closeness: Double, val chance: Double?, val passage: Passage)

/** The first words of a passage its address on the site scrolls to. */
private const val FRAGMENT_WORDS = 8

/**
 * Where the passage [quote] is read on the site: the page of its part, with a text fragment of its first words — the
 * browser scrolls to them and marks them (`#:~:text=`).
 */
private fun placeOf(store: SourceStore, siteId: String, partId: String, quote: String): String {
    val words =
        quote
            .lineSequence()
            .first()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(FRAGMENT_WORDS)
            .joinToString(" ")
    // The dash, the comma and the ampersand are the fragment's own marks: escaped in the text
    val fragment = URLEncoder.encode(words, StandardCharsets.UTF_8).replace("+", "%20").replace("-", "%2D")
    return "${store.source.partUrl(siteId, partId)}#:~:text=$fragment"
}

/** The characters of the [text] its window [span] covers, as the encoder read them: what a passage's hash is of. */
private fun passageOf(text: String, span: IntRange): String = text.substring(span.first, span.last + 1)

/**
 * The window [span] of the [text] as it is quoted: widened to the words it begins and ends in — a window is cut by the
 * pieces the encoder reads, a word's middle as well — and stripped.
 */
private fun quoteOf(text: String, span: IntRange): String {
    var from = span.first
    while (from > 0 && !text[from - 1].isWhitespace()) from--
    var to = span.last + 1
    while (to < text.length && !text[to].isWhitespace()) to++
    return text.substring(from, to).trim()
}

/**
 * The tags offered by a work's text, whether some of its chapters' windows are still to be encoded, and whether the
 * model is fitted.
 */
class TextTagList(val pending: Boolean, val fitted: Boolean, val tags: List<TextTag>)

/**
 * THE TAGS A WORK'S OWN TEXT IS CLOSEST TO — a list apart from the model's chances, which come of a matrix of features
 * and ids (the user, 2026-10-21): every tag held against every passage of the work's chapters, at the asking, of the
 * vectors kept — the windows' the chapters are encoded by for the search by meaning
 * ([io.github.vlsergey.recommend4me.part.PartVectors]), the tags' names' ([ClosestPassages]); no vector made for this
 * alone (owner, 2026-12-02: "remove the paragraphs' vectors, replace the tags by the text by the search by meaning"). A
 * tag's closeness is the mean of its three closest passages, by its closest name; its closest passage quoted beside it,
 * widened to whole words. Not offered: a tag the site gives the work, one answered on, one ignored, and a passage
 * answered on for that tag.
 *
 * The user's three answers on a tag and its passage ([TagTextVerdict]) teach the model of the closeness
 * ([TagTextModel]), fitted in the queue of the computations once they pause; fitted, it gives every tag its chance by
 * its quoted passage, and the tags are ordered by it.
 */
@Service
class TextTags(
    private val stores: Stores,
    private val plugins: Plugins,
    databases: Databases,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
) {
    private val models = TagTextModelRepository(databases.dictionaries.dsl)

    /** The tags offered by the text of the item; null when its source has no tags. */
    fun of(store: SourceStore, itemId: Long): TextTagList? {
        val facet = store.tagFacets.firstOrNull() ?: return null
        val encoder = plugins.textEncoder()
        return if (encoder == null) TextTagList(pending = false, fitted = false, tags = emptyList())
        else offered(store, facet, itemId, encoder)
    }

    /**
     * The tags of the [facet] offered by the text of the item, of the windows of its chapters as the [encoder] encoded
     * them: none while none is encoded, and none of a tag left out ([leftOut]).
     */
    private fun offered(store: SourceStore, facet: String, itemId: Long, encoder: TextEncoder): TextTagList {
        val model = models.read()
        val started = System.currentTimeMillis()
        val answers = store.tagTextAnswers.ofItem(itemId)
        val passages = passagesOf(store, itemId, encoder, answers.map { it.partId }.toSet())
        val waiting = store.parts.workWindows.pending(itemId, encoder.windowsId)
        val vectors =
            if (passages.isEmpty()) emptyMap()
            else {
                val left = leftOut(store, facet, itemId)
                store.tags.vectors.vectors(plugins.pluginOf(encoder), encoder.id).filterKeys { it !in left }
            }
        if (vectors.isEmpty()) return TextTagList(waiting, model != null, emptyList())
        val answered = answers.mapNotNull { a -> a.hash?.let { a.tag to it } }.toSet()
        val tags = quoted(store, itemId, encoder, closest(passages, vectors, answered, model))
        log.info(
            "{}: {} tags held against {} passages of {} in {} ms",
            store.id,
            vectors.size,
            passages.size,
            itemId,
            System.currentTimeMillis() - started,
        )
        return TextTagList(waiting, model != null, tags)
    }

    /**
     * Every window of the item's chapters encoded by the [encoder], a passage each in the parts' order; of the parts
     * [answered] on, every passage with the hash of its text — the text read and cut again —, to be told apart.
     */
    private fun passagesOf(
        store: SourceStore,
        itemId: Long,
        encoder: TextEncoder,
        answered: Set<String>,
    ): List<Passage> {
        val windows = store.parts.workWindows.byPart(itemId, encoder.windowsId)
        val texts = store.parts.textsOf(itemId, answered.filter { it in windows })
        return windows.flatMap { (part, vectors) ->
            val spans = texts[part]?.let(encoder::windowSpans)?.takeIf { it.size == vectors.size }
            vectors.mapIndexed { i, v ->
                Passage(part, i, v, spans?.let { Vectors.hash(passageOf(texts.getValue(part), it[i])) })
            }
        }
    }

    /**
     * The tags of [vectors] (a tag's key to its names' vectors) closest to the work's [passages], the likeliest first
     * by the [model] when it is fitted, else the closest: a tag's closeness the mean of its closest passages not
     * [answered] on for it, its closest quoted.
     */
    private fun closest(
        passages: List<Passage>,
        vectors: Map<String, List<FloatArray>>,
        answered: Set<Pair<Long, String>>,
        model: TagTextModel?,
    ): List<TextTagFound> {
        val tags = vectors.keys.toList()
        val tagIds = LongArray(tags.size) { tags[it].toLong() }
        val found = ClosestPassages.of(passages, tagIds, vectors.values, answered)
        return tags.indices
            .filter { found.at[it][0] >= 0 }
            .map { t ->
                val kept = found.best[t].filter { it > Double.NEGATIVE_INFINITY }
                val closeness = kept.average()
                val chance = model?.chance(tagIds[t], found.best[t][0])
                Triple(t, closeness, chance)
            }
            .sortedByDescending { (_, closeness, chance) -> chance ?: closeness }
            .take(SHOWN)
            .map { (t, closeness, chance) -> TextTagFound(tags[t], closeness, chance, passages[found.at[t][0]]) }
    }

    /**
     * The tags [found] with their closest passages quoted, of their parts' texts cut as the [encoder] cut them; one
     * whose text is gone, or cut otherwise than its windows were, left out.
     */
    private fun quoted(
        store: SourceStore,
        itemId: Long,
        encoder: TextEncoder,
        found: List<TextTagFound>,
    ): List<TextTag> {
        // The site names the work by its own id: the addresses of its chapters are of it
        val site = store.items.siteIdOf(itemId) ?: return emptyList()
        val parts =
            found
                .map { it.passage.partId }
                .distinct()
                .mapNotNull { part ->
                    store.parts.text(itemId, part)?.let { (stored, text) ->
                        part to Triple(stored.title, text, encoder.windowSpans(text))
                    }
                }
                .toMap()
        return found.mapNotNull { f ->
            val passage = f.passage
            parts[passage.partId]?.let { (title, text, spans) ->
                spans.getOrNull(passage.number)?.let { span ->
                    val quote = quoteOf(text, span)
                    TextTag(
                        f.key,
                        f.closeness,
                        f.chance,
                        passage.partId,
                        title,
                        passage.number,
                        quote,
                        placeOf(store, site, passage.partId, quote),
                    )
                }
            }
        }
    }

    /**
     * The tags not offered for the item: the site's, those answered on, those ignored — and of the tags' hierarchy,
     * those its answers tell already: above a tag it has, under a tag it has not.
     */
    private fun leftOut(store: SourceStore, facet: String, itemId: Long): Set<String> {
        val from = store.schema.facet(facet)?.examplesFrom
        // The work's own site's tags alone, and their bindings by their keys
        val own = from?.let { f -> store.items.facetsOf(listOf(itemId))[itemId]?.get(f) }.orEmpty()
        val bound = store.tags.bindingsOf(store.id, own)
        val site = own.mapNotNull { bound[it]?.let(TagRepository::key) }
        val answers = store.corrections.facetsOf(itemId).filter { it.facet == facet }
        val rejected = answers.filter { !it.added }.map { it.key }.toSet()
        // Of the tags' hierarchy: a tag above one the work has — the site's or the user's yes — it has
        // too; a tag under one the user said it has not, it has not either. Neither is asked again
        val hierarchy = store.hierarchies()[facet]
        val has = (site.filter { it !in rejected } + answers.filter { it.added }.map { it.key }).toSet()
        val implied = hierarchy?.let { h -> has.flatMap(h::ancestors) }.orEmpty()
        val denied = hierarchy?.let { h -> rejected.flatMap(h::descendants) }.orEmpty()
        return (site + answers.map { it.key } + store.ignoredTags()[facet].orEmpty() + implied + denied).toSet()
    }

    /**
     * The user's [verdict] on the tag [key] by the passage [passage] of the part [partId]: kept with the closeness of
     * the two now; of [TagTextVerdict.YES], the tag answered on the work as added beside. False when there is no such
     * tag or passage.
     */
    fun answer(
        store: SourceStore,
        itemId: Long,
        key: String,
        partId: String,
        passage: Int,
        verdict: TagTextVerdict,
    ): Boolean {
        val facet = store.tagFacets.firstOrNull()
        val tag = key.toLongOrNull()
        val held = if (facet != null && tag != null) heldAgainst(store, itemId, tag, partId, passage) else null
        if (facet != null && tag != null && held != null) {
            val (hash, closeness) = held
            val now = Instant.now()
            store.tagTextAnswers.answer(
                TagTextAnswer(itemId, tag, partId, passage, hash, verdict, closeness.toFloat()),
                now,
            )
            if (verdict == TagTextVerdict.YES) {
                store.corrections.setFacet(itemId, facet, key, true, null, now)
                events.publishEvent(WorkFieldChangeEvent(store.type, store.id, itemId, facet))
            }
            events.publishEvent(TagTextAnswerEvent(store.id))
        }
        return held != null
    }

    /**
     * The hash of the text of the passage [passage] of the part [partId] and its closeness to the [tag] now, by the
     * tag's closest name; null when there is no encoder of texts, no such passage encoded, or no name of the tag
     * encoded.
     */
    private fun heldAgainst(
        store: SourceStore,
        itemId: Long,
        tag: Long,
        partId: String,
        passage: Int,
    ): Pair<String, Double>? {
        val encoder = plugins.textEncoder() ?: return null
        val vector = store.parts.workWindows.ofPart(itemId, partId, encoder.windowsId)?.getOrNull(passage)
        val text = vector?.let { store.parts.text(itemId, partId)?.second }
        // The hash of the passage's text, as the encoder cuts the text now
        val said = text?.let { t -> encoder.windowSpans(t).getOrNull(passage)?.let { Vectors.hash(passageOf(t, it)) } }
        val names = said?.let { store.tags.vectors.vectorsOf(tag, plugins.pluginOf(encoder), encoder.id) }.orEmpty()
        return if (vector == null || said == null || names.isEmpty()) null
        else said to names.maxOf { name -> name.indices.sumOf { (name[it] * vector[it]).toDouble() } }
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
        /** The tags offered at most. */
        const val SHOWN = 30

        /** The quiet after an answer before the model is fitted: the user answers in a row. */
        const val QUIET_SECONDS = 10L

        val FITTING = Task(WholeKind.FIT_TAG_TEXT_MODEL)

        /** Why the model is fitted, as the queue of the works tells it. */
        const val REASON = "tagByText"
    }
}
