package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.AgentAnswers
import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.correction.CharacterMarking
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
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
    private val events: ApplicationEventPublisher,
    private val answering: Answering,
    private val agents: AgentAnswers,
    private val marking: CharacterMarking,
) : PluginWorks {

    override fun workOf(item: ItemKey): Long = storeOf(item).works.of(item, Instant.now())

    override fun field(source: String, field: String): WorkField {
        val store = sourceOf(source)
        val key =
            store.schema.facet(field)?.key
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No field $field of $source", "field" to field)
        val kind = store.kinds.of(key)
        return WorkField(key, kind == ValueKind.TAG, kind == ValueKind.UNIVERSE)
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
        if (asked.universes)
            throw Refusal.UNIVERSE_FIELD.refuse(
                HttpStatus.BAD_REQUEST,
                "The universes of ${item.source} are answered by numbers",
            )
        agents.answer(store, item, asked.key, has.map(ValueKey::Word), hasNot.map(ValueKey::Word), saidBy) {
            value,
            added ->
            answering.write(store, item.id, asked.key, value.text, added, saidBy = saidBy)
        }
    }

    override fun answerTags(item: ItemKey, has: LongArray, hasNot: LongArray, saidBy: String) {
        val store = storeOf(item)
        val facet =
            store.tagFacets.firstOrNull()
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No tags of ${item.source}", "field" to "tags")
        answerNormative(store, item, facet, has.map(ValueKey::Tag), hasNot.map(ValueKey::Tag), saidBy)
    }

    override fun answerUniverses(item: ItemKey, has: LongArray, hasNot: LongArray, saidBy: String) {
        val store = storeOf(item)
        val facet = UniverseFacet.KEY
        if (store.kinds.of(facet) != ValueKind.UNIVERSE)
            throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No universes of ${item.source}", "field" to facet)
        answerNormative(store, item, facet, has.map(ValueKey::Universe), hasNot.map(ValueKey::Universe), saidBy)
    }

    /**
     * The answers on the normative values — tags, universes, by their numbers — of the [facet] of the work of the item
     * [item]: the work has the values [has] and has not the values [hasNot], said by [saidBy]; every value there before
     * anything is answered.
     */
    private fun answerNormative(
        store: SourceStore,
        item: ItemKey,
        facet: String,
        has: List<ValueKey>,
        hasNot: List<ValueKey>,
        saidBy: String,
    ) {
        (has + hasNot).forEach { answering.refuseNoValue(store, it) }
        agents.answer(store, item, facet, has, hasNot, saidBy) { value, added ->
            answering.writeNormative(store, item.id, facet, value, added, saidBy)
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
