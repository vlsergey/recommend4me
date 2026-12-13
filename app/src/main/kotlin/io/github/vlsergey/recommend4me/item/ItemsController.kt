package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.ItemsApi
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemPrediction
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import io.github.vlsergey.recommend4me.api.model.PartText
import io.github.vlsergey.recommend4me.picture.PictureService
import io.github.vlsergey.recommend4me.picture.Served
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.StoredItem
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.text.TextForm
import jakarta.servlet.http.HttpServletResponse
import java.net.URI
import java.time.Duration
import org.apache.catalina.connector.ClientAbortException
import org.slf4j.LoggerFactory
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.core.io.FileSystemResource
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.json.JsonMapper

private val log = LoggerFactory.getLogger(ItemsController::class.java)

/**
 * The answer [found] gives of the item [item] of the source [source] — its store and its head; refused when the source
 * or the item is not known.
 */
internal inline fun <T : Any> Stores.answerOn(
    source: String,
    item: Long,
    found: (SourceStore, StoredItem) -> ResponseEntity<T>,
): ResponseEntity<T> {
    val store = source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
    val head = store.items.find(item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
    return found(store, head)
}

/** The list of the works and a work itself: what it is, its pages and pictures, read again from the site or removed. */
@RestController
class ItemsController(
    private val stores: Stores,
    private val list: ItemList,
    private val filters: ListFilters,
    private val details: ItemDetailsReader,
    private val models: ItemModelsReader,
    private val pictures: PictureService,
    private val contexts: SourceContexts,
    private val removal: ItemRemoval,
    private val json: JsonMapper,
) : ItemsApi {

    override fun removeItem(source: String, item: Long): ResponseEntity<Unit> =
        if (removal.remove(ItemKey(source, item))) ResponseEntity.noContent().build()
        else Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")

    /**
     * The page of the list, its cards as the index of the list holds them ([ItemList]): of a search, a version of it as
     * every step of the search ends, a line of JSON each, written and sent on the thread of the request as it is made
     * (api: listItems, written here by hand — the API's interface has no stream); of a list not searched, the page
     * alone. The one who asked gone, the next line fails to be sent, and the page is given up.
     */
    @PostMapping(
        "/api/types/{type}/items",
        consumes = [MediaType.APPLICATION_JSON_VALUE],
        produces = [MediaType.APPLICATION_NDJSON_VALUE],
    )
    fun listItems(@PathVariable type: String, @RequestBody itemQuery: ItemQuery, response: HttpServletResponse) {
        response.contentType = MediaType.APPLICATION_NDJSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        val out = response.outputStream
        fun send(page: ItemPage) {
            out.write(json.writeValueAsBytes(page))
            out.write('\n'.code)
            out.flush()
        }
        try {
            send(pageOf(type, itemQuery) { page, next -> send(page.copy(refining = next)) })
        } catch (e: ClientAbortException) {
            log.info("{}: a page of the list given up by the one who asked: {}", type, e.message)
        }
    }

    /** The page of the list of the [type] the query [q] asks; of a search, its [versions] told as they are made. */
    private fun pageOf(
        type: String,
        q: ItemQuery,
        versions: ((ItemPage, PageRefinement) -> Unit)?,
    ): ItemPage {
        // A field sent as null is the field left out: the defaults of the API's own schema
        val d = ItemQuery()
        val ranges =
            q.ranges.orEmpty().map {
                NumberRange.parse(it)
                    ?: throw Refusal.BAD_RANGE.refuse(
                        HttpStatus.BAD_REQUEST,
                        "The range '$it' is not 'number=from..to'",
                        "range" to it,
                    )
            }
        val facets =
            q.facets.orEmpty().map { c ->
                // Of a scale, the values from one to the other alone
                val range = if (c.from == null && c.to == null) null else filters.rangeOf(type, c.facet, c.from, c.to)
                FacetChoice(c.facet, c.hidden.orEmpty().toSet(), c.shown?.toSet(), c.withoutHidden == true, range)
            }
        return list.page(
            type,
            ItemView.valueOf((q.view ?: d.view!!).name),
            ItemOrder.valueOf((q.sort ?: d.sort!!).name),
            q.sortNumber,
            q.search,
            facets,
            q.sources?.toSet()?.takeIf { it.isNotEmpty() },
            ranges,
            q.offset ?: d.offset!!,
            q.limit ?: d.limit!!,
            // The line searched read as the interface's language: the one it is typed in
            language = LocaleContextHolder.getLocale().language,
            versions = versions,
        )
    }

    override fun getItem(source: String, item: Long): ResponseEntity<ItemDetails> =
        details.read(ItemKey(source, item))?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")

    override fun getItemFacets(source: String, item: Long): ResponseEntity<List<ItemFacet>> =
        models.facets(ItemKey(source, item))?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")

    override fun getItemPrediction(source: String, item: Long): ResponseEntity<ItemPrediction> =
        models.prediction(ItemKey(source, item))?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")

    override fun refreshItem(source: String, item: Long): ResponseEntity<ItemDetails> =
        stores.answerOn(source, item) { store, _ ->
            refresh(store, item)
            // Its texts encoded in the queue of the computations, as every written work's: not waited for here; its
            // expectation made as its screen is read
            getItem(source, item)
        }

    /**
     * The page of the [item] downloaded again by its source; refused when the source downloads no pages by itself or
     * could not download this one.
     */
    private fun refresh(store: SourceStore, item: Long) {
        val pages =
            store.source.pageDownload
                ?: throw Refusal.NO_DOWNLOADS.refuse(
                    HttpStatus.CONFLICT,
                    "The source ${store.id} does not download pages by itself",
                )
        if (!download(store, pages, item))
            throw Refusal.REFRESH_FAILED.refuse(
                HttpStatus.CONFLICT,
                "The source ${store.id} could not download the page of $item",
            )
    }

    /**
     * Whether the [pages] of the source of the [store] downloaded the page of the [item]; refused when the site did not
     * answer.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun download(store: SourceStore, pages: PageDownload, item: Long): Boolean =
        try {
            pages.refresh(item, contexts.of(store.id))
        } catch (e: Exception) {
            // A boundary: the plugin of a source reads a site, and whatever breaks there — the network, the site's
            // page, the plugin itself — is the site's silence to the user, never the request's failure
            log.warn("{}: {} was not loaded: {}", store.id, item, e.message)
            throw Refusal.SITE_SILENT.refuse(
                    HttpStatus.BAD_GATEWAY,
                    "The site did not answer: ${e.message}",
                    "error" to (e.message ?: e.javaClass.simpleName),
                )
                .apply { initCause(e) }
        }

    override fun getPicture(source: String, item: Long, position: Int, full: Boolean): ResponseEntity<Resource> =
        when (val served = pictures.serve(ItemKey(source, item), position, full)) {
            null -> Refusal.NO_SUCH_PICTURE.notFound("No picture $position of $item of $source")
            // A picture changes only together with its address, and then the file is replaced
            is Served.File ->
                ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(served.contentType))
                    .cacheControl(CacheControl.maxAge(Duration.ofHours(1)))
                    .body(FileSystemResource(served.path))
            is Served.Redirect -> ResponseEntity.status(HttpStatus.FOUND).location(URI.create(served.url)).build()
        }

    override fun getPart(source: String, item: Long, partId: String): ResponseEntity<PartText> =
        stores.source(source)?.parts?.text(item, partId, TextForm.ORIGINAL)?.let { (part, content) ->
            ResponseEntity.ok(PartText(part.partId, part.position, content, part.title))
        } ?: Refusal.NO_SUCH_PART.notFound("No part $partId of $item of $source")
}
