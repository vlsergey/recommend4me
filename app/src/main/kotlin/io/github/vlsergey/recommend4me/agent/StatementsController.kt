package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.StatementsApi
import io.github.vlsergey.recommend4me.api.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.model.StatementRole
import io.github.vlsergey.recommend4me.api.model.StatementValue
import io.github.vlsergey.recommend4me.api.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.model.WorkStatement
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * WHAT THE AI READERS SAID THE WORKS HAVE (docs/tagging.md, sections 2 and 5): written, read, matched to the tags, and
 * the tags matched answered on the work as the user's are — the dictionaries keep the answer, the agents' database how
 * it came.
 */
@RestController
class StatementsController(
    private val stores: Stores,
    private val noting: WorkNoting,
    private val events: ApplicationEventPublisher,
) : StatementsApi {
    private val statements
        get() = stores.agents.statements

    override fun listWorkStatements(source: String, item: Long): ResponseEntity<List<WorkStatement>> =
        ResponseEntity.ok(noting.workOf(source, item).let { shown(it.work, it.store) })

    override fun addWorkStatements(
        source: String,
        item: Long,
        newWorkStatement: List<NewWorkStatement>,
    ): ResponseEntity<List<WorkStatement>> {
        val w = noting.workOf(source, item)
        val written = newWorkStatement.map {
            facetOf(w, it.facet)
            // The group of a statement of the tags alone
            val group = it.group?.value?.takeIf { _ -> it.facet in w.store.tagFacets }
            NewStatement(it.facet, group, it.role?.value, it.text, it.quote, it.part, it.place, it.url, it.reader)
        }
        val ids = statements.add(w.work, w.item, written, Instant.now())
        val byId = shown(w.work, w.store).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun deleteWorkStatement(source: String, item: Long, id: Long): ResponseEntity<List<WorkStatement>> {
        val w = noting.workOf(source, item)
        statements.find(w.work, id) ?: Refusal.NO_SUCH_NOTE.notFound("No statement $id of the work ${w.work}")
        statements.delete(id)
        return ResponseEntity.ok(shown(w.work, w.store))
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
        val w = noting.workOf(source, item)
        val statement =
            statements.find(w.work, id) ?: Refusal.NO_SUCH_NOTE.notFound("No statement $id of the work ${w.work}")
        val facet = facetOf(w, statement.facet)
        val values = statementValuesRequest.propertyValues.distinct()
        if (facet in w.store.tagFacets) noting.tagIds(values)
        val now = Instant.now()
        statements.match(id, values, statementValuesRequest.proposed, now)
        val answered = w.store.corrections.facetsOf(item).filter { it.facet == facet }.map { it.key }.toSet()
        val answering = values.filter { it !in answered }
        answering.forEach { w.store.corrections.setFacet(item, facet, it, true, null, now) }
        if (answering.isNotEmpty()) events.publishEvent(WorkFieldChangeEvent(w.store.type, source, item, facet))
        return ResponseEntity.ok(shown(w.work, w.store).first { it.id == id })
    }

    /** The field [facet] of the work's source; refused of one it has not. */
    private fun facetOf(w: NotedWork, facet: String): String =
        w.store.schema.facet(facet)?.key
            ?: throw Refusal.NO_FIELD.refuse(
                HttpStatus.NOT_FOUND,
                "No field $facet of ${w.item.source}",
                "field" to facet,
            )

    /**
     * The statements of the work [work] as the API shows them, their values named as the [store] names them: by their
     * fields, the tags by the groups' order, then as said.
     */
    private fun shown(work: Long, store: SourceStore): List<WorkStatement> {
        val rows = statements.ofWork(work)
        val order = noting.groupOrder()
        // The values named as their fields name them, a field's at once
        val names =
            rows.groupBy({ it.facet }, { it.values }).mapValues { (facet, values) ->
                store.names(facet, values.flatten().distinct())
            }
        return rows.sortedWith(compareBy({ it.facet }, { order[it.group] ?: Int.MAX_VALUE })).map { r ->
            WorkStatement(
                id = r.id,
                facet = r.facet,
                group = r.group?.let(noting::groupKey),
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
