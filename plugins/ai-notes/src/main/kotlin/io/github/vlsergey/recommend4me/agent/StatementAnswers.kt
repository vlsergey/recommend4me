package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import io.github.vlsergey.recommend4me.work.CharacterPair
import io.github.vlsergey.recommend4me.work.PluginWorks

/**
 * WHAT A STATEMENT WAS FOUND SAYING, ANSWERED ON ITS WORK (docs/tagging.md, section 2a): the values it says the work
 * has and has not, said by its matcher, and the agents' answers on those it says no more — which no other statement of
 * the work names — taken back; the owner's answers left as they are.
 */
class StatementAnswers(
    private val notes: AgentNotes,
    private val works: PluginWorks,
    private val tags: PluginTags,
    private val universes: PluginUniverses,
) {
    private val statements
        get() = notes.statements

    /**
     * The values of a field a statement is found saying ([has]) and ruling out ([hasNot]), and those it says no more.
     */
    class Matched(val has: List<String>, val hasNot: List<String>, val takenBack: List<String>)

    /**
     * The values the [statement] of the [work] was found saying or ruling out and is no more — not among [kept] — which
     * no other statement of the work of its field names.
     */
    fun droppedOf(work: Long, statement: StatementRow, kept: List<String>): List<String> {
        val before = statement.values + statement.rejected.map { it.value }
        val named =
            statements
                .ofWork(work)
                .filter { it.id != statement.id && it.facet == statement.facet }
                .flatMap { it.values + it.rejected.map { r -> r.value } }
                .toSet()
        return before.filter { it !in kept && it !in named }.distinct()
    }

    /**
     * The [matched] answered on the [facet] of the work of the item [key], said by the [matcher]: a tag, a universe, a
     * character and a pairing by their numbers, a value that is no number of one refused.
     */
    fun answer(key: ItemKey, facet: String, matched: Matched, matcher: String) {
        val saidBy = AiNotesAutoConfiguration.saidBy(matcher)
        val field = works.field(key.source, facet)
        val m = matched
        when {
            field.tags -> works.answerTags(key, tagIds(m.has), tagIds(m.hasNot), tagIds(m.takenBack), saidBy)
            field.universes ->
                works.answerUniverses(key, universeIds(m.has), universeIds(m.hasNot), universeIds(m.takenBack), saidBy)
            field.characters ->
                works.answerCharacters(
                    key,
                    field.key,
                    characterIds(m.has),
                    characterIds(m.hasNot),
                    characterIds(m.takenBack),
                    saidBy,
                )
            field.pairings ->
                works.answerPairings(
                    key,
                    m.has.map(::pairingOf),
                    m.hasNot.map(::pairingOf),
                    m.takenBack.map(::pairingOf),
                    saidBy,
                )
            else -> works.answer(key, facet, m.has, m.hasNot, m.takenBack, saidBy)
        }
    }

    private fun tagIds(values: List<String>): LongArray = values.map(tags::idOf).toLongArray()

    private fun universeIds(values: List<String>): LongArray = values.map(universes::idOf).toLongArray()

    private fun characterIds(values: List<String>): LongArray = values.map(::characterOf).toLongArray()

    /** The character a value of a field of the characters names: the number of its normalized character. */
    private fun characterOf(value: String): Long =
        requireNotNull(value.toLongOrNull()) { "'$value' is no number of a character" }

    /** The pairing a value of the field of the pairings names: "<character>|<character>", by their numbers. */
    private fun pairingOf(value: String): CharacterPair {
        val two = value.split('|').map(::characterOf)
        require(two.size == 2) { "'$value' is no pairing of two characters" }
        return CharacterPair(two[0], two[1])
    }
}
