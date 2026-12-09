package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagRef
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.FandomRepository
import java.time.Instant
import org.springframework.stereotype.Component

/** A work the agents note of: the store of its item asked by, the item, the normalized work. */
class NotedWork(val store: SourceStore, val item: ItemKey, val work: Long)

/**
 * WHAT THE NOTES OF THE AGENTS NAME, as the API shows them: the work of an item asked by, the tags by their names, the
 * groups in their order — read by their keys.
 */
@Component
class WorkNoting(private val stores: Stores) {
    /** The work of the item [item] of the [source]; refused of no such source or item. */
    fun workOf(source: String, item: Long): NotedWork {
        val store = stores.source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
        if (store.items.find(item) == null) Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val key = ItemKey(source, item)
        return NotedWork(store, key, store.works.of(key, Instant.now()))
    }

    /** The tags [ids] as references, named as they are shown; those that are no more, by their keys. */
    fun tagRefs(ids: Collection<Long>): Map<Long, TagRef> {
        if (ids.isEmpty()) return emptyMap()
        val names = tags().stats.shown(Which.of(ids.map(TagRepository::key)))
        return ids.associateWith {
            TagRef(TagRepository.key(it), names[TagRepository.key(it)] ?: TagRepository.key(it))
        }
    }

    /** The places of the groups in their order, by their keys. */
    fun groupOrder(): Map<String, Int> = tags().sorts.groups().associate { it.key to it.position }

    /** The ids of the tags [keys]; refused of one that is no tag. */
    fun tagIds(keys: Collection<String>): List<Long> = keys.map { key ->
        TagRepository.idOf(key)?.takeIf(tags()::exists) ?: Refusal.NO_SUCH_TAG.notFound("No tag $key")
    }

    /** The universe of the value [universe]; refused of none such. */
    fun universeOf(universe: String): Long =
        FandomRepository.idOf(universe)?.takeIf(tags().sorts::universeExists)
            ?: Refusal.NO_SUCH_UNIVERSE.notFound("No universe $universe")

    private fun tags(): TagRepository = stores.types.first().tags

    /** The key of the group of the tags [group] as the API names it. */
    fun groupKey(group: String): TagGroupKey = TagGroupKey.forValue(group)
}
