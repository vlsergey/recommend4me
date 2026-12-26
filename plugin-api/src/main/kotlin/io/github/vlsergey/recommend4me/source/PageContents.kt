package io.github.vlsergey.recommend4me.source

import java.time.Instant
import org.jooq.DSLContext

/**
 * What the site's parser can tell from one page, including its address. A key names the thing a later page could say
 * more recently. A live [capture] and an isolated [read] describe the parser's writes in exactly the same terms.
 */
object PageContents {
    /**
     * Parse once, forwarding reads and writes to [context]. The source may add keys to [extra] as it goes. Return the
     * actual result even if the parser used an item number whose site id we never saw in this reading.
     */
    fun capture(
        context: SourceContext,
        extra: Collection<String> = emptyList(),
        parse: (SourceContext) -> List<Long>,
    ): ParsedPage {
        val keys = PageKeys()
        val items = parse(PageContext(keys, context))
        return ParsedPage(items, keys.result(extra, items)).also { if (!keys.complete) it.empty = false }
    }

    /**
     * Describe a stored page without writing anything. Item numbers are local to this reading.
     *
     * The source can collect keys of its own in [extra] during parsing. A page requiring data from elsewhere cannot
     * safely stand in for another page, or be discarded itself.
     */
    fun read(
        extra: Collection<String> = emptyList(),
        parse: (SourceContext) -> Unit,
    ): List<String> {
        val keys = PageKeys()
        return try {
            parse(PageContext(keys))
            keys.result(extra)
        } catch (_: NeedsOtherData) {
            emptyList()
        } catch (_: PageNotReady) {
            emptyList()
        }
    }

    /** The page supplies this fact even if a newer value in the store precluded a write. */
    fun note(items: ItemStore, key: String) {
        if (items is PageItems) items.keys.add(key)
    }

    /** Keep a capture for another attempt. A direct read outside page storage still returns its usual result. */
    fun retry(items: ItemStore, reason: String) {
        if (items is PageItems) throw PageNotReady(reason)
    }

    /**
     * Write the combined [values] but count only the members [shown] on this page. A person's profile says they edited
     * a work even on a second visit. It says nothing about the other editors kept with them.
     */
    fun merge(
        items: ItemFacetStore,
        itemId: Long,
        facet: String,
        values: List<FacetValue>,
        shown: List<FacetValue>,
    ) {
        if (items is PageItems) items.fields.write(itemId, facet, values, shown)
        else items.setFacet(itemId, facet, values)
    }

    /** A source's own kind of information, in a namespace separate from the common writes. */
    fun key(kind: String, vararg parts: String): String = encoded("x", kind, *parts)

    /**
     * A smaller set for the first pass in memory to find possible replacements. A later card can give only some fields,
     * and a later review can be an excerpt. Keep the full keys in the database and compare them before discarding any
     * page. Each key belongs to the same group wherever it occurs.
     */
    fun group(key: String): String {
        val fields = key.substringAfter(':')
        val first = fields.substringBefore(':')
        return when (key.substringBefore(':')) {
            "head",
            "date",
            "version",
            "signal",
            "availability",
            "num",
            "text",
            "pictures",
            "facet" -> "w:$first"
            "v",
            "named" -> membership(fields, first)
            "pos",
            "title",
            "published" -> "part:$fields"
            "comment",
            "by",
            "stars",
            "posted" -> "review:$fields"
            "seriesTitle",
            "seriesText",
            "seriesStatus",
            "seriesStart",
            "seriesUpdate" -> "series:$first"
            "order" -> "member:$fields"
            "place" -> "places:$first"
            "synonym" -> "synonyms:${fields.substringBeforeLast(':')}"
            "parent" -> "parents:${fields.substringBeforeLast(':')}"
            "fandom" -> "fandoms:$first"
            else -> key
        }
    }

    private fun membership(fields: String, item: String): String {
        val facet = fields.substringAfter(':').substringBefore(':')
        return when (facet) {
            "tag",
            "pairing",
            "fandom" -> "w:$item"
            else -> "v:$fields"
        }
    }
}

