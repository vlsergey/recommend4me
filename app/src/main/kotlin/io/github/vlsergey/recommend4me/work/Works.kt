package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.contenttype.StandardValue
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Works::class.java)

/**
 * Which items are one work: the items of a normalized work of several ([WorkRepository]), the one that says the most of
 * it first ([WorkGroups]). An item of no other is a work alone. Read at the start of an operation: of the items it is
 * of by their keys, of every one only by a work of the queue.
 */
class WorkClusters(private val clusters: Map<ItemKey, List<ItemKey>>) {
    /** The item that names each work of several: the first of its members by key. */
    private val representatives = clusters.mapValues { (_, members) -> members.minBy { it.toString() } }

    /**
     * The items that are the same work as [key], [key] first, the others saying the most first; [key] alone of none.
     */
    fun members(key: ItemKey): List<ItemKey> = clusters[key]?.let { listOf(key) + (it - key) } ?: listOf(key)

    /** The items that are the same work as [key], the one that says the most first; [key] alone of none. */
    fun fullestFirst(key: ItemKey): List<ItemKey> = clusters[key] ?: listOf(key)

    /** The item the work of [key] is shown with: the one that says the most of it. */
    fun shown(key: ItemKey): ItemKey = clusters[key]?.first() ?: key

    /** The work an item is of: the same number for every item of a work. */
    fun work(key: ItemKey): Long = Vectors.keyOf(representative(key).toString())

    /** The item that names the work: the first of its members by key. Every member keeps its own card. */
    fun representative(key: ItemKey): ItemKey = representatives[key] ?: key

    fun linked(key: ItemKey): Boolean = key in clusters

    /** Every work of more than one item: its items. */
    fun linkedWorks(): List<List<ItemKey>> = clusters.values.distinct()

    companion object {
        /** The works of several items as [groups] of them, each the one that says the most first. */
        fun of(groups: List<List<ItemKey>>): WorkClusters =
            WorkClusters(groups.flatMap { members -> members.map { it to members } }.toMap())
    }
}

@Component
class Works(private val stores: Stores, private val events: ApplicationEventPublisher) {
    /** The works of several items of a content type, across its sources and within each. */
    fun of(reads: WholeReads, type: TypeStore): WorkClusters = WorkClusters.of(type.links.groups(reads))

    /**
     * Which items of the [type] are one work, of the works of the items [keys] alone: what a request of a few works
     * asks — by the indexes of the bindings, no reading of every work of several.
     */
    fun ofKeys(type: TypeStore, keys: Collection<ItemKey>): WorkClusters = WorkClusters.of(type.links.groupsOf(keys))

    /**
     * The order a work of several items is shown by them, of each of the items [ids] of the source, kept with its
     * binding ([WorkRepository.measured]): whether the site gives it a value the work is shown by first
     * ([StandardValue.shownFirst] — a finished book), then how much it says of the work — the characters of its texts,
     * then how many values its facets have, both counted by the database. The first of them is the one the work is
     * shown with ([WorkClusters.shown]).
     */
    private fun measure(s: SourceStore, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val chars = s.items.lengthsOf(ids)
        val values = s.items.valueCountsOf(ids)
        val first =
            s.schema.facets.flatMapTo(HashSet()) { facet ->
                val keys = facet.standard?.values.orEmpty().filter { it.shownFirst }.map { it.key }
                s.items.withAnyOf(ids, facet.key, keys)
            }
        s.works.measured(
            s.id,
            ids.associateWith { id ->
                (chars[id] ?: 0L) * FIELDS_AT_MOST + (values[id] ?: 0).toLong().coerceAtMost(FIELDS_AT_MOST - 1)
            },
            first,
        )
    }

    /**
     * The [items] of the source — id to version — bound if not yet, their versions kept; one at a time: two at once
     * would bind one item twice.
     */
    @Synchronized
    private fun bind(s: SourceStore, items: Map<Long, String>) {
        val bound = s.works.boundAmong(s.id, items.keys)
        items
            .filter { (id, version) -> bound[id].let { it != null && it != version } }
            .forEach { (id, version) -> s.works.setVersion(ItemKey(s.id, id), version) }
        val fresh = items - bound.keys
        if (fresh.isEmpty()) return
        s.works.bindNew(s.id, fresh, Instant.now())
        log.info("{}: {} items bound to normalized works of their own", s.id, fresh.size)
    }

    /** The items [event] names that are there bound at once, before anything reads the works. */
    @Order(BIND_FIRST)
    @EventListener
    fun itemsChanged(event: SiteItemWriteEvent) {
        val s = stores.source(event.source) ?: return
        bind(s, s.items.heads(event.ids).mapValues { it.value.version })
        measure(s, event.ids)
    }

    /**
     * The works of the items written changed: told after every binding of the items — to their works, tags, fandoms,
     * authors — the last of the listeners of the writing, so whatever reads the works reads them bound. A site's item
     * written is the site's word; a work changed follows of it (owner, 2026-11-19: "a page read again leads to the item
     * written, and that to the work changed").
     */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener
    fun written(event: SiteItemWriteEvent) =
        events.publishEvent(WorkChangeEvent(event.source, event.ids, bySite = true))

    /**
     * A site's item removed: its work read again — of the items left of other sites, the work changed; of none, gone —
     * and the item itself, its documents taken out.
     */
    @EventListener
    fun removed(event: SiteItemRemoveEvent) {
        events.publishEvent(WorkChangeEvent(event.source, listOf(event.itemId), bySite = true))
        event.remaining.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            events.publishEvent(WorkChangeEvent(source, ids, bySite = true))
        }
    }

    /**
     * Before anything reads the works of a site opened: every item of it measured if it never was. Not every item bound
     * again: an item is bound as it is written ([itemsChanged]) — a start binds nothing "just in case" (user,
     * 2026-11-18).
     */
    @Order(BIND_FIRST)
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        val unmeasured = s.works.unmeasured(s.id)
        measure(s, unmeasured)
        if (unmeasured.isNotEmpty()) log.info("{}: {} items measured for their works", s.id, unmeasured.size)
    }

    companion object {
        /** Above any number of values a work has: the characters of its texts come first. */
        private const val FIELDS_AT_MOST = 100_000L

        /** The place of the binding among the listeners: the first, before anything reads the works. */
        private const val BIND_FIRST = -200
    }
}
