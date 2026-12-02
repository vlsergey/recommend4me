package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.author.authorFacetOf
import io.github.vlsergey.recommend4me.series.SeriesBinding
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.work.Works
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ItemRemoval::class.java)

/**
 * A WORK REMOVED FROM THE LIBRARY — gone from the site — with everything of it in every database: the source's (the
 * work, its texts, pictures, reviews, parts and every vector of them, the pages kept of it alone), the files of its
 * pictures, the user's answers and links, grades, marks and the site's signals, and what the model made of it
 * (predictions, chances, likeness). Nothing is kept to tell it was there: seen on the site again — removed by mistake —
 * it is made anew, as a work never seen.
 *
 * What is learnt of all the works together — the model, the directions of the sets — is made again without it: the
 * change is told as any other.
 */
@Component
class ItemRemoval(
    private val stores: Stores,
    private val works: Works,
    private val seriesBinding: SeriesBinding,
    private val events: ApplicationEventPublisher,
) {

    /** False when there is no such work. */
    fun remove(key: ItemKey): Boolean {
        val store = stores.source(key.source)?.takeIf { it.items.exists(key.id) } ?: return false
        removeFrom(store, key)
        return true
    }

    /** The work [key] of the [store] removed, with everything of it in every database. */
    private fun removeFrom(store: SourceStore, key: ItemKey) {
        val type = stores.typeOf(key.source)
        // Of its work, before the item goes: whether it is graded, the items of it left
        val graded = store.ratings.ofItem(key.id).isNotEmpty()
        val remaining = works.ofKeys(type, listOf(key)).members(key).filter { it != key }
        // The series of its work, before the work may go with it: made anew of the works left; its authors, whose
        // lists of works change
        val series = type.works.worksOf(listOf(key)).values.let(type.series::ofWorks).values
        val authors =
            authorFacetOf(store)
                ?.let { store.items.facets(key.id)[it] }
                .orEmpty()
                .let { store.authors.bindingsOf(store.id, it).values }
        // The files of its pictures first: their names are in the rows that go with the work
        store.files.delete(store.pictures.sync(key.id, emptyList()).orphans)
        store.items.remove(key.id)
        // The texts of its parts and their vectors, kept outside the database: its rows went with it
        store.parts.forget(key.id)
        store.signals.forget(key.id)
        // A word on a match of a mark of any source may name it
        type.sources.forEach { it.marks.forget(key) }
        type.works.forget(key)
        type.models.forget(key)
        type.likeness.forget(key)
        type.searchJudgments.forget(key)
        type.searchScores.forget(key)
        seriesBinding.refresh(type, type.series.worksOf(series).values.flatten() + type.works.worksOf(remaining).values)
        store.authors.works.changed(authors, Instant.now())
        log.info("{}: {} removed from the library, with everything of it", key.source, key.id)
        events.publishEvent(SiteItemRemoveEvent(type.id, key.source, key.id, remaining, graded))
    }
}
