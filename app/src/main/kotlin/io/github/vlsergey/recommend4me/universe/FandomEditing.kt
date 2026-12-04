package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(FandomEditing::class.java)

/**
 * THE USER'S WORD ON THE UNIVERSES — THE NORMALIZED FANDOMS: the user merges universes — binds the sites' fandoms of
 * one to another — takes a site's fandom out to a universe of its own, puts universes under others, tells two apart,
 * names one. The word is written and answered at once, the universes it changed dated
 * ([io.github.vlsergey.recommend4me.draft.DictionaryChanges]): the works drafted by them are read again by the index of
 * the list, their drafts made as they are read ([io.github.vlsergey.recommend4me.draft.WorkDrafts]).
 */
@Service
class FandomEditing(
    private val stores: Stores,
    private val normalization: FandomNormalization,
    private val events: ApplicationEventPublisher,
) {
    private fun dictionary(): UniverseRepository = stores.withUniverses().first().universes

    private fun sources(): List<SourceStore> = stores.withUniverses().flatMap { it.sources }

    /**
     * What the user says the universe [other] is to [universe] — merged into it, under it, above it, different, or
     * nothing — in place of what was said of the two before. Merged, [other] is no more: its sites' fandoms, entries
     * and links are [universe]'s, the user's answers on it answers on [universe] — the newest stands of a work answered
     * on both. A universe is never put above or under one of its own descendants or ancestors. False of no such
     * universe. Told [bySite] — of what a site says of its fandoms ([SiteFandomWords]) —, not the user's word.
     */
    fun relate(universe: Long, other: Long, relation: UniverseRelation, bySite: Boolean = false): Boolean {
        refuseUnsaid(universe, other, relation)
        val fandoms = dictionary().fandoms
        if (!fandoms.exists(universe) || !fandoms.exists(other)) return false
        val now = Instant.now()
        // What was said of the two taken back and the new word said, all or nothing: a refusal leaves them as they were
        fandoms.transaction { f ->
            f.relations.unlink(other, universe)
            f.relations.unlink(universe, other)
            f.relations.forgetApart(universe, other)
            // Of a universe put above or under another alone, the universes above them read: no other word can loop
            if (relation == UniverseRelation.CHILD || relation == UniverseRelation.PARENT)
                refuseLoop(f.relations, universe, other, relation)
            when (relation) {
                UniverseRelation.MERGED -> f.merge(other, universe, now)
                UniverseRelation.CHILD -> f.relations.link(other, universe, now)
                UniverseRelation.PARENT -> f.relations.link(universe, other, now)
                UniverseRelation.DIFFERENT -> f.relations.tellApart(universe, other, now)
                UniverseRelation.NONE,
                UniverseRelation.DESCENDANT,
                UniverseRelation.ANCESTOR -> Unit
            }
        }
        if (relation == UniverseRelation.MERGED) merged(other, universe)
        log.info("Universe {} is {} to {}", other, relation, universe)
        changed(listOf(universe), bySite)
        return true
    }

    /**
     * The merged universe [from] gone: the user's answers on it — ✓, ✕ and "not clear" — moved to [into] in every
     * source — of a work answered on both the newest standing — and it removed; the works whose answers moved told.
     * Their drafts are made as they are read, of the dictionary as it is: none names a universe that is no more. An
     * answer left on it would be a universe of its own to the model of the universes, offered with no name (owner,
     * 2026-12-04, of 4131).
     */
    private fun merged(from: Long, into: Long) {
        val gone = listOf(FandomRepository.value(from))
        val kept = FandomRepository.value(into)
        sources().forEach { s ->
            val moved =
                s.corrections.moveFacetValues(UniverseFacet.KEY, gone, kept) +
                    s.unknowns.moveFacetValues(UniverseFacet.KEY, gone, kept)
            if (moved.isNotEmpty()) events.publishEvent(WorkChangeEvent(s.id, moved.toList()))
        }
    }

    /** A word that is never said refused: of a universe to itself, of one through others — said of those between. */
    private fun refuseUnsaid(universe: Long, other: Long, relation: UniverseRelation) {
        if (universe == other)
            throw Refusal.UNIVERSE_SELF.refuse(
                HttpStatus.BAD_REQUEST,
                "The universe $universe is not related to itself",
            )
        if (relation == UniverseRelation.DESCENDANT || relation == UniverseRelation.ANCESTOR) {
            throw Refusal.UNIVERSE_THROUGH.refuse(
                HttpStatus.BAD_REQUEST,
                "$relation is read, never said: said of the universes between",
            )
        }
    }

    /** A universe put under one of its own descendants or above one of its ancestors refused: it would loop. */
    private fun refuseLoop(relations: FandomRelations, universe: Long, other: Long, relation: UniverseRelation) {
        if (relation == UniverseRelation.CHILD && other in relations.ancestors(universe)) {
            throw Refusal.UNIVERSE_ABOVE.refuse(
                HttpStatus.BAD_REQUEST,
                "The universe $other is above $universe already: as its child it would be its own parent",
            )
        }
        // Below it: the universe is above the other
        if (relation == UniverseRelation.PARENT && universe in relations.ancestors(other)) {
            throw Refusal.UNIVERSE_BELOW.refuse(
                HttpStatus.BAD_REQUEST,
                "The universe $other is below $universe already: as its parent it would be its own child",
            )
        }
    }

    /**
     * The site's fandom [site] bound to the universe [universe] — to a new one of its own when null: taken out of the
     * universe it was, and put under it when [under] (a part of a franchise: its works of the franchise too). The
     * user's answers stay with the universes they were given on. The universe it is bound to now; null of a site's
     * fandom neither bound nor of any work, or of no such universe. Told [bySite] — of what a site says of its fandoms
     * ([SiteFandomWords]) —, not the user's word.
     */
    fun bind(site: SiteFandomRef, universe: Long?, under: Boolean = false, bySite: Boolean = false): Long? {
        val fandoms = dictionary().fandoms
        val was = fandoms.sites.fandomOf(site) ?: boundOfWorks(site)
        if (was == null || (universe != null && !fandoms.exists(universe))) return null
        val now = Instant.now()
        // A new universe of its own named by the site's fandom at once, not by its id till the queue names it (user,
        // 2026-11-23) — and the site's fandom bound to it, put under the one it leaves when [under] — all or nothing
        val named = if (universe == null) normalization.nameOf(site) else null
        val to = fandoms.transaction { f ->
            (universe ?: f.create(now, calculatedName = named)).also {
                f.sites.bind(site, it, now)
                if (universe == null && under) f.relations.link(it, was, now)
            }
        }
        log.info("{} of {} bound to universe {}, was {}", site.key, site.source, to, was)
        changed(listOf(was, to), bySite)
        return to
    }

    /**
     * The universe the site's fandom [site] is bound to, bound now as the fandoms of the works written are, of a fandom
     * works have that is bound to none — of works written with no event, as a migration of a source's file keyed them
     * anew, till the queue binds them ([SiteFandomsLeft]): the user's word waits for no queue (2026-12-01, ficbook's
     * "movies_and_tv_series/advokat_djjavola" refused for hours as the application was restarted). Null of a fandom no
     * work has.
     */
    private fun boundOfWorks(site: SiteFandomRef): Long? {
        val s = sources().firstOrNull { it.id == site.source }
        val facet = s?.let { UniverseFacet.fandomFacet(it.schema) }
        val works = facet?.let { s.items.valueUsesOf(it, listOf(site.key))[site.key] } ?: 0
        if (works > 0) normalization.bindOf(site.source, setOf(site.key))
        return dictionary().fandoms.sites.fandomOf(site)
    }

    /** The name the user gives [universe]; null or blank takes it back. False of no such universe. */
    fun name(universe: Long, name: String?): Boolean {
        val fandoms = dictionary().fandoms
        if (!fandoms.exists(universe)) return false
        fandoms.name(universe, name?.trim()?.takeIf { it.isNotEmpty() })
        changed(emptyList(), bySite = false)
        return true
    }

    /**
     * The universes [renamed] named anew of their sites' fandoms, in the queue — the request does not wait for their
     * works counted — and the dictionary's change told ([UniverseChangeEvent]): the works are drafted again, those
     * whose drafts changed read again; and what they are to each other ([FandomRelationChangeEvent]), told [bySite] or
     * by the user.
     */
    private fun changed(renamed: List<Long>, bySite: Boolean) {
        if (renamed.isNotEmpty()) normalization.renameLater(renamed)
        events.publishEvent(UniverseChangeEvent)
        events.publishEvent(FandomRelationChangeEvent(bySite))
    }
}
