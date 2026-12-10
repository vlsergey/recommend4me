package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.StatementsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMark
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMarksRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRejection
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRole
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValue
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkStatement
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import io.github.vlsergey.recommend4me.work.CharacterPair
import io.github.vlsergey.recommend4me.work.PluginWorks
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity

/**
 * WHAT THE AI READERS SAID THE WORKS HAVE (docs/tagging.md, sections 2 and 5): written, read, matched to the values of
 * their fields, and the values matched answered on the work as the user's are — the dictionaries keep the answer, the
 * plugin's database how it came.
 */
class StatementsController(
    private val notes: AgentNotes,
    private val works: PluginWorks,
    private val tags: PluginTags,
    private val universes: PluginUniverses,
) : StatementsApi {
    private val statements
        get() = notes.statements

    override fun listWorkStatements(source: String, item: Long): ResponseEntity<List<WorkStatement>> =
        ResponseEntity.ok(shown(source, works.workOf(ItemKey(source, item))))

    override fun addWorkStatements(
        source: String,
        item: Long,
        newWorkStatement: List<NewWorkStatement>,
    ): ResponseEntity<List<WorkStatement>> {
        val key = ItemKey(source, item)
        val work = works.workOf(key)
        val groups = tags.groups()
        val written = newWorkStatement.map {
            val field = works.field(source, it.facet)
            // The group of a statement of the tags alone, one of the groups
            val group = it.group?.takeIf { _ -> field.tags }
            require(group == null || group in groups) { "No group of the tags $group" }
            NewStatement(field.key, group, it.role?.value, it.text, it.quote, it.part, it.place, it.url, it.reader)
        }
        val ids = statements.add(work, key, written, Instant.now())
        val byId = shown(source, work).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun deleteWorkStatement(source: String, item: Long, id: Long): ResponseEntity<List<WorkStatement>> {
        val work = works.workOf(ItemKey(source, item))
        statements.find(work, id) ?: throw NoSuchElementException("No statement $id of the work $work")
        statements.delete(id)
        return ResponseEntity.ok(shown(source, work))
    }

    /**
     * The values of the statement's field found saying it and those found ruled out by it, each with why, in place of
     * those before — of the tags, tags that are —: each answered on the work in the field as the user's are, the work
     * having the first and not the others, said by the matcher ([saidBy]) — an agent's answer on it said anew, the
     * owner's never said again nor taken back.
     */
    override fun matchWorkStatement(
        source: String,
        item: Long,
        id: Long,
        statementValuesRequest: StatementValuesRequest,
    ): ResponseEntity<WorkStatement> {
        val key = ItemKey(source, item)
        val work = works.workOf(key)
        val statement = statements.find(work, id) ?: throw NoSuchElementException("No statement $id of the work $work")
        val r = statementValuesRequest
        val values = r.propertyValues.distinct()
        val rejected = r.rejected.orEmpty().map { Rejection(it.key, it.why) }
        // Answered first: a value that is not there, or one said and ruled out at once, refuses it all, nothing kept.
        // A tag, a universe, a character and a pairing by their numbers, a value that is no number of one refused
        val saidBy = AiNotesAutoConfiguration.saidBy(r.matcher)
        val field = works.field(source, statement.facet)
        when {
            field.tags ->
                works.answerTags(
                    key,
                    values.map(tags::idOf).toLongArray(),
                    rejected.map { tags.idOf(it.value) }.toLongArray(),
                    saidBy,
                )
            field.universes ->
                works.answerUniverses(
                    key,
                    values.map(universes::idOf).toLongArray(),
                    rejected.map { universes.idOf(it.value) }.toLongArray(),
                    saidBy,
                )
            field.characters ->
                works.answerCharacters(
                    key,
                    field.key,
                    values.map(::characterOf).toLongArray(),
                    rejected.map { characterOf(it.value) }.toLongArray(),
                    saidBy,
                )
            field.pairings ->
                works.answerPairings(key, values.map(::pairingOf), rejected.map { pairingOf(it.value) }, saidBy)
            else -> works.answer(key, statement.facet, values, rejected.map { it.value }, saidBy)
        }
        statements.match(id, values, rejected, r.proposed, Instant.now())
        return ResponseEntity.ok(shown(source, work).first { it.id == id })
    }

    /**
     * The marks the agents set on the character made those asked, said by the matcher ([saidBy]): the owner's left as
     * they are; the character's marks after, every one's, by the names of their tags.
     */
    override fun markWorkCharacter(
        source: String,
        item: Long,
        characterMarksRequest: CharacterMarksRequest,
    ): ResponseEntity<List<CharacterMark>> {
        val r = characterMarksRequest
        val marks = works.mark(ItemKey(source, item), r.character, r.tags, AiNotesAutoConfiguration.saidBy(r.matcher))
        val names = tags.names(marks.map { tags.idOf(it.tag) })
        return ResponseEntity.ok(marks.map { CharacterMark(it.tag, names[tags.idOf(it.tag)] ?: it.tag, it.saidBy) })
    }

    /** The character a value of a field of the characters names: the number of its normalized character. */
    private fun characterOf(value: String): Long =
        requireNotNull(value.toLongOrNull()) { "'$value' is no number of a character" }

    /** The pairing a value of the field of the pairings names: "<character>|<character>", by their numbers. */
    private fun pairingOf(value: String): CharacterPair {
        val two = value.split('|').map(::characterOf)
        require(two.size == 2) { "'$value' is no pairing of two characters" }
        return CharacterPair(two[0], two[1])
    }

    /**
     * The statements of the work [work] as the API shows them, their values named as the fields of the [source] name
     * them: by their fields, the tags by the groups' order, then as said.
     */
    private fun shown(source: String, work: Long): List<WorkStatement> {
        val rows = statements.ofWork(work)
        val order = tags.groups().withIndex().associate { (at, group) -> group to at }
        // The values named as their fields name them, a field's at once
        val names =
            rows.groupBy({ it.facet }, { it.values + it.rejected.map { r -> r.value } }).mapValues { (facet, values) ->
                works.names(source, facet, values.flatten().distinct())
            }
        return rows.sortedWith(compareBy({ it.facet }, { order[it.group] ?: Int.MAX_VALUE })).map { r ->
            WorkStatement(
                id = r.id,
                facet = r.facet,
                group = r.group,
                role = r.role?.let(StatementRole::forValue),
                text = r.text,
                reader = r.reader,
                saidAt = r.saidAt.atOffset(ZoneOffset.UTC),
                propertyValues = r.values.map { StatementValue(it, names[r.facet]?.get(it) ?: it) },
                rejected =
                    r.rejected.map { StatementRejection(it.value, names[r.facet]?.get(it.value) ?: it.value, it.why) },
                quote = r.quote,
                source = r.item?.source,
                item = r.item?.id,
                part = r.part,
                place = r.place,
                url = r.url,
                proposed = r.proposed,
            )
        }
    }
}
