package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.cast.SiteItemCastEncodeEvent
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.picture.SiteItemPictureAnalysisEvent
import io.github.vlsergey.recommend4me.setvector.SiteItemSetVectorChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.textvector.SiteItemTextVectorChangeEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT THE SITES' ITEMS CHANGED THAT THE INDEX OF THE LIST HOLDS ([ListIndexing]), each change a reason the interface
 * words: what a site says of an item, its chapters, its pictures, and what is made of the site's item alone — the
 * vectors of its texts, the names of its cast, the vectors of its sets — told by the works making them: its date set,
 * its work's documents made anew.
 */
@Component
internal class ListSiteItemEvents(private val stores: Stores, private val indexing: ListIndexing) {
    /** What the site says of items written. */
    @EventListener
    fun itemsWritten(event: SiteItemWriteEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_OTHER_FIELDS, "items")

    /** A site's item removed: the items left of its work, of other sites, written anew. */
    @EventListener
    fun itemRemoved(event: SiteItemRemoveEvent) =
        event.remaining.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            indexing.itemsChanged(source(source), ids, WorkDatum.ITEM_OTHER_FIELDS, "items")
        }

    /**
     * The texts of the works' chapters written: what their windows and the search read; the words and the characters of
     * their texts among their numbers dated as they change
     * ([io.github.vlsergey.recommend4me.part.PartCounts.totalled]).
     */
    @EventListener
    fun chaptersWritten(event: SiteItemChapterChangeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_CHAPTER_TEXTS, "parts")

    /** The works' pictures analysed: what their fields, expectations and sets read. */
    @EventListener
    fun picturesAnalysed(event: SiteItemPictureAnalysisEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.ITEM_PICTURE_ANALYSES, "pictures")

    /** The vectors of the items' texts written or dropped: what their fields, expectations and search read. */
    @EventListener
    fun textVectorsChanged(event: SiteItemTextVectorChangeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.TEXT_FIELD_VECTORS, "texts")

    /** The names of the items' casts encoded: what their fields read. */
    @EventListener
    fun castNamesEncoded(event: SiteItemCastEncodeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.CAST_NAME_VECTORS, "castNames")

    /** The vectors of the items' sets came out other: what their fields and expectations read. */
    @EventListener
    fun setVectorsChanged(event: SiteItemSetVectorChangeEvent) =
        indexing.itemsChanged(source(event.source), event.ids, WorkDatum.SET_VECTORS, "setVectors")

    private fun source(id: String) = stores.source(id)!!
}
