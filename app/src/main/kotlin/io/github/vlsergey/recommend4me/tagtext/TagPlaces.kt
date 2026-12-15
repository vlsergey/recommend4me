package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.encoder.PieceEncoder
import io.github.vlsergey.recommend4me.encoder.PiecesAsked
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.search.PlaceShown
import io.github.vlsergey.recommend4me.search.SearchPlace
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.vector.Vectors
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant

/**
 * A tag offered by the text: its key, closeness, chance when the model is fitted, the place of the part quoted — its
 * pieces [from] until [to] —, the words of the quote that matched the tag's name best ([highlights], characters of the
 * quote), and the address it is read at on the site ([url]).
 */
class TextTag(
    val key: String,
    val closeness: Double,
    val chance: Double?,
    val partId: String,
    val partTitle: String?,
    val from: Int,
    val to: Int,
    val quote: String,
    val highlights: List<Pair<Int, Int>>,
    val url: String,
)

/**
 * What the pieces of a work and of the tags' names are read with, made as they are asked for and kept nowhere (owner,
 * 2026-12-15: no index larger than the text it indexes): the text's encoder and its pieces'; the windows of the
 * chapters by the encoder those encoded since [windowsSince]; every name of a tag of [names].
 */
internal class PieceReading(
    val encoder: TextEncoder,
    val pieces: PieceEncoder,
    val plugin: String,
    val windowsSince: Instant,
    private val names: (Set<Long>) -> Map<Long, List<String>>,
) {
    /** The pieces of every name of the tags [tags], by tag, the names read as a line searched for, all together. */
    fun namesOf(tags: Collection<Long>): Map<Long, List<List<FloatArray>>> {
        val named = names(tags.toSet())
        val all = named.values.flatten().distinct()
        val read = all.zip(pieces.query(all)).toMap()
        return named
            .mapValues { (_, own) -> own.mapNotNull { n -> read[n]?.takeIf { it.isNotEmpty() } } }
            .filterValues { it.isNotEmpty() }
    }

    /**
     * The pieces [from] until [to] of the [text] — by their numbers among the text's — read in the windows that hold
     * them; null of pieces the text has not.
     */
    fun piecesOf(text: String, from: Int, to: Int): List<FloatArray>? {
        val spans = pieces.pieceSpans(text)
        val own =
            if (from < 0 || to > spans.size || from >= to) emptyList() else (from until to).mapNotNull { spans[it] }
        val windows = encoder.windowSpans(text)
        val held =
            own.takeIf { it.isNotEmpty() }
                ?.let { o ->
                    windows.indices.filter { windows[it].first <= o.last().last && windows[it].last >= o.first().first }
                }
                .orEmpty()
        if (held.isEmpty()) return null
        val read = pieces.encode(listOf(PiecesAsked(text, held.first()..held.last()))).single()
        val at = from - read.first
        return if (at < 0 || to - read.first > read.pieces.size) null else read.pieces.subList(at, to - read.first)
    }
}

/**
 * The characters of the [text] its pieces [from] until [to] cover, of their characters [spans]: what a passage's hash
 * is of; null of a span of no characters, or past the pieces.
 */
internal fun spanText(text: String, spans: List<IntRange?>, from: Int, to: Int): String? {
    if (to > spans.size) return null
    val own = (from until to).mapNotNull { spans[it] }
    return if (own.isEmpty()) null else text.substring(own.first().first, own.last().last + 1)
}

/** A part's text read: its title, its text, and where every piece of it lies in it. */
private class PartText(val title: String?, val text: String, val spans: List<IntRange?>)

/** The first words of a quote its address on the site scrolls to. */
private const val FRAGMENT_WORDS = 8

/**
 * THE PLACES OF THE TAGS IN A WORK'S TEXT (owner, 2026-12-02: "we made a vector of every piece on purpose: find the
 * closest pieces, not a wide window"), as the search finds the place of a line: of every tag its closest windows of the
 * chapters by its names' vectors ([ClosestPassages]), the [CANDIDATES] closest tags kept; then every piece of every
 * name of each held against every piece of those windows, read now — of a part, the windows next to each other at once
 * ([ClosestSpans]) — its best span of [io.github.vlsergey.recommend4me.piece.PieceSpans.SPAN] times its name's pieces,
 * the mean of the best cosine of every piece of the name, its closeness. A span answered on for the tag — by the hash
 * of its text — passed over for the next. Of the [SHOWN] likeliest, the span quoted from the beginning of its first
 * word to the end of its last, the words of the pieces that matched best marked.
 */