/** The colon between parts and the escape itself are never text of a part as written. */
private fun encoded(kind: String, vararg parts: String): String = buildString {
    append(kind)
    for (part in parts) {
        append(':')
        append(part.replace("%", "%25").replace(":", "%3A"))
    }
}

private class NeedsOtherData : RuntimeException()

/** Only the site's identifiers ever leave a reading. A lookup alone says nothing about the item. */
private class PageKeys {
    private val numbers = HashMap<String, Long>()
    private val sites = HashMap<Long, String>()
    private val found = LinkedHashSet<String>()
    var complete = true
        private set

    fun localId(siteId: String): Long = numbers.getOrPut(siteId) { (numbers.size + 1L).also { sites[it] = siteId } }

    fun bind(siteId: String, id: Long) {
        val previousSite = sites.putIfAbsent(id, siteId)
        val previousId = numbers.putIfAbsent(siteId, id)
        if (previousSite != null && previousSite != siteId) incomplete()
        if (previousId != null && previousId != id) incomplete()
    }

    fun site(id: Long): String = sites[id] ?: "".also { incomplete() }

    fun add(kind: String, vararg parts: String) {
        found += encoded(kind, *parts)
    }

    fun incomplete() {
        complete = false
    }

    /** Even a parser that catches a failed lookup must leave no partial evidence for deletion. */
    fun unknown(): Nothing {
        incomplete()
        throw NeedsOtherData()
    }

    fun result(extra: Collection<String>, items: List<Long> = emptyList()): List<String> {
        if (!complete || items.any { it !in sites }) return emptyList()
        found.addAll(extra)
        return found.toList()
    }
}

private class PageContext(
    private val keys: PageKeys,
    private val source: SourceContext? = null,
) : SourceContext, SiteSignals {
    override val items: ItemStore = PageItems(keys, source?.items)
    override val signals: SiteSignals
        get() = this

    override fun setSignal(itemId: Long, signal: String, value: String?) {
        source?.signals?.setSignal(itemId, signal, value)
        keys.add("signal", keys.site(itemId), signal)
    }

    override fun authorPlaces(author: String, urls: List<String>) {
        source?.authorPlaces(author, urls)
        keys.add("places", author)
        urls.forEach { keys.add("place", author, it) }
    }

    override fun authorWorks(author: String, counts: Map<AuthorRole, Int>) {
        source?.authorWorks(author, counts)
        counts.keys.forEach { keys.add("count", author, it.name) }
    }

    override val database: DSLContext
        get() = source?.database ?: keys.unknown()

    override val settings: SourceSettings
        get() = source?.settings ?: keys.unknown()

    override fun keepPage(url: String, html: String, itemId: Long?) =
        (source ?: keys.unknown()).keepPage(url, html, itemId)

    override fun keepPage(page: CapturedPage, itemId: Long?, keys: List<String>) =
        (source ?: this.keys.unknown()).keepPage(page, itemId, keys)

    override fun gradedItems(): Set<Long> = source?.gradedItems() ?: keys.unknown()

    override fun inOrder(ids: Collection<Long>): LongArray = source?.inOrder(ids) ?: keys.unknown()

    override fun jobState(key: String): String? = (source ?: keys.unknown()).jobState(key)

    override fun inBackground(name: String, task: () -> Unit): Begun =
        source?.inBackground(name, task) ?: keys.unknown()
}

private class PageNumbers(private val keys: PageKeys, private val store: ItemNumbers?) : ItemNumbers {
    override fun idOf(siteId: String): Long? {
        if (store == null) return keys.localId(siteId)
        return store.idOf(siteId)?.also { keys.bind(siteId, it) }
    }

    override fun idsOf(siteIds: Collection<String>): Map<String, Long> {
        if (store == null) return siteIds.associateWith(keys::localId)
        return store.idsOf(siteIds).also { found -> found.forEach { (siteId, id) -> keys.bind(siteId, id) } }
    }
}

