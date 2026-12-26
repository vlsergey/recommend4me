package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.author.AuthorBinding
import io.github.vlsergey.recommend4me.author.AuthorPlaces
import io.github.vlsergey.recommend4me.author.SiteAuthorRef
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.capture.PageKeys
import io.github.vlsergey.recommend4me.capture.PageSecrets
import io.github.vlsergey.recommend4me.capture.SitePageReadEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemRemoval
import io.github.vlsergey.recommend4me.picture.SiteItemPictureListEvent
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.tag.KeptOutWorks
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import java.time.Instant
import kotlin.concurrent.withLock
import org.jooq.DSLContext
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/** The [SourceContext] the application hands each source: its stores behind the plugin API. */
@Component
class SourceContexts(
    private val stores: Stores,
    private val settings: Settings,
    private val events: ApplicationEventPublisher,
    /** A work a source keeps no more removed as the user removes one: got when asked for, it reads the sources too. */
    private val removal: ObjectProvider<ItemRemoval>,
    /**
     * The works their tags keep out of the library, of every source alike: got when asked for, it reads the sources.
     */
    private val keptOut: ObjectProvider<KeptOutWorks>,
    /** The places on the web the authors' pages list: got when asked for, it reads the sources too. */
    private val authorPlaces: ObjectProvider<AuthorPlaces>,
    /** The authors of the sites bound to the normalized ones: got when asked for, it reads the sources too. */
    private val authorBinding: ObjectProvider<AuthorBinding>,
    /** The index of the list: the predictions the items are put in the order of. */
    private val indexes: ListIndexes,
    /** Where a source's own work is begun: never a thread of the source's own. */
    private val background: Background,
) {

    fun of(sourceId: String, recovering: Boolean = false): SourceContext {
        val store = stores.source(sourceId) ?: error("No such source: $sourceId")
        return Context(store, recovering)
    }

    private inner class Context(private val store: SourceStore, recovering: Boolean) : SourceContext {
        override val items: ItemStore =
            keptOut
                .getObject()
                .guard(store, Items(store, events, recovering) { removal.getObject().remove(ItemKey(store.id, it)) })
        override val database: DSLContext
            get() = store.sourceDsl

        override val settings: SourceSettings = this@SourceContexts.settings.of(store.id)
        override val signals: SiteSignals =
            object : SiteSignals {
                override fun setSignal(itemId: Long, signal: String, value: String?) =
                    store.writing.withLock { store.signals.set(itemId, signal, value) }
            }

        // Legacy callers supply no parse outcome. Lack of keys alone cannot tell whether their page was empty.
        override fun keepPage(url: String, html: String, itemId: Long?) =
            keep(CapturedPage(url, html, Instant.now()), itemId, emptyList())

        override fun keepPage(page: CapturedPage, itemId: Long?, keys: List<String>) {
            if (itemId != null || keys.isNotEmpty()) keep(page, itemId, keys)
        }

        private fun keep(page: CapturedPage, itemId: Long?, keys: List<String>) {
            val clean = PageSecrets.stripped(page.html)
            val contents = PageKeys.after(page.url, keys)
            store.writing.withLock {
                store.pages.keep(page.url, clean, itemId, page.capturedAt, Instant.now(), contents)
            }
            if (contents != null) events.publishEvent(SitePageReadEvent(store.id))
        }

        override fun authorPlaces(author: String, urls: List<String>) =
            authorPlaces.getObject().said(store.id, author, urls)

        override fun authorWorks(author: String, counts: Map<AuthorRole, Int>) {
            // Kept with the site's author: one of no work kept yet bound first
            authorBinding.getObject().bind(store, listOf(author))
            store.authors.worksSeen.said(SiteAuthorRef(store.id, author), counts)
        }

        override fun gradedItems(): Set<Long> = store.ratings.gradedItems()

        override fun inOrder(ids: Collection<Long>): LongArray {
            val asked = ids.distinct()
            // Of the items asked alone, by their numbers: their grades, predictions and dates
            val graded = store.ratings.ofItems(asked).mapTo(HashSet()) { it.itemId }
            val predicted = indexes.of(store.type).searching { ListPredictions.of(it, store.id, asked) }
            val heads = store.items.heads(asked)
            return asked
                .sortedWith(
                    compareByDescending<Long> { it in graded }
                        .thenByDescending { predicted[it]?.score ?: Double.NEGATIVE_INFINITY }
                        .thenByDescending { heads[it]?.updatedAt }
                )
                .toLongArray()
        }

        override fun jobState(key: String): String? = this@SourceContexts.settings.get("job.${store.id}.$key")

        override fun inBackground(name: String, task: () -> Unit): Begun = background.start(name, task)
    }

    /**
     * The source's writes, one at a time ([SourceStore.writing]); its reads free. Its items' facets, reviews, parts and
     * series are kept by stores of their own. A work is named by the application's number of it, as the plugin's own
     * tables of the source's database bind it too.
     */
    private class Items(
        private val store: SourceStore,
        private val events: ApplicationEventPublisher,
        recovering: Boolean,
        private val removal: (Long) -> Unit,
    ) :
        ItemStore,
        ItemNumbers by store.items,
        ItemFacetStore by SourceItemFacets(store, events),
        ItemReviewStore by SourceItemReviews(store, recovering),
        ItemPartStore by SourceItemParts(store, events, recovering),
        ItemSeriesStore by SourceItemSeries(store, events) {
        private fun <T> write(block: () -> T): T = store.writing.withLock(block)

        override fun upsert(item: ItemHead, now: Instant): Upserted = write { store.items.upsert(item, now) }

        override fun find(itemId: Long): StoredItem? = store.items.find(itemId)

        override fun availability(itemId: Long, reason: Unavailable?, checkedAt: Instant) = write {
            store.items.availability(itemId, reason, checkedAt)
        }

        override fun remove(itemId: Long) = removal(itemId)

        override fun count(): Int = store.items.count()

        override fun latestUpdate(): Instant? = store.items.latestUpdate()

        override fun setNumbers(itemId: Long, numbers: Map<String, Double?>) = write {
            store.items.setNumbers(itemId, numbers)
        }

        override fun setTexts(itemId: Long, texts: Map<String, String?>) = write { store.items.setTexts(itemId, texts) }

        override fun setPictures(itemId: Long, urls: List<String?>) {
            val synced = write { store.pictures.sync(itemId, urls).also { store.files.delete(it.orphans) } }
            // Listed again as they were: nothing new to download
            if (synced.changed) events.publishEvent(SiteItemPictureListEvent(store.id))
        }
    }
}