internal class TagPlaces(
    private val store: SourceStore,
    private val itemId: Long,
    private val reading: PieceReading,
    private val answers: List<TagTextAnswer>,
) {
    /** The texts of the parts read, each with where its pieces lie in it: of one operation, read once. */
    private val texts = HashMap<String, PartText?>()

    /** The passages answered on, by tag: the hashes of their texts. */
    private val answered = answers.filter { it.hash != null }.groupBy({ it.tag.toString() }, { it.hash!! })

    /** The parts answered on: those whose texts are read to tell a span answered on apart. */
    private val answeredParts = answers.map { it.partId }.toSet()

    /**
     * The tags of [vectors] (a tag's key to its names' vectors) whose places in the work's chapters are closest, the
     * likeliest first by the [model] when it is fitted, else the closest; how many windows they were held against told
     * to [windowsHeld].
     */
    fun found(vectors: Map<String, List<FloatArray>>, model: TagTextModel?, windowsHeld: (Int) -> Unit): List<TextTag> {
        val windows = store.parts.workWindows.byPart(itemId, reading.windowsSince)
        val passages = windows.flatMap { (part, own) -> own.mapIndexed { i, v -> Passage(part, i, v) } }
        windowsHeld(passages.size)
        if (passages.isEmpty() || vectors.isEmpty()) return emptyList()
        val tags = vectors.keys.toList()
        val closest = ClosestPassages.of(passages, LongArray(tags.size) { tags[it].toLong() }, vectors.values)
        val chosen =
            tags.indices
                .filter { closest.at[it][0] >= 0 }
                .sortedByDescending { t -> closest.best[t].filter { it > Double.NEGATIVE_INFINITY }.average() }
                .take(CANDIDATES)
        val names = reading.namesOf(chosen.map { tags[it].toLong() })
        val candidates = chosen.map { t ->
            val parts = closest.at[t].filter { it >= 0 }.map { passages[it].partId }.toSet()
            SpanCandidate(tags[t], names[tags[t].toLong()].orEmpty(), parts)
        }
        // The windows closest to the tags kept, of every part those next to each other read at once
        val held =
            chosen
                .flatMap { t -> closest.at[t].filter { it >= 0 }.map { passages[it] } }
                .groupBy({ it.partId }, { it.number })
        val asked = held.flatMap { (part, numbers) ->
            val text = textOf(part)?.text ?: return@flatMap emptyList()
            runsOf(numbers).map { part to PiecesAsked(text, it) }
        }
        val read = asked.zip(reading.pieces.encode(asked.map { it.second })) { (part, _), got -> part to got }
        val spans = ClosestSpans(::allowed).of(candidates, read.groupBy({ it.first }, { it.second }))
        return spans.values
            .map { found -> found to model?.chance(found.key.toLong(), found.span.score) }
            .sortedByDescending { (found, chance) -> chance ?: found.span.score }
            .take(SHOWN)
            .mapNotNull { (found, chance) -> quoted(found, chance) }
    }

    /** Whether the span [from] until [to] of the part [partId] is not one answered on for the tag [key]. */
    private fun allowed(key: String, partId: String, from: Int, to: Int): Boolean {
        val said = answered[key]
        val part = if (said != null && partId in answeredParts) textOf(partId) else null
        return said == null || part == null || spanText(part.text, part.spans, from, to)?.let(Vectors::hash) !in said
    }

    /** The text of the part [partId] and where its pieces lie in it; null of a part of no text kept. */
    private fun textOf(partId: String): PartText? =
        texts.getOrPut(partId) {
            store.parts.text(itemId, partId, TextForm.ORIGINAL)?.let { (part, text) ->
                PartText(part.title, text, reading.pieces.pieceSpans(text))
            }
        }

    /** The tag [found] with its span quoted, its [chance]; null of a part whose text is gone or changed since. */
    private fun quoted(found: TagSpan, chance: Double?): TextTag? {
        // The site names the work by its own id: the addresses of its chapters are of it
        val site = store.items.siteIdOf(itemId)
        val part = textOf(found.partId)
        val span = found.span
        val shown = part?.let {
            PlaceShown.of(SearchPlace(found.partId, span.from, span.to, span.marked), it.text, it.spans)
        }
        // The quote stripped of the spaces and the line breaks at its edges, its marks moved with it
        val lead = shown?.text?.let { it.length - it.trimStart().length } ?: 0
        val quote = shown?.text?.trim().orEmpty()
        return if (site == null || part == null || shown == null) null
        else
            TextTag(
                found.key,
                span.score,
                chance,
                found.partId,
                part.title,
                span.from,
                span.to,
                quote,
                shown.highlights.map { (a, b) ->
                    (a - lead).coerceIn(0, quote.length) to (b - lead).coerceIn(0, quote.length)
                },
                placeOf(site, found.partId, quote),
            )
    }

    /**
     * Where the [quote] is read on the site: the page of its part, with a text fragment of its first words — the
     * browser scrolls to them and marks them (`#:~:text=`).
     */
    private fun placeOf(siteId: String, partId: String, quote: String): String {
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

    private companion object {
        /**
         * The tags closest by their windows whose names' pieces are read: a tag's place is found among the windows of
         * the tags the work's windows are closest to.
         */
        const val CANDIDATES = 100

        /** The tags offered at most. */
        const val SHOWN = 30

        /** The [numbers] of windows in runs of those next to each other, in order. */
        fun runsOf(numbers: Collection<Int>): List<IntRange> {
            val out = ArrayList<IntRange>()
            numbers.distinct().sorted().forEach { n ->
                val last = out.lastOrNull()
                if (last != null && n == last.last + 1) out[out.size - 1] = last.first..n else out += n..n
            }
            return out
        }
    }
}