/** The fields a page wrote, including explicit removals. Fields it omitted remain known only from other pages. */
private class PageItems(
    val keys: PageKeys,
    private val store: ItemStore?,
    val fields: PageFacets = PageFacets(keys, store),
) :
    ItemStore,
    ItemNumbers by PageNumbers(keys, store),
    ItemFacetStore by fields,
    ItemPartStore by PageParts(keys, store),
    ItemReviewStore by PageReviews(keys, store),
    ItemSeriesStore by PageSeries(keys, store) {
    override fun upsert(item: ItemHead, now: Instant): Upserted {
        val written = store?.upsert(item, now)?.also { keys.bind(item.siteId, it.id) }
        keys.add("head", item.siteId)
        if (item.updatedAt != null) keys.add("date", item.siteId)
        if (item.version.isNotEmpty()) keys.add("version", item.siteId)
        return written ?: Upserted(keys.localId(item.siteId), false)
    }

    override fun availability(itemId: Long, reason: Unavailable?, checkedAt: Instant) {
        store?.availability(itemId, reason, checkedAt)
        keys.add("availability", keys.site(itemId))
    }

    override fun setNumbers(itemId: Long, numbers: Map<String, Double?>) {
        store?.setNumbers(itemId, numbers)
        val site = keys.site(itemId)
        numbers.keys.forEach { keys.add("num", site, it) }
    }

    override fun setTexts(itemId: Long, texts: Map<String, String?>) {
        store?.setTexts(itemId, texts)
        val site = keys.site(itemId)
        texts.keys.forEach { keys.add("text", site, it) }
    }

    override fun setPictures(itemId: Long, urls: List<String?>) {
        store?.setPictures(itemId, urls)
        keys.add("pictures", keys.site(itemId))
    }

    override fun find(itemId: Long): StoredItem? =
        (store ?: keys.unknown()).find(itemId)?.also { keys.bind(it.siteId, itemId) }

    override fun remove(itemId: Long) {
        (store ?: keys.unknown()).remove(itemId)
        keys.incomplete()
    }

    override fun count(): Int = store?.count() ?: keys.unknown()

    override fun latestUpdate(): Instant? = (store ?: keys.unknown()).latestUpdate()
}

/** A complete listing and each of its members convey separate information. Names can be absent on a later page. */
private class PageFacets(private val keys: PageKeys, private val store: ItemFacetStore?) : ItemFacetStore {
    private val written = HashMap<Long, MutableMap<String, List<String>>>()

    override fun setFacet(itemId: Long, facet: String, values: List<FacetValue>) = write(itemId, facet, values, null)

    fun write(itemId: Long, facet: String, values: List<FacetValue>, shown: List<FacetValue>?) {
        store?.setFacet(itemId, facet, values)
        val site = keys.site(itemId)
        if (shown == null) keys.add("facet", site, facet)
        for (value in shown ?: values) {
            keys.add("v", site, facet, value.key)
            if (value.name != null) keys.add("named", site, facet, value.key)
        }
        if (store == null) written.getOrPut(itemId) { HashMap() }[facet] = values.map { it.key }
    }

    override fun facets(itemId: Long): Map<String, List<String>> = store?.facets(itemId) ?: written[itemId].orEmpty()

    override fun nameFacetValues(facet: String, names: Map<String, String>) {
        store?.nameFacetValues(facet, names)
        names.keys.forEach { keys.add("name", facet, it) }
    }

    override fun describeFacetValues(facet: String, descriptions: Map<String, String>) {
        store?.describeFacetValues(facet, descriptions)
        descriptions.keys.forEach { keys.add("description", facet, it) }
    }

    override fun setFacetValueSynonyms(facet: String, synonyms: Map<String, Map<String, String>>, whole: Boolean) {
        store?.setFacetValueSynonyms(facet, synonyms, whole)
        for ((value, others) in synonyms) {
            if (whole) keys.add("synonyms", facet, value)
            others.keys.forEach { keys.add("synonym", facet, value, it) }
        }
    }

