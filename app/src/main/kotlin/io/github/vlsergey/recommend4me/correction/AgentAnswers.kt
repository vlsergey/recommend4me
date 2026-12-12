package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/**
 * THE ANSWERS AN AGENT GIVES ON A FIELD OF A WORK (docs/tagging.md, section 2a): the values it says the work has and
 * has not, each written as it is not said already, the owner's word left as it is, the work's models told of it.
 */
@Component
class AgentAnswers(private val answering: Answering, private val events: ApplicationEventPublisher) {

    /**
     * What an agent says of the values of a field of a work: it has the values [has], it has not the values [hasNot],
     * and its plugin's grounds of its answers on the work name the values [named] besides — the answers of the plugin's
     * agents on the others are said no more.
     */
    class Said(val has: List<ValueKey>, val hasNot: List<ValueKey>, val named: List<ValueKey>)

    /**
     * The [answers] on the [facet] of the work of the item [item], said by [saidBy]: each had or not written by [write]
     * as it is not said already, an answer of an agent of the plugin of [saidBy] on a value its grounds name no more
     * taken back; the owner's word left as it is.
     */
    fun answer(
        store: SourceStore,
        item: ItemKey,
        facet: String,
        answers: Said,
        saidBy: String,
        write: (ValueKey, Boolean) -> Unit,
    ) {
        val written = written(store, item, facet, answers.has, answers.hasNot, saidBy, write)
        val back = takenBack(store, item, facet, answers, saidBy)
        if (written || back) events.publishEvent(WorkFieldChangeEvent(store.type, item.source, listOf(item.id), facet))
    }

    /**
     * The answers on the [facet] of the work of the item [item] of the agents of the plugin of [saidBy] — "<plugin>/…"
     * — on values none of [Said.has], [Said.hasNot] and [Said.named] taken back; the owner's and another plugin's left
     * as they are: whether any was.
     */
    private fun takenBack(store: SourceStore, item: ItemKey, facet: String, answers: Said, saidBy: String): Boolean {
        val named = (answers.has + answers.hasNot + answers.named).toSet()
        val plugin = saidBy.substringBefore('/') + "/"
        val agents =
            store.corrections.facetsOf(item.id).filter {
                it.facet == facet && it.saidBy?.startsWith(plugin) == true && it.key !in named
            }
        val normative = store.kinds.of(facet) != ValueKind.WORD
        agents.forEach { answering.unsetMarked(store, item.id, facet, it.key.text, it.key.takeIf { normative }) }
        return agents.isNotEmpty()
    }

    /**
     * The answers of the agent [saidBy] on the [facet] of the works of many items of the [store], each the value [has]
     * of its item — the work's language its texts tell ([io.github.vlsergey.recommend4me.language.WorkLanguages]) —,
     * each written by [write] as [answer] writes one; the work's models told of them all at once.
     */
    fun answerEach(
        store: SourceStore,
        facet: String,
        has: Map<Long, ValueKey>,
        saidBy: String,
        write: (Long, ValueKey) -> Unit,
    ) {
        val answered = has.filter { (id, value) ->
            val item = ItemKey(store.id, id)
            written(store, item, facet, listOf(value), emptyList(), saidBy) { v, _ -> write(id, v) }
        }
        if (answered.isNotEmpty())
            events.publishEvent(WorkFieldChangeEvent(store.type, store.id, answered.keys.toList(), facet))
    }

    /** The answers of [answer] written, the work's models told nothing yet: whether any was. */
    private fun written(
        store: SourceStore,
        item: ItemKey,
        facet: String,
        has: Collection<ValueKey>,
        hasNot: Collection<ValueKey>,
        saidBy: String,
        write: (ValueKey, Boolean) -> Unit,
    ): Boolean {
        val both = has.toSet() intersect hasNot.toSet()
        require(both.isEmpty()) { "The work of $item is said to have and not to have $both of $facet at once" }
        val own = store.corrections.facetsOf(item.id)
        // The owner's word on a value — of a character in either field of the characters, a mark of the owner's on it
        // among them — is never said again, nor taken back: of a field of one value, none answered where the owner
        // gave it one
        val fields = setOfNotNull(facet, UniverseFacet.otherCharacters(facet))
        val owners =
            own.filter { it.saidBy == null && it.facet in fields }.map { it.key.text }.toSet() +
                store.corrections.marks.of(item.id).filter { it.saidBy == null }.map { it.character.toString() }
        val held =
            store.schema.facet(facet)?.single == true && own.any { it.saidBy == null && it.facet == facet && it.added }
        // What the agent said already, as it says it now, is not said again
        val said = own.filter { it.facet == facet && it.saidBy == saidBy }.associate { it.key to it.added }
        val answers = has.distinct().associateWith { true } + hasNot.distinct().associateWith { false }
        val writing =
            if (held) emptyMap() else answers.filter { (value, added) -> said[value] != added && value.text !in owners }
        refuseAboveHeld(store, item.id, facet, own, writing)
        writing.forEach { (value, added) -> write(value, added) }
        return writing.isNotEmpty()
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
        writing: Map<ValueKey, Boolean>,
    ) {
        // Of a facet of tags alone: a value of another kind is under no tag
        val rejected = writing.filterValues { !it }.keys.mapNotNull { it.tag }
        val hierarchy = store.hierarchies()[facet]?.takeIf { rejected.isNotEmpty() } ?: return
        val after =
            own.filter { it.facet == facet }.mapNotNull { c -> c.key.tag?.let { it to c.added } }.toMap() +
                writing.mapNotNull { (key, added) -> key.tag?.let { it to added } }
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
}
