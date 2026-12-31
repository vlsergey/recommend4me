package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.work.CharacterPair
import io.github.vlsergey.recommend4me.work.PluginWorks

/**
 * WHAT A STATEMENT WAS FOUND SAYING, ANSWERED ON ITS WORK (docs/tagging.md, section 2a): the values it says the work
 * has and has not, said by its matcher, and the agents' answers on the values of its field no statement of the work
 * names taken back — an agent's answer rests on a statement; the owner's answers left as they are.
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
     * The values of a field a statement is found saying ([has]) and ruling out ([hasNot]), and those the other
     * statements of the work of the field name ([named]).
     */
    private class Matched(val has: List<String>, val hasNot: List<String>, val named: List<String>)

    /**
     * Answer once for the field. Only statements outside the batch still support their previous values. The core checks
     * all the new answers together before writing any of them.
     */
    fun answer(key: ItemKey, work: Long, matches: List<MatchedStatement>, matcher: String, expected: String?) {
        require(matches.isNotEmpty()) { "No statements to match" }
        val ids = matches.mapTo(mutableSetOf()) { it.id }
        require(ids.size == matches.size) { "A statement may be matched only once in a batch" }
        val rows = statements.ofWork(work, expected).associateBy { it.id }
        if (expected != null) require(rows.keys.containsAll(ids)) { "Select statements of this work and field" }
        val facets = ids.map { rows[it]?.facet ?: throw NoSuchElementException("No statement $it of the work $work") }
        val facet = requireNotNull(facets.distinct().singleOrNull()) { "Match one field at a time" }
        val kept = rows.values.filter { it.facet == facet && it.id !in ids }
        val named = kept.flatMap { it.values + it.rejected.map { r -> r.value } }.distinct()
        val has = matches.flatMap { it.values }.distinct()
        val hasNot = matches.flatMap { it.rejected }.map { it.value }.distinct()
        if (facet == UniverseFacets.KIND) checkKind(kept, has, hasNot)
        answer(key, facet, Matched(has, hasNot, named), matcher)
    }

    /** Check the combined evidence before a single-valued answer can displace an earlier one. */
    private fun checkKind(kept: List<StatementRow>, has: List<String>, hasNot: List<String>) {
        val kinds = UniverseFacets.KIND_FACET.values!!.map { it.key }
        require(kinds.containsAll(has + hasNot)) { "Unknown universe kind" }
        val chosen = (has + kept.flatMap { it.values }).toSet()
        require(chosen.size <= 1) { "Choose one universe kind for the work" }
        val rejected = hasNot + kept.flatMap { it.rejected }.map { it.value }
        require(chosen.none { it in rejected }) { "Conflicting answers on the universe kind" }
    }

    /**
     * The [matched] answered on the [facet] of the work of the item [key], said by the [matcher]: a tag, a universe, a
     * character and a pairing by their numbers, a value that is no number of one refused.
     */
    private fun answer(key: ItemKey, facet: String, matched: Matched, matcher: String) {
        val saidBy = AiNotesAutoConfiguration.saidBy(matcher)
        val field = works.field(key.source, facet)
        val m = matched
        when {
            field.tags -> works.answerTags(key, tagIds(m.has), tagIds(m.hasNot), tagIds(m.named), saidBy)
            field.universes ->
                works.answerUniverses(key, universeIds(m.has), universeIds(m.hasNot), universeIds(m.named), saidBy)
            field.characters ->
                works.answerCharacters(
                    key,
                    field.key,
                    characterIds(m.has),
                    characterIds(m.hasNot),
                    characterIds(m.named),
                    saidBy,
                )
            field.pairings ->
                works.answerPairings(
                    key,
                    m.has.map(::pairingOf),
                    m.hasNot.map(::pairingOf),
                    m.named.map(::pairingOf),
                    saidBy,
                )
            else -> works.answer(key, facet, m.has, m.hasNot, m.named, saidBy)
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
