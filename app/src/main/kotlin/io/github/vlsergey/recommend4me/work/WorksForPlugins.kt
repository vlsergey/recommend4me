package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.correction.CharacterMarking
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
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
    private val answering: Answering,
    private val marking: CharacterMarking,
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

    override fun answer(item: ItemKey, field: String, values: Collection<String>, saidBy: String) {
        val store = storeOf(item)
        val asked = field(item.source, field)
        // Every tag there before anything is answered
        if (asked.tags) values.forEach(tags::idOf)
        val own = store.corrections.facetsOf(item.id)
        // The owner's word on a value — of a character in either field of the characters — is never said again, nor
        // taken back: of a field of one value, none answered where the owner gave it one
        val fields = setOfNotNull(asked.key, UniverseFacet.otherCharacters(asked.key))
        val owners = own.filter { it.saidBy == null && it.facet in fields }
        val held = store.schema.facet(asked.key)?.single == true && owners.any { it.facet == asked.key && it.added }
        val said = own.filter { it.facet == asked.key && it.added && it.saidBy == saidBy }.map { it.key }.toSet()
        val writing =
            if (held) emptyList() else values.distinct().filter { v -> v !in said && owners.none { it.key == v } }
        writing.forEach { answering.write(store, item.id, asked.key, it, true, saidBy = saidBy) }
        if (writing.isNotEmpty()) events.publishEvent(WorkFieldChangeEvent(store.type, item.source, item.id, asked.key))
    }

    override fun mark(item: ItemKey, character: String, tags: Collection<String>, saidBy: String): List<WorkMark> {
        val store = storeOf(item)
        val marked = marking.markByAgent(store, item.id, character, tags, saidBy)
        // The tags the work has by the marks, and what the models read of it
        events.publishEvent(WorkFieldChangeEvent(store.type, item.source, item.id, marked.facet))
        return marked.marks.map { WorkMark(TagRepository.key(it.tag), it.saidBy) }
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
