package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.StatementsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRole
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValue
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkStatement
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.PluginTags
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
     * The values of the statement's field found saying it, in place of those before — of the tags, tags that are —:
     * each answered on the work in the field as the user's are, unless the user answered on it already — the user's
     * word is never said again.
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
        val values = statementValuesRequest.propertyValues.distinct()
        // Answered first: a value that is not there refuses it all, nothing kept of the match
        works.answer(key, statement.facet, values)
        statements.match(id, values, statementValuesRequest.proposed, Instant.now())
        return ResponseEntity.ok(shown(source, work).first { it.id == id })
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
            rows.groupBy({ it.facet }, { it.values }).mapValues { (facet, values) ->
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
