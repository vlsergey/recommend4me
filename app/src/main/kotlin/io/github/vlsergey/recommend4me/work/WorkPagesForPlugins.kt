package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.api.model.CharacterValueRef
import io.github.vlsergey.recommend4me.api.model.FacetValueUse
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemList
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagsController
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniversesController
import org.springframework.stereotype.Component

/** Project the application's work screens and dictionary pages onto the plugins' API. */
@Component
class WorkPagesForPlugins(
    private val stores: Stores,
    private val list: ItemList,
    private val items: ItemsController,
    private val search: SearchController,
    private val tags: TagsController,
    private val universes: UniversesController,
    private val corrections: CorrectionsController,
) : PluginWorkPages {
    override fun books(rated: Boolean, order: BookOrder, offset: Int, limit: Int): BookPage {
        val query =
            ItemQuery(
                view = if (rated) ItemView.RATED else ItemView.UNRATED,
                sort = ItemSort.valueOf(order.name),
                offset = offset,
                limit = limit,
            )
        val page = list.page("books", query, versions = null)
        return BookPage(page.items.map { RankedBook(ItemKey(it.source, it.item), it.title, it.work) }, page.nextOffset)
    }

    override fun editionsOf(works: Collection<Long>): Map<Long, List<ItemKey>> = buildMap {
        for (type in stores.types) {
            if (type.sources.isNotEmpty()) putAll(type.works.itemsOf(works))
        }
    }

    override fun edition(item: ItemKey): WorkEdition {
        val book = items.getItem(item.source, item.id).body!!
        return WorkEdition(
            book.summary.title,
            book.sites.map { ItemKey(it.source, it.item) },
            book.texts.filter { it.key == "annotation" || it.key == "notes" }.map { it.content },
            book.parts.map { ReadingPart(it.partId, it.title, it.hasText) },
            book.series?.works.orEmpty().map { entry ->
                val w = entry.work
                SeriesBook(ItemKey(w.source, w.item), w.title, entry.places.associate { it.source to it.position })
            },
        )
    }

    override fun chapter(item: ItemKey, part: String): String = items.getPart(item.source, item.id, part).body!!.content

    override fun field(item: ItemKey, facet: String): ReadingField {
        val f = items.getItemFacets(item.source, item.id).body!!.first { it.facet == facet }
        return ReadingField(
            f.complete == true,
            f.completeSaidBy,
            f.said.orEmpty().associate { it.source to it.words.map { w -> w.name } },
            f.propertyValues.map {
                ReadingValue(
                    it.key,
                    it.name,
                    it.group?.value,
                    it.fromSite == true,
                    it.corrected?.value,
                    it.saidBy,
                    it.implied == true,
                    it.impliedByAnswer == true,
                    it.chance,
                )
            },
        )
    }

    override fun lookup(source: String, facet: String, query: String, limit: Int): List<ReadingChoice> =
        when (facet) {
            "tags" ->
                tags.listTags(query, null, null, null, null, null, 0, limit).body!!.tags.map { tag ->
                    ReadingChoice(
                        tag.key,
                        tag.name,
                        tag.group.value,
                        tag.universes.map { it.value },
                        tag.parents.map { it.key },
                        tag.ignored,
                    )
                }
            "universe" ->
                universes.listUniverses(query, null, null, null, null, null, 0, limit).body!!.universes.map {
                    ReadingChoice(it.value, it.name, null, emptyList(), it.parents, false)
                }
            else -> choices(source, search.listFacetValues(source, facet, query, limit).body!!)
        }

    /** Search finds names even among excluded entries. Only a universe keeping the character can supply a match. */
    private fun choices(source: String, hits: List<FacetValueUse>): List<ReadingChoice> {
        val characters = hits.mapNotNull { (it.ref as? CharacterValueRef)?.character }
        val kept =
            if (characters.isEmpty()) emptyMap()
            else stores.typeOf(source).universes.characters.universesOf(characters, includeIgnored = false)
        return hits.map {
            val character = (it.ref as? CharacterValueRef)?.character
            val scope =
                if (character == null) it.tagUniverses.orEmpty().map { u -> u.value }
                else kept[character].orEmpty().sorted().map(FandomRepository::value)
            val ignored = character != null && it.key !in UniverseFacet.ORIGINAL_CHARACTERS && scope.isEmpty()
            ReadingChoice(it.key, it.name, it.group?.value, scope, emptyList(), ignored)
        }
    }

    override fun complete(item: ItemKey, facet: String, saidBy: String) {
        require(saidBy.isNotBlank())
        corrections.completeFacet(item.source, item.id, facet, saidBy)
    }
}
