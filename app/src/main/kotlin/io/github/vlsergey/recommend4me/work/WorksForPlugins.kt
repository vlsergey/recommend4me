package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.PluginTags
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/**
 * THE WORKS AS THE PLUGINS READ AND ANSWER THEM ([PluginWorks]): of the stores of the sources, an answer written as the
 * user's are — the dictionaries keeping it, the work's models told of it.
 */
@Component
class WorksForPlugins(
    private val stores: Stores,
    private val tags: PluginTags,
    private val events: ApplicationEventPublisher,
) : PluginWorks {

    override fun workOf(item: ItemKey): Long = storeOf(item).works.of(item, Instant.now())

    override fun field(source: String, field: String): WorkField {
        val store = sourceOf(source)
        val key =
            store.schema.facet(field)?.key
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No field $field of $source", "field" to field)
        return WorkField(key, key in store.tagFacets)
    }

    override fun names(source: String, field: String, keys: Collection<String>): Map<String, String> =
        sourceOf(source).names(field, keys)

    override fun answer(item: ItemKey, field: String, values: Collection<String>) {
        val store = storeOf(item)
        val asked = field(item.source, field)
        // Every tag there before anything is answered
        if (asked.tags) values.forEach(tags::idOf)
        val now = Instant.now()
        val answered = store.corrections.facetsOf(item.id).filter { it.facet == asked.key }.map { it.key }.toSet()
        val answering = values.distinct().filter { it !in answered }
        answering.forEach { store.corrections.setFacet(item.id, asked.key, it, true, null, now) }
        if (answering.isNotEmpty())
            events.publishEvent(WorkFieldChangeEvent(store.type, item.source, item.id, asked.key))
    }

    private fun sourceOf(source: String): SourceStore =
        stores.source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")

    /** The store of the item [item]; refused of no such source or item. */
    private fun storeOf(item: ItemKey): SourceStore {
        val store = sourceOf(item.source)
        if (store.items.find(item.id) == null) Refusal.NO_SUCH_ITEM.notFound("No item ${item.id} of ${item.source}")
        return store
    }
}