    override fun setFacetValueParents(facet: String, parents: Map<String, Collection<String>>, whole: Boolean) {
        store?.setFacetValueParents(facet, parents, whole)
        for ((value, above) in parents) {
            if (whole) keys.add("parents", facet, value)
            above.forEach { keys.add("parent", facet, value, it) }
        }
    }

    override fun setTagFandoms(fandoms: Map<String, Collection<String>>) {
        store?.setTagFandoms(fandoms)
        for ((tag, worlds) in fandoms) {
            keys.add("fandoms", tag)
            worlds.forEach { keys.add("fandom", tag, it) }
        }
    }

    override fun facetDescriptions(facet: String, keys: Collection<String>): Map<String, String> =
        store?.facetDescriptions(facet, keys) ?: this.keys.unknown()

    override fun keysOfItemsWith(facet: String, keys: Collection<String>): Map<Long, List<String>> =
        store?.keysOfItemsWith(facet, keys) ?: this.keys.unknown()

    override fun valuesByUses(facet: String, offset: Int, limit: Int): List<Pair<String, Int>> =
        store?.valuesByUses(facet, offset, limit) ?: keys.unknown()
}

/** An entire table of contents can be given without a word of the chapters' texts, and the other way round. */
private class PageParts(private val keys: PageKeys, private val store: ItemPartStore?) : ItemPartStore {
    override fun saveParts(itemId: Long, parts: List<PartData>, whole: Boolean) {
        store?.saveParts(itemId, parts, whole)
        val site = keys.site(itemId)
        if (whole) keys.add("toc", site)
        for (part in parts) {
            keys.add("part", site, part.id)
            if (part.position >= 0) keys.add("pos", site, part.id)
            if (part.title != null) keys.add("title", site, part.id)
            if (part.publishedAt != null) keys.add("published", site, part.id)
            if (!part.content.isNullOrBlank()) keys.add("chapter", site, part.id)
        }
    }

    override fun parts(itemId: Long): Map<String, Boolean> = store?.parts(itemId) ?: keys.unknown()

    override fun contents(itemId: Long): List<PartHead> = store?.contents(itemId) ?: keys.unknown()
}

private class PageReviews(private val keys: PageKeys, private val store: ItemReviewStore?) : ItemReviewStore {
    override fun saveReviews(itemId: Long, reviews: List<ReviewData>) {
        store?.saveReviews(itemId, reviews)
        val site = keys.site(itemId)
        for (review in reviews) {
            keys.add("review", site, review.id)
            if (review.content.isNotBlank()) keys.add("comment", site, review.id)
            if (review.author != null) keys.add("by", site, review.id)
            if (review.stars != null) keys.add("stars", site, review.id)
            if (review.postedAt != null) keys.add("posted", site, review.id)
        }
    }

    override fun reviewIds(itemId: Long): Set<String> = store?.reviewIds(itemId) ?: keys.unknown()

    override fun reviewContents(itemId: Long): Map<String, String> = store?.reviewContents(itemId) ?: keys.unknown()
}

private class PageSeries(private val keys: PageKeys, private val store: ItemSeriesStore?) : ItemSeriesStore {
    override fun keepSeries(series: SeriesData) {
        store?.keepSeries(series)
        val key = series.key
        keys.add("series", key)
        if (series.title != null) keys.add("seriesTitle", key)
        if (series.description != null) keys.add("seriesText", key)
        if (series.status != null) keys.add("seriesStatus", key)
        if (series.begunAt != null) keys.add("seriesStart", key)
        if (series.updatedAt != null) keys.add("seriesUpdate", key)
        if (series.whole) keys.add("seriesWhole", key)
        for (work in series.works) {
            keys.add("member", key, keys.site(work.itemId))
            if (series.whole || work.position != null) keys.add("order", key, keys.site(work.itemId))
        }
    }

    override fun placeInSeries(itemId: Long, key: String, position: Int) {
        store?.placeInSeries(itemId, key, position)
        val site = keys.site(itemId)
        keys.add("member", key, site)
        keys.add("order", key, site)
    }
}
