package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.AgentAnswers
import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.correction.CharacterMarking
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.correction.refuseNormativeField
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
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

    override fun workOf(item: ItemKey): Long = stores.storeOf(item).works.of(item, Instant.now())

    override fun completion(item: ItemKey, field: String): FieldCompletion? =
        stores.storeOf(item).corrections.completion(item.id, field)

    override fun field(source: String, field: String): WorkField {
        val store = stores.sourceStore(source)
        val key =
            store.schema.facet(field)?.key
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No field $field of $source", "field" to field)
        val kind = store.kinds.of(key)
        return WorkField(
            key,
            kind == ValueKind.TAG,
            kind == ValueKind.UNIVERSE,
            kind == ValueKind.CHARACTER,
            kind == ValueKind.PAIRING,
        )
    }

    override fun names(source: String, field: String, keys: Collection<String>): Map<String, String> =
        stores.sourceStore(source).names(field, keys)

    override fun answer(
        item: ItemKey,
        field: String,
        has: Collection<String>,
        hasNot: Collection<String>,
        named: Collection<String>,
        saidBy: String,
    ) {
        val store = stores.storeOf(item)
        val asked = field(item.source, field)
        refuseNormativeField(store, asked.key)
        val answers = AgentAnswers.Said(has.map(ValueKey::Word), hasNot.map(ValueKey::Word), named.map(ValueKey::Word))
        agents.answer(store, item, asked.key, answers, saidBy) { value, added ->
            answering.write(store, item.id, asked.key, value.text, added, saidBy = saidBy)
        }
    }

    override fun answerTags(item: ItemKey, has: LongArray, hasNot: LongArray, named: LongArray, saidBy: String) {
        val store = stores.storeOf(item)
        val facet =
            store.tagFacets.firstOrNull()
                ?: throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No tags of ${item.source}", "field" to "tags")
        val answers = AgentAnswers.Said(has.map(ValueKey::Tag), hasNot.map(ValueKey::Tag), named.map(ValueKey::Tag))
        answerNormative(store, item, facet, answers, saidBy)
    }

    override fun answerUniverses(
        item: ItemKey,
        has: LongArray,
        hasNot: LongArray,
        named: LongArray,
        saidBy: String,
    ) {
        val store = stores.storeOf(item)
        val facet = UniverseFacet.KEY
        if (store.kinds.of(facet) != ValueKind.UNIVERSE)
            throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No universes of ${item.source}", "field" to facet)
        val answers =
            AgentAnswers.Said(
                has.map(ValueKey::Universe),
                hasNot.map(ValueKey::Universe),
                named.map(ValueKey::Universe),
            )
        answerNormative(store, item, facet, answers, saidBy)
    }

    override fun answerCharacters(
        item: ItemKey,
        field: String,
        has: LongArray,
        hasNot: LongArray,
        named: LongArray,
        saidBy: String,
    ) {
        val store = stores.storeOf(item)
        if (store.kinds.of(field) != ValueKind.CHARACTER)
            throw Refusal.NO_FIELD.refuse(
                HttpStatus.NOT_FOUND,
                "No characters $field of ${item.source}",
                "field" to field,
            )
        val answers =
            AgentAnswers.Said(
                has.map(ValueKey::Character),
                hasNot.map(ValueKey::Character),
                named.map(ValueKey::Character),
            )
        answerNormative(store, item, field, answers, saidBy)
    }

    override fun answerPairings(
        item: ItemKey,
        has: Collection<CharacterPair>,
        hasNot: Collection<CharacterPair>,
        named: Collection<CharacterPair>,
        saidBy: String,
    ) {
        val store = stores.storeOf(item)
        val facet = UniverseFacets.PAIRINGS
        if (store.kinds.of(facet) != ValueKind.PAIRING)
            throw Refusal.NO_FIELD.refuse(HttpStatus.NOT_FOUND, "No pairings of ${item.source}", "field" to facet)
        fun pairs(of: Collection<CharacterPair>) = of.map { ValueKey.Pairing(it.a, it.b) }
        answerNormative(store, item, facet, AgentAnswers.Said(pairs(has), pairs(hasNot), pairs(named)), saidBy)
    }

    /**
     * The answers on the normative values — tags, universes, characters, pairings, by their numbers — of the [facet] of
     * the work of the item [item]: the [answers] said by [saidBy]; every value had or not there before anything is
     * answered.
     */
    private fun answerNormative(
        store: SourceStore,
        item: ItemKey,
        facet: String,
        answers: AgentAnswers.Said,
        saidBy: String,
    ) {
        (answers.has + answers.hasNot).forEach { answering.refuseNoValue(store, it) }
        agents.answer(store, item, facet, answers, saidBy) { value, added ->
            answering.writeNormative(store, item.id, facet, value, added, saidBy)
        }
    }

    override fun mark(item: ItemKey, character: Long, tags: Collection<String>, saidBy: String): List<WorkMark> {
        val store = stores.storeOf(item)
        val marked = marking.markByAgent(store, item.id, character, tags, saidBy)
        // The tags the work has by the marks, and what the models read of it
        events.publishEvent(WorkFieldChangeEvent(store.type, item.source, listOf(item.id), marked.facet))
        return marked.marks.map { WorkMark(TagRepository.key(it.tag), it.saidBy) }
    }
}

/** The store of the item [item]; refused of no such source or item. */
private fun Stores.storeOf(item: ItemKey): SourceStore {
    val store = sourceStore(item.source)
    if (store.items.find(item.id) == null) Refusal.NO_SUCH_ITEM.notFound("No item ${item.id} of ${item.source}")
    return store
}

/** The store of the [source]; refused of no such source. */
private fun Stores.sourceStore(source: String): SourceStore =
    source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
