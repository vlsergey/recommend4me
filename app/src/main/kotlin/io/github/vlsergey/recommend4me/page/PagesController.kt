package io.github.vlsergey.recommend4me.page

import io.github.vlsergey.recommend4me.api.PagesApi
import io.github.vlsergey.recommend4me.api.model.AuthorCount
import io.github.vlsergey.recommend4me.api.model.CardDecorInfo
import io.github.vlsergey.recommend4me.api.model.CardView
import io.github.vlsergey.recommend4me.api.model.CardsRequest
import io.github.vlsergey.recommend4me.api.model.FacetDecorInfo
import io.github.vlsergey.recommend4me.api.model.PageDecorInfo
import io.github.vlsergey.recommend4me.api.model.PageItem
import io.github.vlsergey.recommend4me.api.model.PagePicture
import io.github.vlsergey.recommend4me.api.model.PageView
import io.github.vlsergey.recommend4me.api.model.ReviewDecorInfo
import io.github.vlsergey.recommend4me.api.model.WholeText
import io.github.vlsergey.recommend4me.author.SiteAuthorRef
import io.github.vlsergey.recommend4me.item.ItemCards
import io.github.vlsergey.recommend4me.item.ItemDetailsReader
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SitesSay
import io.github.vlsergey.recommend4me.item.WorkValueReader
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.model.ReadWork
import io.github.vlsergey.recommend4me.model.Scoring
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.suggestion.ModelValues
import io.github.vlsergey.recommend4me.suggestion.toApi
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.work.Works
import java.net.URI
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

private val log = LoggerFactory.getLogger(PagesController::class.java)

/**
 * THE SITE AS THE APPLICATION'S INTERFACE: what the browser extension shows on a page the user opens — on a work's page
 * the work as the application knows it, on a list the prediction of every card. The extension changes things through
 * the same calls as the application's own interface.
 */
