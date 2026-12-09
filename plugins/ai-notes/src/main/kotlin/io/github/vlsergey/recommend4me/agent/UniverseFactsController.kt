package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.UniverseFactsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.FactTag
import io.github.vlsergey.recommend4me.api.ainotes.model.FactTagRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.NewUniverseFact
import io.github.vlsergey.recommend4me.api.ainotes.model.UniverseFact
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity

/**
 * WHAT THE AI AGENTS KNOW OF THE UNIVERSES' CANONS (docs/tagging.md, section 6): written, read, the tag made of a fact
 * bound to it, deleted.
 */
class UniverseFactsController(
    private val notes: AgentNotes,
    private val tags: PluginTags,
    private val universes: PluginUniverses,
) : UniverseFactsApi {
    private val facts
        get() = notes.facts

    override fun listUniverseFacts(universe: String): ResponseEntity<List<UniverseFact>> =
        ResponseEntity.ok(shown(universes.idOf(universe)))

    override fun addUniverseFacts(
        universe: String,
        newUniverseFact: List<NewUniverseFact>,
    ): ResponseEntity<List<UniverseFact>> {
        val id = universes.idOf(universe)
        val groups = tags.groups()
        val written = newUniverseFact.map {
            require(it.group in groups) { "No group of the tags ${it.group}" }
            NewFact(it.group, it.name, it.text, it.ordinal, it.whenSaid, it.source, it.quote, it.reader)
        }
        val ids = facts.add(id, written, Instant.now())
        val byId = shown(id).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun bindUniverseFact(id: Long, factTagRequest: FactTagRequest): ResponseEntity<UniverseFact> {
        val universe = universeOfFact(id)
        facts.bind(id, factTagRequest.tag?.let(tags::idOf))
        return ResponseEntity.ok(shown(universe).first { it.id == id })
    }

    override fun deleteUniverseFact(id: Long): ResponseEntity<List<UniverseFact>> {
        val universe = universeOfFact(id)
        facts.delete(id)
        return ResponseEntity.ok(shown(universe))
    }

    private fun universeOfFact(id: Long): Long =
        facts.universeOf(id) ?: throw NoSuchElementException("No fact $id of any universe")

    /** The facts of the universe [universe] as the API shows them: by the groups' order, then in the canon's. */
    private fun shown(universe: Long): List<UniverseFact> {
        val rows = facts.ofUniverse(universe)
        val order = tags.groups().withIndex().associate { (at, group) -> group to at }
        val names = tags.names(rows.mapNotNull { it.tag }.distinct())
        return rows
            .sortedBy { order[it.group] ?: Int.MAX_VALUE }
            .map { r ->
                UniverseFact(
                    id = r.id,
                    universe = universes.value(r.universe),
                    group = r.group,
                    name = r.name,
                    reader = r.reader,
                    saidAt = r.saidAt.atOffset(ZoneOffset.UTC),
                    text = r.text,
                    ordinal = r.ordinal,
                    whenSaid = r.whenSaid,
                    source = r.source,
                    quote = r.quote,
                    tag = r.tag?.let { FactTag(tags.key(it), names.getValue(it)) },
                )
            }
    }
}
