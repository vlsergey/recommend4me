package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.StatementsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMark
import io.github.vlsergey.recommend4me.api.ainotes.model.CharacterMarksRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatch
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatchesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRejection
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRole
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValue
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkStatement
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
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

    private val answers = StatementAnswers(notes, works, tags, universes)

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

    /**
     * The statement deleted, and the agents' answers on the values of its field no other statement of the work names
     * taken back, the owner's left as they are.
     */
    override fun deleteWorkStatement(source: String, item: Long, id: Long): ResponseEntity<List<WorkStatement>> {
        val key = ItemKey(source, item)
        val work = works.workOf(key)
        val statement = statements.find(work, id) ?: throw NoSuchElementException("No statement $id of the work $work")
        answers.answer(key, work, listOf(MatchedStatement(id, emptyList(), emptyList(), null)), statement.reader)
        statements.delete(id)
        return ResponseEntity.ok(shown(source, work))
    }

    /**
     * The values of the statement's field found saying it and those found ruled out by it, each with why, in place of
     * those before — of the tags, tags that are —: each answered on the work in the field as the user's are, the work
     * having the first and not the others, said by the matcher ([saidBy]) — an agent's answer on it said anew, the
     * owner's never said again nor taken back. An agent's answer on a value of the field no statement of the work
     * names, this one as it is now among them, taken back.
     */
    override fun matchWorkStatement(
        source: String,
        item: Long,
        id: Long,
        statementValuesRequest: StatementValuesRequest,
    ): ResponseEntity<WorkStatement> {
        val r = statementValuesRequest
        val entry = StatementMatch(id, r.propertyValues, r.rejected, r.proposed)
        return ResponseEntity.ok(match(source, item, StatementMatchesRequest(r.matcher, listOf(entry))).single())
    }

    override fun matchWorkStatements(
        source: String,
        item: Long,
        statementMatchesRequest: StatementMatchesRequest,
    ): ResponseEntity<List<WorkStatement>> = ResponseEntity.ok(match(source, item, statementMatchesRequest))

    private fun match(source: String, item: Long, request: StatementMatchesRequest): List<WorkStatement> {
        require(request.matcher.isNotBlank()) { "Name the matcher" }
        val key = ItemKey(source, item)
        val work = works.workOf(key)
        val matches =
            request.matches.map { m ->
                val rejected = m.rejected.orEmpty().distinctBy { it.key }.map { Rejection(it.key, it.why) }
                MatchedStatement(m.id, m.propertyValues.distinct(), rejected, m.proposed)
            }
        answers.answer(key, work, matches, request.matcher)
        statements.match(matches, Instant.now())
        return named(source, statements.matched(work, matches.map { it.id }))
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

    /**
     * The statements of the work [work] as the API shows them, their values named as the fields of the [source] name
     * them: by their fields, the tags by the groups' order, then as said.
     */
    private fun shown(source: String, work: Long): List<WorkStatement> {
        val rows = statements.ofWork(work)
        val order = tags.groups().withIndex().associate { (at, group) -> group to at }
        return named(source, rows.sortedWith(compareBy({ it.facet }, { order[it.group] ?: Int.MAX_VALUE })))
    }

    /** Name all values of a field together, preserving the order of the statements. */
    private fun named(source: String, rows: List<StatementRow>): List<WorkStatement> {
        val names =
            rows.groupBy({ it.facet }, { it.values + it.rejected.map { r -> r.value } }).mapValues { (facet, values) ->
                works.names(source, facet, values.flatten().distinct())
            }
        return rows.map { r ->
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