@RestController
class PagesController(
    private val stores: Stores,
    private val plugins: Plugins,
    private val cards: ItemCards,
    private val values: WorkValueReader,
    private val details: ItemDetailsReader,
    private val suggestions: FacetSuggestions,
    private val works: Works,
    private val sitesSay: SitesSay,
    private val texts: TextVectors,
    private val scoring: Scoring,
) : PagesApi {

    /** The source whose site the address is on: one that wants the page, or one of the same host. */
    private fun sourceOf(url: String): SourceStore? =
        stores.sources.firstOrNull { s -> s.source.capturePatterns.any { it.matches(url) } }
            ?: hostOf(url)?.let { host -> stores.sources.firstOrNull { hostOf(it.source.homepage) == host } }

    override fun getPage(url: String): ResponseEntity<PageView> {
        val store = sourceOf(url) ?: Refusal.NO_SOURCE_OF_PAGE.notFound("No source reads $url")
        val decor = store.source.pageDecor
        // The site names the work of its page by its id; the application, by its own number of it
        val siteId = runCatching { store.source.siteIdOf(url) }.getOrNull()
        val itemId = siteId?.let(store.items::idOf)
        val item = itemId?.let { item(store, it, decor) }
        return ResponseEntity.ok(
            PageView(
                source = store.id,
                type = store.type,
                decor = decor?.toApi() ?: PageDecorInfo(emptyList()),
                itemId = itemId,
                item = item,
                wholeText = siteId?.let { wholeText(store, it, itemId) },
                authorCounts = authorCounts(store, url, decor),
            )
        )
    }

    /**
     * Where the site gives the whole text of the work it names [siteId], and how many of the chapters on the site the
     * source keeps the text of: none of a site giving none.
     */
    private fun wholeText(store: SourceStore, siteId: String, itemId: Long?): WholeText? {
        val url = store.source.wholeTextUrl(siteId) ?: return null
        val parts = itemId?.let(store.parts::ofItem).orEmpty().filter { it.takenOffAt == null }
        return WholeText(url, parts.size, parts.count { it.hasText })
    }

    /**
     * Of an author's own page ([io.github.vlsergey.recommend4me.source.Source.authorOf]): every count of the author's
     * works the [decor] places, what the site said of it last and the works the source keeps of the author in the facet
     * of its role — each by its key.
     */
    private fun authorCounts(store: SourceStore, url: String, decor: PageDecor?): List<AuthorCount>? {
        val places = decor?.authorCounts.orEmpty()
        val author = places.takeIf { it.isNotEmpty() }?.let { runCatching { store.source.authorOf(url) }.getOrNull() }
        return author?.let { key ->
            val seen = store.authors.worksSeen.of(SiteAuthorRef(store.id, key))
            places.map { place ->
                AuthorCount(
                    role = AuthorCount.Role.forValue(place.role.name.lowercase()),
                    selector = place.selector,
                    kept = kept(store, place.facet, key),
                    seen = seen[place.role],
                )
            }
        }
    }

    /**
     * How many works of the source have the [author] in the [facet] as its own value, by the index of the values: one
     * that has them in a part of it ([SourceStore.facetParts] — the co-authors, joined to the authors) counted of the
     * part.
     */
    private fun kept(store: SourceStore, facet: String, author: String): Int {
        fun of(f: String) = store.items.itemsWith(f, listOf(author))[author].orEmpty()
        val parts = store.facetParts.filterValues { it == facet }.keys
        return (of(facet).toSet() - parts.flatMap(::of).toSet()).size
    }

    /**
     * The work of the item [itemId] as the site's page shows it — every step timed, told to the log: what the extension
     * waits for.
     */
    private fun item(store: SourceStore, itemId: Long, decor: PageDecor?): PageItem? {
        val laps = Laps()
        val started = System.currentTimeMillis()
        val made = item(store, itemId, decor, laps)
        val took = System.currentTimeMillis() - started
        log.info("{}/{}: the page's work made in {} ms: {}", store.id, itemId, took, laps)
        return made
    }

    private fun item(store: SourceStore, itemId: Long, decor: PageDecor?, laps: Laps): PageItem? {
        val key = ItemKey(store.id, itemId)
        val type = stores.typeOf(store.id)
        // Which items are one work: of this work alone, read once for the whole page
        val clusters = works.ofKeys(type, listOf(key))
        // THE WORK THE USER OPENS MADE ON THE SPOT, no model touched (owner, 2026-11-19: "when we open the page, I want
        // to begin marking"): its texts' vectors made where there are none, its chances below, its expectation of them
        texts.encodeOwn(clusters.members(key))
        laps.lap("texts")
        val wanted = wantedOf(store, decor)
        // Every item of the work read once, its chances made now in memory — one chain of the models a source — for
        // the suggestions and the values both, as the screen of a work reads them
        val members = values.membersRead(type, clusters.members(key), null, laps.within("chances "))
        val predicted = scoring.scoreItem(key, ReadWork(clusters.members(key), members.chances))
        laps.lap("expectation")
        val summary =
            cards.cards(type, listOf(key), clusters = clusters, members = members, predicted = predicted).firstOrNull()
                ?: return null
        laps.lap("card")
        val chances = members.chances[key].orEmpty()
        val suggested = suggestions.ofItem(store, itemId, chances).map { it.toApi(store) }
        laps.lap("suggestions")
        // The values of the work, of every item of it, as the web interface shows them
        val work = values.ofWork(type, clusters, key, members.facets[key].orEmpty(), chances, read = members)
        laps.lap("work's items")
        val (site, workChances) = work
        val corrections = store.corrections.facetsOf(itemId)
        val names = wanted.associateWith { facet ->
            store.namesOfValues(
                facet,
                site[facet].orEmpty() +
                    corrections.filter { it.facet == facet }.map { it.key } +
                    ModelValues.named(workChances?.get(facet)),
            )
        }
        laps.lap("names")
        val said = sitesSay.of(type, store, clusters.fullestFirst(key))
        laps.lap("what the sites say")
        val facets =
            values.facets(
                store,
                work,
                corrections,
                names,
                said,
                empty = { true },
                complete = store.corrections.completeSaidBy(itemId),
                marks = store.corrections.marks.ofMains(listOf(itemId))[itemId].orEmpty(),
            ) {
                it in wanted
            }
        laps.lap("facets")
        val pictures = picturesOf(store, itemId)
        val reviewMarks = store.marks.reviewMarksOf(itemId)
        laps.lap("pictures and reviews")
        val ratings = details.ratings(type, key)
        laps.lap("ratings")
        return PageItem(
            summary = summary,
            facets = facets,
            suggestions = suggested,
            pictures = pictures,
            reviewMarks = reviewMarks,
            ratings = ratings,
        )
    }

    /**
     * The facets of the source [store] its page shows: those the [decor] places, and those the models offer or infer.
     */
    private fun wantedOf(store: SourceStore, decor: PageDecor?): Set<String> =
        decor?.facets.orEmpty().map { it.facet }.toSet() +
            store.schema.facets.filter { it.suggest || it.infer }.map { it.key }

    /** The pictures of the item [itemId] with the user's marks on them. */
    private fun picturesOf(store: SourceStore, itemId: Long): List<PagePicture> {
        val marks = store.marks.pictureMarksOf(itemId)
        return store.pictures.ofItem(itemId, plugins.imageEncoder()?.id).map { p ->
            PagePicture(p.position, p.url, marks.firstOrNull { it.position == p.position && it.url == p.url }?.mark)
        }
    }

    override fun getCards(cardsRequest: CardsRequest): ResponseEntity<List<CardView>> {
        val store = sourceOf(cardsRequest.url) ?: return ResponseEntity.ok(emptyList())
        val base = runCatching { URI(cardsRequest.url) }.getOrNull()
        val ids =
            cardsRequest.links.distinct().mapNotNull { link ->
                val absolute = runCatching { base?.resolve(link)?.toString() ?: link }.getOrDefault(link)
                runCatching { store.source.siteIdOf(absolute) }.getOrNull()?.let { link to it }
            }
        // The works the site names by its ids, by the application's numbers of them
        val numbers = store.items.idsOf(ids.map { it.second })
        val known = store.items.heads(numbers.values)
        val keys = numbers.values.filter { it in known }.distinct().map { ItemKey(store.id, it) }
        val summaries = cards.cards(stores.typeOf(store.id), keys).associateBy { it.item }
        return ResponseEntity.ok(
            ids.mapNotNull { (link, site) ->
                val id = numbers[site] ?: return@mapNotNull null
                summaries[id]?.let { s ->
                    CardView(
                        link,
                        store.id,
                        id,
                        s.title,
                        grade = s.grade,
                        updatedAfterRating = s.updatedAfterRating,
                        unavailable = s.unavailable,
                        previousGrade = s.previousGrade,
                        prediction = s.prediction?.score,
                        interest = s.interest,
                        modelInterest = s.modelInterest,
                    )
                }
            }
        )
    }

    companion object {
        private fun hostOf(url: String): String? = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()

        private fun PageDecor.toApi() =
            PageDecorInfo(
                facets = facets.map { FacetDecorInfo(facet = it.facet, propertyValues = it.values, after = it.after) },
                panelAfter = panelAfter,
                reviews = reviews?.let { ReviewDecorInfo(it.selector, it.idAttribute, it.idPrefix) },
                pictures = pictures?.selector,
                cards = cards?.let { CardDecorInfo(it.selector, it.link) },
                nextPage = nextPage,
            )
    }
}
