package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.work.WorkNotes
import org.jooq.DSLContext

/**
 * THE NOTES AND THE DECISIONS OF THE AI AGENTS (docs/tagging.md, section 2), in a database of their own ([db]): how the
 * tags of the dictionaries and the answers on the works came to be — the dictionaries keeping the results alone. Their
 * rows name the works, the tags and the universes by their numbers in the dictionaries, no key across the files: moved
 * here as a foreign key would have them, as the dictionaries change — the works' items ([WorkNotes]), two tags merged
 * ([tagMerged]), two universes merged ([universeMerged]).
 */
class AgentNotes(db: DSLContext) : WorkNotes {
    val statements = WorkStatementRepository(db)
    val digests = WorkDigestRepository(db)
    val facts = UniverseFactRepository(db)
    val decisions = AgentDecisionRepository(db)

    override fun merged(from: Long, into: Long) {
        statements.workMerged(from, into)
        digests.workMerged(from, into)
    }

    override fun takenOut(key: ItemKey, to: Long) {
        statements.itemTakenOut(key, to)
        digests.itemTakenOut(key, to)
    }

    override fun forgotten(key: ItemKey, work: Long, gone: Boolean) {
        statements.forgotten(key, work, gone)
        digests.forgotten(key, work, gone)
    }

    /**
     * The tag [from] of the field [facet] merged into [into]: the statements it was found saying and the facts it was
     * made of are of [into].
     */
    fun tagMerged(facet: String, from: Long, into: Long) {
        statements.valueMerged(facet, TagRepository.key(from), TagRepository.key(into))
        facts.tagMerged(from, into)
    }

    /** The universe [from] merged into [into]: its facts are of [into]. */
    fun universeMerged(from: Long, into: Long) = facts.universeMerged(from, into)
}
