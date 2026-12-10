package io.github.vlsergey.recommend4me.marking

import io.github.vlsergey.recommend4me.api.model.LinkedItem
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.MarkedWork
import io.github.vlsergey.recommend4me.api.model.MarkedWorks
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.api.model.MarkingOrder
import io.github.vlsergey.recommend4me.api.model.MarkingRow
import io.github.vlsergey.recommend4me.api.model.SiteLine
import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemOrder
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TextRole
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListMarking
import java.time.Instant
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

/**
 * The [value] of the [facet] as the works' cards read it, by the characters merged into others the [store] reads: of a
 * character merged into another, that one; of a pairing of such, the pairing of the main ones ([CharacterMains]). A
 * pairing of a character with its own main one, and any other value, as it is.
 */
private fun mainValue(store: SourceStore, facet: String, value: String): String =
    store.kinds.read(facet, value)?.let { CharacterMains.of(store.characterMerging, listOf(it)).key(it) }?.text ?: value

/**
 * THE CONFIRMING OF THE APPLICATION'S MARKING, value by value: of one value of a facet of the layer — a tag, a
 * character, a pairing — the works that have it as the index of the list holds them, a page of them in an order of the
 * list's ([MarkingOrder]), their cards read apart ([cards]); and the user's word on each: the work has it (answered so,
 * and learnt from), the work does not say it outright (asked so no more, nothing learnt), the work has it not (answered
 * so, and learnt from).
 */
