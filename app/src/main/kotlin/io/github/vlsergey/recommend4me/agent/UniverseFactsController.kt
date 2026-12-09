package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.UniverseFactsApi
import io.github.vlsergey.recommend4me.api.model.FactTagRequest
import io.github.vlsergey.recommend4me.api.model.NewUniverseFact
import io.github.vlsergey.recommend4me.api.model.UniverseFact
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * WHAT THE AI AGENTS KNOW OF THE UNIVERSES' CANONS (docs/tagging.md, section 6): written, read, the tag made of a fact
 * bound to it, deleted.
 */
@RestController
class UniverseFactsController(private val stores: Stores, private val noting: WorkNoting) : UniverseFactsApi {
    private val facts
        get() = stores.agents.facts

    override fun listUniverseFacts(universe: String): ResponseEntity<List<UniverseFact>> =
        ResponseEntity.ok(shown(noting.universeOf(universe)))

    override fun addUniverseFacts(
        universe: String,
        newUniverseFact: List<NewUniverseFact>,
    ): ResponseEntity<List<UniverseFact>> {
        val id = noting.universeOf(universe)
        val written = newUniverseFact.map {
            NewFact(it.group.value, it.name, it.text, it.ordinal, it.whenSaid, it.source, it.quote, it.reader)
        }
        val ids = facts.add(id, written, Instant.now())
        val byId = shown(id).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun bindUniverseFact(id: Long, factTagRequest: FactTagRequest): ResponseEntity<UniverseFact> {
        val universe = universeOfFact(id)
        facts.bind(id, factTagRequest.tag?.let { noting.tagIds(listOf(it)).single() })
        return ResponseEntity.ok(shown(universe).first { it.id == id })
    }

    override fun deleteUniverseFact(id: Long): ResponseEntity<List<UniverseFact>> {
        val universe = universeOfFact(id)
        facts.delete(id)
        return ResponseEntity.ok(shown(universe))
    }

    private fun universeOfFact(id: Long): Long =
        facts.universeOf(id) ?: Refusal.NO_SUCH_NOTE.notFound("No fact $id of any universe")

    /** The facts of the universe [universe] as the API shows them: by the groups' order, then in the canon's. */
    private fun shown(universe: Long): List<UniverseFact> {
        val rows = facts.ofUniverse(universe)
        val order = noting.groupOrder()
        val refs = noting.tagRefs(rows.mapNotNull { it.tag }.distinct())
        return rows
            .sortedBy { order[it.group] ?: Int.MAX_VALUE }
            .map { r ->
                UniverseFact(
                    id = r.id,
                    universe = FandomRepository.value(r.universe),
                    group = noting.groupKey(r.group),
                    name = r.name,
                    reader = r.reader,
                    saidAt = r.saidAt.atOffset(ZoneOffset.UTC),
                    text = r.text,
                    ordinal = r.ordinal,
                    whenSaid = r.whenSaid,
                    source = r.source,
                    quote = r.quote,
                    tag = r.tag?.let(refs::get),
                )
            }
    }
}
