package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.character.CharacterRelationChangeEvent
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.interest.WorkInterestChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.picture.SiteItemPictureAnalysisEvent
import io.github.vlsergey.recommend4me.rating.WorkGradeChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.universe.UniverseChangeEvent
import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT CHANGED THAT THE INDEX OF THE LIST HOLDS ([ListIndexing]), each change a reason the interface words: an item's
 * data, the values the model gives it, an answer, a grade, a mark of interest — its date set, its work's documents made
 * anew —; a regrouping of the works; an index of no date of writing, of every item. The predictions are written into
 * the index by what makes them ([ListPredictions]).
 */
@Component
internal class ListIndexEvents(
    private val stores: Stores,
    private val indexing: ListIndexing,
    private val relisting: ListRelisting,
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

    /** What the site says of items, or what is drafted of them, changed. */
    @EventListener
    fun itemsChanged(event: WorkChangeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_OTHER_FIELDS, "items")

    /**
     * The texts of the works' chapters written: what their windows and the search read; the words and the characters of
     * their texts among their numbers dated as they change
     * ([io.github.vlsergey.recommend4me.part.PartCounts.totalled]).
     */
    @EventListener
    fun chaptersWritten(event: SiteItemChapterChangeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_CHAPTER_TEXTS, "parts")

    /**
     * The dictionary of the universes changed — of its characters, one merged into another or parted from it, too: the
     * documents its changes reach written anew by what their drafts make now ([ListRelisting]).
     */
    @EventListener(UniverseChangeEvent::class, CharacterRelationChangeEvent::class)
    fun universesChanged() = relisting.planDictionaries("universes")

    /** The tags changed: the documents their changes reach written anew ([ListRelisting]). */
    @EventListener(TagChangeEvent::class) fun tagsChanged() = relisting.planDictionaries("tags")

    /** The works' pictures analysed: what their fields, expectations and sets read. */
    @EventListener
    fun picturesAnalysed(event: SiteItemPictureAnalysisEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_PICTURE_ANALYSES, "pictures")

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

    private fun source(id: String) = stores.source(id)!!
}