@Service
class Marking(
    private val stores: Stores,
    private val suggestions: FacetSuggestions,
    private val indexes: ListIndexes,
    private val answering: Answering,
    private val works: Works,
) {

    /** The sources whose layer has the [facet] the model works out and the user answers on; refused when none has. */
    private fun sourcesOf(facet: String): List<SourceStore> =
        stores.sources
            .filter { s -> s.schema.facet(facet)?.let { it.editable && it.infer } == true }
            .ifEmpty {
                throw Refusal.NO_FIELD.refuse(
                    HttpStatus.BAD_REQUEST,
                    "No source works out the field '$facet'",
                    "field" to facet,
                )
            }

    /**
     * The characters of the [value] of the [facet]: of a character itself, of a pairing its two, the original
     * characters aside — they are of every universe; null of a facet of no characters. A pairing of no two characters
     * is refused.
     */
    private fun charactersOf(facet: String, value: String): List<Long>? =
        when (facet) {
            UniverseFacets.PAIRINGS ->
                ValueKey.Pairing.read(value)?.pairing?.toList()
                    ?: throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "'$value' is no pairing of two characters")
            // A character by its number, one that is none refused as it is answered on
            in UniverseFacet.CHARACTER_FACETS -> listOfNotNull(value.toLongOrNull())
            else -> null
        }?.filter { it.toString() !in UniverseFacet.ORIGINAL_CHARACTERS }

    /** The user's words on the [value] of the [facet] of the source's works, by the index of the values. */
    private fun saidOf(s: SourceStore, facet: String, value: String): Map<Long, MarkVerdict> {
        val answers =
            s.corrections.onValues.facetsWith(facet, listOfNotNull(s.kinds.read(facet, value))).associate {
                it.itemId to if (it.added) MarkVerdict.YES else MarkVerdict.NO
            }
        return s.unknowns.ofValue(facet, value).associate { it.itemId to MarkVerdict.UNKNOWN } + answers
    }

    /**
     * A page of the works that have the value [asked] of the [facet] — as the cards read it ([mainValue]) — as the
     * index of the list holds them — without [answered], those the user said nothing of; with it, those the user did,
     * with the word —, in the [order], of the index alone: the page, its order and its total chosen there, nothing of
     * the works read.
     */
    fun works(
        facet: String,
        asked: String,
        answered: Boolean,
        order: MarkingOrder,
        offset: Int,
        limit: Int,
    ): MarkedWorks {
        charactersOf(facet, asked)
        val sources = sourcesOf(facet)
        val value = mainValue(sources.first(), facet, asked)
        val said = sources.flatMap { s ->
            saidOf(s, facet, value).map { (id, verdict) -> ItemKey(s.id, id) to verdict }
        }
        val words = said.toMap()
        var total = 0
        val rows =
            sources
                .groupBy { it.type }
                .flatMap { (type, own) ->
                    val facetIds = own.associate { s -> s.id to filterId(s, s.schema.facet(facet)!!) }
                    val (count, keys) =
                        ListMarking.page(
                            indexes.of(type),
                            facetIds,
                            value,
                            words.keys.filterTo(HashSet()) { it.source in facetIds },
                            answered,
                            ItemOrder.valueOf(order.name),
                            0,
                            offset.coerceAtLeast(0) + limit.coerceIn(1, MAX_PAGE),
                        )
                    total += count
                    keys
                }
        // Of several content types each page ordered apart: the first of all of them taken as they come
        val page = rows.drop(offset.coerceAtLeast(0)).take(limit.coerceIn(1, MAX_PAGE))
        return MarkedWorks(total, page.map { MarkingRow(it.source, it.id, words[it]) })
    }

    /**
     * The cards of the works [items] by the value [asked] of the [facet], as they read it ([mainValue]): their order
     * kept, one there is not left out; the model's chance of each made now of these works alone, the user's word on
     * each.
     */
    fun cards(facet: String, asked: String, items: List<MarkingItem>): List<MarkedWork> {
        charactersOf(facet, asked)
        val sources = sourcesOf(facet).associateBy { it.id }
        val value = mainValue(sources.values.first(), facet, asked)
        val asked = items.distinct().take(MAX_PAGE)
        val rows =
            asked
                .groupBy { it.source }
                .flatMap { (source, own) ->
                    val s = sources[source] ?: return@flatMap emptyList()
                    val ids = own.map { it.item }
                    val chances = suggestions.chancesOfValue(s, ids, facet, value)
                    val said = saidOf(s, facet, value)
                    ids.map { CardRow(s, it, chances[it], said[it]) }
                }
                .associateBy { it.store.id to it.id }
        return described(asked.mapNotNull { rows[it.source to it.item] })
    }

    /** A work of the marking whose card is read: where it is, its chance, the user's word on it. */
    private class CardRow(val store: SourceStore, val id: Long, val chance: Double?, val answer: MarkVerdict?)

    /**
     * The rows as the table shows them: each source's works read in one go, with the other items of each work and the
     * line of its pairings and characters of each of them.
     */
    private fun described(rows: List<CardRow>): List<MarkedWork> {
        // The works of several items of the page's works alone, by their keys
        val clusters =
            rows
                .groupBy { stores.typeOf(it.store.id) }
                .mapValues { (type, own) -> works.ofKeys(type, own.map { ItemKey(it.store.id, it.id) }) }
        val others = rows.associate { r ->
            (r.store.id to r.id) to
                clusters.getValue(stores.typeOf(r.store.id)).members(ItemKey(r.store.id, r.id)).drop(1)
        }
        val linked = linkedItems(others.values.flatten())
        val out = HashMap<Pair<String, Long>, MarkedWork>()
        rows
            .groupBy { it.store }
            .forEach { (s, own) ->
                val ids = own.map { it.id }
                val heads = s.items.heads(ids)
                val fields = s.corrections.fieldsOf(ids)
                val description = s.schema.texts.firstOrNull { it.role == TextRole.DESCRIPTION }?.key
                val line = s.schema.universeLine
                val texts = s.items.textsOf(ids, listOfNotNull(description, line), TextForm.ORIGINAL)
                // The site's own tags: the facet the layer's tags are learnt from
                val siteTags = s.schema.facets.firstOrNull { it.editable && it.examplesFrom != null }?.examplesFrom
                val facets = if (siteTags == null) emptyMap() else s.items.facetsOf(ids)
                val tagNames =
                    siteTags?.let { f -> s.names(f, facets.values.flatMap { it[f].orEmpty() }.distinct()) }.orEmpty()
                own.forEach { r ->
                    val head = heads[r.id] ?: return@forEach
                    val written = fields[r.id].orEmpty()
                    val shown = Corrected.texts(texts[r.id].orEmpty(), written)
                    val sites = others[s.id to r.id].orEmpty().mapNotNull { linked[it] }
                    out[s.id to r.id] =
                        MarkedWork(
                            source = s.id,
                            item = r.id,
                            title = Corrected.title(head.title, written),
                            url = head.url,
                            linked = sites.map { it.item },
                            lines =
                                listOfNotNull(
                                    line
                                        ?.let { shown[it] }
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { SiteLine(s.id, r.id, it) }
                                ) + sites.mapNotNull { it.line },
                            tags =
                                siteTags
                                    ?.let { f -> facets[r.id]?.get(f).orEmpty().map { tagNames[it] ?: it } }
                                    .orEmpty(),
                            description = description?.let { shown[it] },
                            chance = r.chance,
                            answer = r.answer,
                        )
                }
            }
        return rows.mapNotNull { out[it.store.id to it.id] }
    }

    /**
     * Another item of a work: a link to its page, and the line of its pairings and characters its site writes, when it
     * does.
     */
    private class Linked(val item: LinkedItem, val line: SiteLine?)

    /**
     * The items [keys] as links to their pages, with the lines of their pairings and characters: each source's read in
     * one go, the titles and the lines as the user corrected them.
     */
    private fun linkedItems(keys: List<ItemKey>): Map<ItemKey, Linked> {
        val out = HashMap<ItemKey, Linked>()
        keys.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            val s = stores.source(source) ?: return@forEach
            val fields = s.corrections.fieldsOf(ids)
            val line = s.schema.universeLine
            val texts = if (line == null) emptyMap() else s.items.textsOf(ids, listOf(line), TextForm.ORIGINAL)
            s.items.heads(ids).forEach { (id, head) ->
                val written = fields[id].orEmpty()
                val said = line?.let { Corrected.texts(texts[id].orEmpty(), written)[it] }?.takeIf { it.isNotBlank() }
                out[ItemKey(source, id)] =
                    Linked(
                        LinkedItem(source, id, Corrected.title(head.title, written), head.url),
                        said?.let { SiteLine(source, id, it) },
                    )
            }
        }
        return out
    }

    /** The work of the source, the facet of its layer; refused or none as [works] refuses them. */
    private fun storeOf(source: String, item: Long, facet: String, value: String): SourceStore? {
        val store =
            sourcesOf(facet).firstOrNull { it.id == source }
                ?: throw Refusal.NO_FIELD.refuse(
                    HttpStatus.BAD_REQUEST,
                    "The source $source works out no field '$facet'",
                    "field" to facet,
                )
        charactersOf(facet, value)
        return store.takeIf { it.items.find(item) != null }
    }

    /**
     * The user's word on whether the work has the value [asked], as the cards read it ([mainValue]): YES — answered so,
     * and of a pairing its two characters (the original ones aside) as the work's main ones; NO — answered so, of a
     * pairing its characters as they are; UNKNOWN — the answer taken back, asked so no more. False when there is no
     * such work.
     */
    fun answer(source: String, item: Long, facet: String, asked: String, verdict: MarkVerdict): Boolean {
        val store = storeOf(source, item, facet, asked) ?: return false
        val value = mainValue(store, facet, asked)
        // A value of the tags or of the universes is a tag's or a universe's number: refused when it is none
        val normative = answering.normativeOf(store, facet, value)
        val tag = normative?.tag
        val key = normative ?: store.kinds.read(facet, value)
        val had = store.corrections.facetsOf(item).any { it.facet == facet && it.key == key }
        when (verdict) {
            MarkVerdict.YES -> {
                tag?.let { answering.refuseUnderRejected(store, item, facet, it) }
                val characters =
                    if (facet == UniverseFacets.PAIRINGS) charactersOf(facet, value).orEmpty() else emptyList()
                answering.answered(
                    store,
                    item,
                    listOf(facet) + (if (characters.isEmpty()) emptyList() else listOf(UniverseFacets.CHARACTERS)),
                ) {
                    answering.writeMarked(store, item, facet, value, normative, true)
                    characters.forEach {
                        answering.writeNormative(store, item, UniverseFacets.CHARACTERS, ValueKey.Character(it), true)
                    }
                    store.unknowns.forget(item, facet, value)
                }
            }
            MarkVerdict.NO -> {
                tag?.let { answering.refuseImplied(store, item, facet, it) }
                answering.answered(store, item, listOf(facet)) {
                    answering.writeMarked(store, item, facet, value, normative, false)
                    store.unknowns.forget(item, facet, value)
                }
            }
            // Nothing learnt: told only when an answer the models read is taken back
            MarkVerdict.UNKNOWN ->
                answering.answered(store, item, if (had) listOf(facet) else emptyList()) {
                    answering.unsetMarked(store, item, facet, value, normative)
                    store.unknowns.say(item, facet, value, Instant.now())
                }
        }
        return true
    }

    /**
     * The user's word on whether the work has the value [asked] — as the cards read it ([mainValue]) — taken back,
     * whatever it was. False when there is no such work.
     */
    fun unanswer(source: String, item: Long, facet: String, asked: String): Boolean {
        val store = storeOf(source, item, facet, asked) ?: return false
        val value = mainValue(store, facet, asked)
        // A value of the tags or of the universes is a number, of a tag or a universe there is or was
        val key =
            store.kinds.read(facet, value)
                ?: if (facet in store.tagFacets) Refusal.NO_SUCH_TAG.notFound("No tag $value")
                else Refusal.NO_SUCH_UNIVERSE.notFound("No universe $value")
        val normative = key.takeIf { store.kinds.normative(facet, it) }
        val had = store.corrections.facetsOf(item).any { it.facet == facet && it.key == key }
        answering.answered(store, item, if (had) listOf(facet) else emptyList()) {
            answering.unsetMarked(store, item, facet, value, normative)
            store.unknowns.forget(item, facet, value)
        }
        return true
    }

    private companion object {
        /** The works a page or a reading of cards holds at most. */
        const val MAX_PAGE = 200
    }
}
