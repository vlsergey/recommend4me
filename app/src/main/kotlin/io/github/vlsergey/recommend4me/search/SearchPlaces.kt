package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.encoder.PieceEncoder
import io.github.vlsergey.recommend4me.encoder.PiecesAsked
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.piece.PieceSpans
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.search.SearchDocuments.Companion.PART
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(SearchPlaces::class.java)

/**
 * Where in an item's text the line is said: of the field [field] (a [SearchField.key]), the pieces [from] until [to] of
 * its text, as the text encoder cuts it into pieces, and of them those that matched the line's best ([marked]).
 */
class SearchPlace(val field: String, val from: Int, val to: Int, val marked: List<Int>)

/** A work shown by a search with a passage of its field [field] nearest by meaning ([SearchMatch]), its text [text]. */
class ShownPassage(val key: ItemKey, val field: String, val text: String)

/**
 * THE PLACE OF THE LINE IN A WORK SHOWN (docs/search.md, "The place"; owner, 2026-12-15: "such a computation in a
 * request is OK; search not within the window but in the whole chapter, or say ±5 windows from where it was found"): a
 * window's vector is a few hundred pieces squeezed into one, the place of a line in it is the pieces'. Of every work a
 * page shows by the passage nearest by meaning, the windows of its field from [AROUND] before the passage to [AROUND]
 * after it, read by their pieces on the card as it is asked — the windows of the page's works run together — and the
 * best span of them by the line's pieces ([PieceSpans]), the pieces that matched the line's best marked. Nothing kept:
 * the pieces of every chapter would take five times its text (owner, 2026-12-15: no index larger than the text it
 * indexes).
 */
@Service
class SearchPlaces(private val stores: Stores, private val plugins: Plugins, private val documents: SearchDocuments) {

    /**
     * Of the works [shown] of the [typeId], the place of the [line] in the windows around the passage each is shown
     * with, as it is shown ([PlaceShown]); a work whose field or passage is no more, or of no encoder of pieces, left
     * out.
     */
    fun of(typeId: String, line: String, shown: List<ShownPassage>): Map<ItemKey, SearchMatch> {
        val type = stores.type(typeId)
        val encoder = plugins.textEncoder()
        val pieces = encoder?.pieces?.takeIf { it.ready() && shown.isNotEmpty() && line.isNotBlank() }
        return if (type == null || pieces == null) emptyMap() else found(type, encoder, pieces, line, shown)
    }

    /** Of the works [shown] of the [type], the place of the [line] read by the [encoder]'s [pieces]. */
    private fun found(
        type: TypeStore,
        encoder: TextEncoder,
        pieces: PieceEncoder,
        line: String,
        shown: List<ShownPassage>,
    ): Map<ItemKey, SearchMatch> {
        val started = System.currentTimeMillis()
        // The documents of the works, of their chapters that of the passage alone
        val chapters =
            shown.groupBy({ it.key }, { it.field }).mapValues { (_, fields) ->
                fields.filter { it.startsWith(PART) }.mapTo(HashSet()) { it.removePrefix(PART) }
            }
        val docs = documents.shown(type, chapters.keys, chapters)
        val asked = shown.mapNotNull { s ->
            val text = docs[s.key]?.fields?.firstOrNull { it.key == s.field }?.text
            text?.let { windowsAround(it, s.text, encoder.windowSpans(it)) }?.let { s to PiecesAsked(text, it) }
        }
        val query = pieces.query(listOf(line)).single()
        val read = pieces.encode(asked.map { it.second })
        val out =
            asked
                .zip(read)
                .mapNotNull { (a, got) ->
                    val (s, own) = a
                    val span =
                        PieceSpans.of(got.pieces.size, query.size) { t, i ->
                            val p = got.pieces[t]
                            val q = query[i]
                            var sum = 0f
                            for (j in p.indices) sum += p[j] * q[j]
                            sum
                        } ?: return@mapNotNull null
                    val place =
                        SearchPlace(
                            s.field,
                            got.first + span.from,
                            got.first + span.to,
                            span.marked.map { got.first + it },
                        )
                    PlaceShown.of(place, own.text, pieces.pieceSpans(own.text))?.let { s.key to it }
                }
                .toMap()
        log.info(
            "{}: the places of the line in {} works found of {} windows in {} ms",
            type.id,
            out.size,
            asked.sumOf { (_, w) -> w.windows.count() },
            System.currentTimeMillis() - started,
        )
        return out
    }

    private companion object {
        /** The windows read on either side of those of the passage. */
        const val AROUND = 5

        /**
         * The windows of the [text] — of their characters [spans] — from [AROUND] before those of the [passage] to
         * [AROUND] after them; null of a passage the text has not.
         */
        fun windowsAround(text: String, passage: String, spans: List<IntRange>): IntRange? {
            val at = text.indexOf(passage).takeIf { it >= 0 && passage.isNotEmpty() } ?: return null
            val end = at + passage.length
            val own = spans.indices.filter { spans[it].first < end && spans[it].last >= at }
            return own.takeIf { it.isNotEmpty() }
                ?.let {
                    maxOf(0, it.first() - AROUND)..minOf(spans.size - 1, it.last() + AROUND)
                }
        }
    }
}
