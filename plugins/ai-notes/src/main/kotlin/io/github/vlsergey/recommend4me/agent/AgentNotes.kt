package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.tag.TagMergeEvent
import io.github.vlsergey.recommend4me.universe.CharacterMergeEvent
import io.github.vlsergey.recommend4me.universe.UniverseMergeEvent
import io.github.vlsergey.recommend4me.universe.UniversesHeld
import io.github.vlsergey.recommend4me.work.WorkItemRemoveEvent
import io.github.vlsergey.recommend4me.work.WorkItemTakeOutEvent
import io.github.vlsergey.recommend4me.work.WorkMergeEvent
import org.jooq.DSLContext
import org.springframework.context.event.EventListener

/**
 * THE NOTES AND THE DECISIONS OF THE AI AGENTS (docs/tagging.md, section 2), in the plugin's database ([db]): how the
 * tags of the dictionaries and the answers on the works came to be — the dictionaries keeping the results alone. Their
 * rows name the works, the tags and the universes by their numbers in the dictionaries, no key across the files: moved
 * here as a foreign key would have them, as the application tells the dictionaries changed — the works' items, two tags
 * merged, two universes merged. A universe some fact or note is of is never let go of as unused ([held]).
 */
class AgentNotes(db: DSLContext, private val tags: PluginTags) : UniversesHeld {
    val works = NotedWorks(db)
    val statements = WorkStatementRepository(db)
    private val statementValues = StatementValues(db)
    val digests = WorkDigestRepository(db)
    val facts = UniverseFactRepository(db)
    val dictionary = DictionaryNoteRepository(db)
    val decisions = AgentDecisionRepository(db)

    /** The work [WorkMergeEvent.from] merged: its notes are of the one kept. */
    @EventListener
    fun workMerged(event: WorkMergeEvent) {
        statements.workMerged(event.from, event.into)
        digests.workMerged(event.from, event.into)
        decisions.copyFields(event.from, event.into)
        decisions.forgetFields(event.from)
    }

    /** An item taken out of its work: the notes of the item go with it. */
    @EventListener
    fun itemTakenOut(event: WorkItemTakeOutEvent) {
        statements.itemTakenOut(event.item, event.to)
        digests.itemTakenOut(event.item, event.to)
        decisions.copyFields(event.from, event.to)
    }

    /** An item gone from the library: its notes go with it; of its work every one when it was the work's last item. */
    @EventListener
    fun itemRemoved(event: WorkItemRemoveEvent) {
        statements.forgotten(event.item, event.work, event.workGone)
        digests.forgotten(event.item, event.work, event.workGone)
        if (event.workGone) decisions.forgetFields(event.work)
    }

    /**
     * A tag merged into another: the statements it was found saying, the facts it was made of and the notes of it are
     * of the one kept.
     */
    @EventListener
    fun tagMerged(event: TagMergeEvent) {
        statementValues.valueMerged(event.facet, tags.key(event.from), tags.key(event.into))
        facts.tagMerged(event.from, event.into)
        dictionary.tagMerged(event.from, event.into)
    }

    /** A character merged into another: the statements it was found saying are of the one kept, its pairings too. */
    @EventListener
    fun characterMerged(event: CharacterMergeEvent) = statementValues.characterMerged(event.from, event.into)

    /** A universe merged into another: its facts and its notes are of the one kept. */
    @EventListener
    fun universeMerged(event: UniverseMergeEvent) {
        facts.universeMerged(event.from, event.into)
        dictionary.universeMerged(event.from, event.into)
    }

    override fun held(ids: Collection<Long>): Set<Long> = facts.known(ids) + dictionary.noted(ids)
}
