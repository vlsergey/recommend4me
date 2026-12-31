package io.github.vlsergey.recommend4me.agent

import db.agents.V3__statement_characters_numbered
import db.agents.V4__statement_characters_parted
import db.agents.V8__decisions_by_statement
import io.github.vlsergey.recommend4me.agent.mcp.DigestTools
import io.github.vlsergey.recommend4me.agent.mcp.MatchingTools
import io.github.vlsergey.recommend4me.agent.mcp.McpController
import io.github.vlsergey.recommend4me.agent.mcp.ReadingTools
import io.github.vlsergey.recommend4me.agent.mcp.TaggingTools
import io.github.vlsergey.recommend4me.plugin.PluginDatabase
import io.github.vlsergey.recommend4me.plugin.PluginDatabases
import io.github.vlsergey.recommend4me.plugin.PluginFeature
import io.github.vlsergey.recommend4me.plugin.WorkTab
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import io.github.vlsergey.recommend4me.work.PluginWorkPages
import io.github.vlsergey.recommend4me.work.PluginWorks
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper

/**
 * THE NOTES AND THE DECISIONS OF THE AI AGENTS, a plugin (docs/tagging.md): its database of its own (`agents.mv.db`,
 * the name it has had since the notes were the application's, the owner's rows kept), its API under
 * `/api/plugins/ai-notes`, its tab of the screen of a work.
 */
@AutoConfiguration
@Import(McpController::class, TaggingTools::class, ReadingTools::class, MatchingTools::class, DigestTools::class)
class AiNotesAutoConfiguration {
    @Bean fun aiNotes(): PluginFeature = AiNotes

    @Bean
    fun aiNotesDatabase(): PluginDatabase =
        PluginDatabase(
            DATABASE,
            listOf(
                V3__statement_characters_numbered(),
                V4__statement_characters_parted(),
                V8__decisions_by_statement(),
            ),
        )

    /** The tab of the screen of a work: the statements by group, the digests, the work's decisions. */
    @Bean fun aiNotesTab(): WorkTab = WorkTab(ID, "notes", "Tab.notes")

    @Bean
    fun agentNotes(databases: PluginDatabases, tags: PluginTags): AgentNotes = AgentNotes(databases.dsl(DATABASE), tags)

    @Bean
    fun statementsController(
        notes: AgentNotes,
        works: PluginWorks,
        tags: PluginTags,
        universes: PluginUniverses,
    ): StatementsController = StatementsController(notes, works, tags, universes)

    @Bean
    fun digestsController(notes: AgentNotes, works: PluginWorks, pages: PluginWorkPages): DigestsController =
        DigestsController(notes, works, pages)

    @Bean
    fun universeFactsController(
        notes: AgentNotes,
        tags: PluginTags,
        universes: PluginUniverses,
    ): UniverseFactsController = UniverseFactsController(notes, tags, universes)

    @Bean
    fun dictionaryNotesController(
        notes: AgentNotes,
        tags: PluginTags,
        universes: PluginUniverses,
    ): DictionaryNotesController = DictionaryNotesController(notes, tags, universes)

    @Bean
    fun agentDecisionsController(
        notes: AgentNotes,
        works: PluginWorks,
        tags: PluginTags,
        json: JsonMapper,
    ): AgentDecisionsController = AgentDecisionsController(notes, works, tags, json)

    @Bean
    fun agentTagsController(tags: PluginTags, universes: PluginUniverses): AgentTagsController =
        AgentTagsController(tags, universes)

    @Bean fun agentDecisionKindParameter(): AgentDecisionKindParameter = AgentDecisionKindParameter()

    /** The plugin: its id the namespace of its words, the paths of its API, its module of the web interface. */
    private object AiNotes : PluginFeature {
        override val id = ID
    }

    internal companion object {
        /** The plugin's id: the namespace of its words, and what an answer of its agents is said by begins with. */
        const val ID = "ai-notes"

        /** Its database's name: `agents.mv.db`. */
        const val DATABASE = "agents"

        /**
         * Who an answer, a mark or a tag of the agent [matcher] is said by: the plugin and the model,
         * "ai-notes/<model>".
         */
        fun saidBy(matcher: String) = "$ID/$matcher"
    }
}
