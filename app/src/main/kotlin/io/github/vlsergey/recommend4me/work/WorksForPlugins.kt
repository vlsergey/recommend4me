package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.correction.CharacterMarking
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey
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
    private val universes: PluginUniverses,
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

    override fun answer(
        item: ItemKey,
        field: String,
        has: Collection<String>,
        hasNot: Collection<String>,
        saidBy: String,
    ) {
        val store = storeOf(item)
        val asked = field(item.source, field)
        if (asked.tags)
            throw Refusal.TAG_FIELD.refuse(HttpStatus.BAD_REQUEST, "The tags of ${item.source} are answered by numbers")
        // Every universe there before anything is answered
        if (asked.key == UniverseFacet.KEY) (has + hasNot).forEach(universes::idOf)
        answerValues(store, item, asked.key, has, hasNot, saidBy) { value, added ->
            answering.write(store, item.id, asked.key, value, added, saidBy = saidBy)
        }
    }

    override fun answerTags(item: ItemKey, has: LongArray, hasNot: LongArray, saidBy: String) {
        val store = storeOf(item)
        val facet =
            store.tagFacets.firstOrNull()
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No tags of ${item.source}", "field" to "tags")
        // Every tag there before anything is answered
        (has + hasNot).forEach { answering.refuseNoTag(store, it) }
        val byKey = (has + hasNot).associateBy(TagRepository::key)
        answerValues(store, item, facet, has.map(TagRepository::key), hasNot.map(TagRepository::key), saidBy) {
            key,
            added ->
            answering.writeTag(store, item.id, facet, byKey.getValue(key), added, saidBy)
        }
    }

    /**
     * The answers [has] and [hasNot] on the [facet] of the work of the item [item], said by [saidBy], each written by
     * [write] as it is not said already, the owner's word left as it is.
     */
    private fun answerValues(
        store: SourceStore,
        item: ItemKey,
        facet: String,
        has: Collection<String>,
        hasNot: Collection<String>,
        saidBy: String,
        write: (String, Boolean) -> Unit,
    ) {
        val both = has.toSet() intersect hasNot.toSet()
        require(both.isEmpty()) { "The work of $item is said to have and not to have $both of $facet at once" }
        val own = store.corrections.facetsOf(item.id)
        // The owner's word on a value — of a character in either field of the characters, a mark of the owner's on it
        // among them — is never said again, nor taken back: of a field of one value, none answered where the owner
        // gave it one
        val fields = setOfNotNull(facet, UniverseFacet.otherCharacters(facet))
        val owners =
            own.filter { it.saidBy == null && it.facet in fields }.map { it.key.text }.toSet() +
                store.corrections.marks.of(item.id).filter { it.saidBy == null }.map { it.character }
        val held =
            store.schema.facet(facet)?.single == true && own.any { it.saidBy == null && it.facet == facet && it.added }
        // What the agent said already, as it says it now, is not said again
        val said = own.filter { it.facet == facet && it.saidBy == saidBy }.associate { it.key.text to it.added }
        val answers = has.distinct().associateWith { true } + hasNot.distinct().associateWith { false }
        val writing =
            if (held) emptyMap() else answers.filter { (value, added) -> said[value] != added && value !in owners }
        refuseAboveHeld(store, item.id, facet, own, writing)
        writing.forEach { (value, added) -> write(value, added) }
        if (writing.isNotEmpty()) events.publishEvent(WorkFieldChangeEvent(store.type, item.source, item.id, facet))
    }

    /**
     * Refused, nothing written, when a tag of the [facet] said not the work's is above one the work has by an answer
     * once the [writing] are written over the work's answers [own] — the owner's or an agent's: it would have that tag
     * by this one and not have it at once, as the owner's ✕ is refused so (`tagImplied`).
     */
    private fun refuseAboveHeld(
        store: SourceStore,
        item: Long,
        facet: String,
        own: List<FacetCorrection>,
        writing: Map<String, Boolean>,
    ) {
        // Of a facet of tags alone: a value of another kind is under no tag
        val rejected = writing.filterValues { !it }.keys.mapNotNull(TagRepository::idOf)
        val hierarchy = store.hierarchies()[facet]?.takeIf { rejected.isNotEmpty() } ?: return
        val after =
            own.filter { it.facet == facet }.mapNotNull { c -> c.key.tag?.let { it to c.added } }.toMap() +
                writing.mapNotNull { (key, added) -> TagRepository.idOf(key)?.let { it to added } }
        rejected.forEach { key ->
            hierarchy
                .descendants(key)
                .firstOrNull { after[it] == true }
                ?.let { held ->
                    throw Refusal.TAG_IMPLIED.refuse(
                        HttpStatus.CONFLICT,
                        "$key is above $held, which the work of $item has by an answer",
                        "tag" to answering.shownTag(store, ValueKey.Tag(held)),
                    )
                }
        }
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
