package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.item.SiteTagParentChangeEvent
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(SiteTagWords::class.java)

/**
 * WHAT A SITE SAYS OF ITS TAGS BETWEEN THEM, of a tag's own page — the tags of AO3 (owner, 2026-11-23): a synonym of a
 * tag, another name the site wrangled into it, is of the tag's normalized tag — its own of it alone merged into that
 * one —, and a tag the site puts under another — a metatag, a subtag — has its normalized tag under the other's. Done
 * of what the site tells anew and of a site's tag bound anew alone, once: what the user says after it stands, a page
 * read again changing nothing. A synonym of no tag of its own yet is bound with its tag ([TagNormalization]).
 *
 * Done in the queue, of every site apart: the user's word on two tags reads their works ([TagEditing]), seconds of a
 * large one, which the reading of a page does not wait for. What is to be done is told by the site's own rows: what it
 * said anew, dated, waits till the tags are related by it (owner, 2026-12-15: "task arguments are not allowed";
 * [io.github.vlsergey.recommend4me.item.FacetRelationsTold]), the one waiting longest first, a [PORTION] a turn.
 */
@Component
class SiteTagWords(
    private val tags: Tags,
    private val normalization: TagNormalization,
    private val editing: TagEditing,
    private val tasks: Tasks,
) {

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /** A site's file opened: of one whose words on its tags wait — what the data say —, relating planned. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val (s, facet) = siteOf(event.source) ?: return
        val told = s.relationsTold
        if (told.synonymsWaiting(facet, 1).isNotEmpty() || told.parentsWaiting(facet, 1).isNotEmpty())
            plan(event.source, "start")
    }

    @EventListener
    fun synonymsTold(event: SiteTagSynonymChangeEvent) = told(event.source, event.told.isNotEmpty(), "synonyms")

    @EventListener
    fun parentsTold(event: SiteTagParentChangeEvent) = told(event.source, event.told.isNotEmpty(), "tagParents")

    /** The sites' tags bound anew: what their site told before of the tags above and under them told again. */
    @EventListener
    fun bound(event: SiteTagBindingChangeEvent) {
        val (s, facet) = siteOf(event.source) ?: return
        s.relationsTold.parentsToldAgain(facet, event.keys, Instant.now())
        plan(event.source, "tags")
    }

    private fun told(source: String, any: Boolean, reason: String) {
        if (any) plan(source, reason)
    }

    /** The site [source] of the tags' scope and its facet of tags; none of a site with no such facet. */
    private fun siteOf(source: String): Pair<SourceStore, String>? {
        val scope = tags.scope()
        val s = scope?.source(source) ?: return null
        return normalization.siteFacetOf(s, scope.facet)?.let { s to it }
    }

    private fun plan(source: String, reason: String) =
        tasks.plan(Task(KIND, source = source), Instant.now(), reason) { if (turn(source)) tasks.again("portion") }

    /**
     * ONE TURN: the next [PORTION] synonyms and tags under others the site [source] said and its tags were not related
     * by yet, related, every one dated so; whether more are left.
     */
    private fun turn(source: String): Boolean {
        val scope = tags.scope()
        val site = siteOf(source)
        if (scope == null || site == null) return false
        val (s, facet) = site
        val at = Instant.now()
        val synonyms = s.relationsTold.synonymsWaiting(facet, PORTION)
        val parents = s.relationsTold.parentsWaiting(facet, PORTION)
        synonyms.forEach { (synonym, key) -> done(scope, Said(SYNONYM, source, synonym, key)) }
        parents.forEach { (key, parent) -> done(scope, Said(UNDER, source, key, parent)) }
        s.relationsTold.synonymsRelated(facet, synonyms, at)
        s.relationsTold.parentsRelated(facet, parents, at)
        return synonyms.size == PORTION || parents.size == PORTION
    }

    private fun done(scope: TagScope, said: Said) {
        // The two sites' tags bound by their keys, and the sites' tags of the tag by the index of the bindings
        val bound = scope.tags.bindingsOf(said.source, listOf(said.key, said.other))
        val ref = SiteTagRef(said.source, said.key)
        val tag = bound[said.key]
        val other = bound[said.other]
        if (tag == null || other == null || tag == other) return
        val alone = scope.tags.stats.siteTags(Which.of(listOf(tag))).size == 1
        try {
            if (said.kind == SYNONYM) synonym(scope, said, ref, tag, other, alone = alone)
            else under(scope, said, tag, other)
        } catch (refused: Refused) {
            // TagEditing has rolled back just this pair. Date the site's statement as seen with the rest of the
            // portion. Unexpected failures must still leave the portion pending.
            if (refused.refusal !in CONFLICTS) throw refused
            log.warn(
                "{}: refused {} of {} ({}) and {} ({}): {}",
                said.source,
                said.kind,
                said.key,
                tag,
                said.other,
                other,
                refused.message,
            )
        }
    }

    /** The synonym's tag of it [alone] merged into the tag, all the user said of it with it; else it alone moved. */
    private fun synonym(scope: TagScope, said: Said, ref: SiteTagRef, tag: Long, other: Long, alone: Boolean) {
        if (alone)
            editing.relate(
                scope,
                scope.facet,
                TagRepository.key(other),
                TagRepository.key(tag),
                TagRelation.MERGED,
                saidBy = null,
            )
        else editing.bind(scope, scope.facet, ref, TagRepository.key(other), saidBy = null)
        log.info("{} of {}, a synonym of {}: of tag {} now, was {}", said.key, said.source, said.other, other, tag)
    }

    /** The [tag] put under [other]: of tags not one above or under the other already, not told apart by the user. */
    private fun under(scope: TagScope, said: Said, tag: Long, other: Long) {
        val key = TagRepository.key(tag)
        val otherKey = TagRepository.key(other)
        // The tags above and under the two by the keys of the links; the user's word on the two by their pair
        val hierarchy = TagHierarchy(scope.tags.relations.keyed())
        val apart = scope.tags.relations.toldApart(tag, other)
        if (apart || other in hierarchy.ancestors(tag) || tag in hierarchy.ancestors(other)) return
        editing.relate(scope, scope.facet, otherKey, key, TagRelation.CHILD, saidBy = null)
        log.info("{} of {} under {}: tag {} under {}", said.key, said.source, said.other, tag, other)
    }

    /** What a site said of its tags [key] and [other]: [key] a synonym of [other], or under it. */
    private class Said(val kind: String, val source: String, val key: String, val other: String)

    private companion object {
        private val KIND = KeyedKind.RELATE_TAGS_BY_SITES
        const val SYNONYM = "synonym"
        const val UNDER = "under"
        private val CONFLICTS =
            setOf(
                Refusal.TAG_GENERAL_UNDER_UNIVERSE,
                Refusal.TAG_UNDER_OTHER_UNIVERSE,
                Refusal.TAG_ABOVE,
                Refusal.TAG_BELOW,
            )

        /** The synonyms and the tags under others a turn takes of each. */
        const val PORTION = 1000
    }
}
