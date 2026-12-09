package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.AgentTagsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.AgentTag
import io.github.vlsergey.recommend4me.api.ainotes.model.NewAgentTag
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import org.springframework.http.ResponseEntity

/**
 * THE NORMATIVE TAGS THE AI AGENTS MAKE (docs/tagging.md, sections 2a and 9, rule 7): made in the application's
 * dictionary with its group, its universes and the tags above it, kept there with the agent that made it — the plugin's
 * database keeps nothing of it but the decision the agent writes —, the work then answered on it by a statement.
 */
class AgentTagsController(private val tags: PluginTags, private val universes: PluginUniverses) : AgentTagsApi {

    override fun makeTag(newAgentTag: NewAgentTag): ResponseEntity<AgentTag> {
        val r = newAgentTag
        val saidBy = AiNotesAutoConfiguration.saidBy(r.matcher)
        // Every universe and every tag above there before anything is made
        val of = r.universes.orEmpty().map(universes::idOf)
        val above = r.above.orEmpty().map(tags::idOf)
        val made = tags.make(r.name, r.group, of, above, saidBy)
        return ResponseEntity.ok(AgentTag(tags.key(made), tags.names(listOf(made)).getValue(made), saidBy))
    }
}
