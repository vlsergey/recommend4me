package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.SiteItemCastEncodeEvent
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.textvector.SiteItemTextVectorChangeEvent
import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * WHAT THE WORKS' ITEMS CHANGED THAT THE MODELS OF THE FACETS LEARN FROM: of no word of the user's the items the sites
 * wrote or removed, their texts' vectors, their parts, the names of their casts — counted beside the models, every
 * facet fitted again at a hundredth of the works they learnt of ([FacetRefits.counted]; owner, 2026-11-24: a chapter of
 * a rated work read fitted them again, and every work's fields were made anew) —; items put one work or apart by the
 * user's word — every facet of their sources fitted after the quiet. The models learn of the works the user marked — of
 * the answers on their values — and calibrate on the works rated (docs/computations.md, 5 and 7): a change of a work
 * the user neither answered on nor rated changes nothing they learn of, and plans no refit (owner, 2026-11-19: "I hope
 * the chapters read influence the training only if those works were marked or rated").
 */
@Component
internal class FacetRefitItemEvents(private val refits: FacetRefits, private val stores: Stores) {
    /** What a site says of its items written: those of works the user answered on or rated counted. */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener
    fun itemsWritten(event: SiteItemWriteEvent) = ofLearnt(event.source, event.ids, "items")

    /** A site's item removed: the items left of its work counted. */
    @EventListener
    fun itemRemoved(event: SiteItemRemoveEvent) =
        event.remaining.groupBy({ it.source }, { it.id }).forEach { (source, ids) -> ofLearnt(source, ids, "items") }

    /**
     * Items put one work or apart by the user's word: of the works answered on or rated, the answers stand over other
     * items now — every facet of their sources fitted after the quiet.
     */
    @EventListener
    fun regrouped(event: WorkGroupChangeEvent) {
        val type = stores.type(event.type) ?: return
        if (event.works.isEmpty()) return
        type.works
            .itemsOf(event.works)
            .values
            .flatten()
            .groupBy({ it.source }, { it.id })
            .filter { (source, ids) -> learnt(source, ids) > 0 }
            .keys
            .forEach { refits.changed(it, "regrouped", works = true) }
    }

    @EventListener
    fun textVectorsChanged(event: SiteItemTextVectorChangeEvent) = ofLearnt(event.source, event.ids, "texts")

    @EventListener fun partsSaved(event: SiteItemChapterChangeEvent) = ofLearnt(event.source, event.ids, "parts")

    /** The names of the works' casts encoded: the models of the characters and pairings read them. */
    @EventListener fun castNamesEncoded(event: SiteItemCastEncodeEvent) = ofLearnt(event.source, event.ids, "castNames")

    /**
     * The items [ids] of the [source] changed by no word of the user's, for the [reason]: those of works the user
     * answered on or rated counted.
     */
    private fun ofLearnt(source: String, ids: Collection<Long>, reason: String) =
        refits.counted(source, reason, learnt(source, ids))

    /**
     * How many of the items [ids] of the [source] are of works the user answered on or rated: what the models learn.
     */
    private fun learnt(source: String, ids: Collection<Long>): Int {
        val s = stores.source(source) ?: return 0
        val learnt =
            s.corrections.facetsOf(ids).filterValues { it.isNotEmpty() }.keys +
                s.ratings.ofItems(ids).map { it.itemId } +
                s.interest.ofItems(ids).keys
        return ids.count { it in learnt }
    }
}
