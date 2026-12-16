package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.character.CharacterRelationChangeEvent
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.interest.WorkInterestChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.rating.WorkGradeChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.tag.TagNameChangeEvent
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.universe.UniverseChangeEvent
import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT THE USER CHANGED THAT THE INDEX OF THE LIST HOLDS ([ListIndexing]), each change a reason the interface words: an
 * answer, a grade, a mark of interest, the dictionaries — the documents they reach made anew ([ListRelisting]) —; a
 * regrouping of the works; an index of no date of writing, of every item. What the sites' items changed is told apart
 * ([ListSiteItemEvents]); the predictions are written into the index by what makes them ([ListPredictions]).
 */
@Component
internal class ListIndexEvents(
    private val stores: Stores,
    private val indexing: ListIndexing,
    private val relisting: ListRelisting,
    private val tags: Tags,
) {
    /**
     * Of a type opened, what waits of it by the dates of its rows: the items of a source to be written, the works whose
     * items are to be asked anew, the changes of the dictionaries to be applied. What the data say, nothing for the
     * start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        type.sources.filter { it.changes.waiting(1).isNotEmpty() }.forEach { indexing.plan(it.id, "start") }
        if (relisting.worksWait(type)) relisting.planWorks(type.id, "start")
        if (relisting.dictionariesWait()) relisting.planDictionaries("start")
    }

    /**
     * The dictionary of the universes changed — of its characters, one merged into another or parted from it, too: the
     * documents its changes reach written anew by what their drafts make now ([ListRelisting]).
     */
    @EventListener(UniverseChangeEvent::class, CharacterRelationChangeEvent::class)
    fun universesChanged() = relisting.planDictionaries("universes")

    /** The tags changed: the documents their changes reach written anew ([ListRelisting]). */
    @EventListener(TagChangeEvent::class) fun tagsChanged() = relisting.planDictionaries("tags")

    /** The documents of items outdated by a change of the user's or of a dictionary: written anew. */
    @EventListener fun listingOutdated(event: SiteItemListingOutdateEvent) = indexing.plan(event.source, "relisted")

    /** A tag named otherwise: the documents of its works, found by its name, written anew. */
    @EventListener
    fun tagRenamed(event: TagNameChangeEvent) {
        val scope = tags.scope() ?: return
        tags.itemsOf(scope, event.facet, listOf(event.tag)).groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            stores.source(source)?.let { indexing.itemsChanged(it, ids, WorkDatum.ITEM_OTHER_FIELDS, "tags") }
        }
    }

    @EventListener
    fun answered(event: WorkFieldChangeEvent) =
        relisting.worksChanged(
            stores.type(event.type)!!,
            event.itemIds.map { ItemKey(event.source, it) },
            WorkDatum.USER_VALUE_ANSWERS,
            "answer",
        )

    @EventListener
    fun gradesChanged(event: WorkGradeChangeEvent) =
        relisting.worksChanged(
            stores.type(event.type)!!,
            listOf(ItemKey(event.source, event.itemId)),
            WorkDatum.USER_GRADES_AND_INTEREST,
            if (event.merged) "regrouped" else "grade",
        )

    @EventListener
    fun interestChanged(event: WorkInterestChangeEvent) =
        relisting.worksChanged(
            stores.type(event.type)!!,
            listOf(ItemKey(event.source, event.itemId)),
            WorkDatum.USER_GRADES_AND_INTEREST,
            if (event.merged) "regrouped" else "interest",
        )

    /**
     * Works put together or apart: two works merged or an item taken out dated by it
     * ([io.github.vlsergey.recommend4me.work.WorkMembership]); of works put in a series, of authors, nothing to write.
     */
    @EventListener fun regrouped(event: WorkGroupChangeEvent) = relisting.planWorks(event.type, "regrouped")
}
