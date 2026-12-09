package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TagUniverses::class.java)

/**
 * The tags bound to a universe or taken from one, in the order asked, and how many general tags [under] them went too.
 */
class TagsPlaced(val tags: List<NamedTag>, val under: Int)

/**
 * THE UNIVERSES THE TAGS ARE OF, as the user says them by hand (docs/tagging.md, section 3): a tag of universes is
 * offered to the works of those universes alone, a crossover taking the tags of each of its universes; a tag is of
 * several (owner, 2026-12-09), bound by hand besides what the sites say of it ([TagSorts]). A tag under a tag of a
 * universe is of that universe by the hierarchy, and a general tag is never under one.
 */
@Service
class TagUniverses(
    private val tags: Tags,
    private val events: ApplicationEventPublisher,
    private val stores: Stores,
    private val showing: TagShowing,
) {

    /**
     * The tags [keys] bound by hand to the [universe], the universes they are of besides kept. Bound to one, a tag
     * takes every general tag under it, however far, in the same write; one under it of a universe — that one, one the
     * tags are of, or one under either — stays as it is, one of none of them is refused. Said by the AI agent [agent] —
     * none: the owner, whose word makes a tag an agent made the owner's ([TagRepository.owners]). The models of the
     * tags learn anew of the works they are offered to. Null when one of them is no tag, or the universe is none.
     */
    fun bind(scope: TagScope, keys: List<String>, universe: Long, agent: String?): TagsPlaced? {
        val ids = idsOf(scope, keys)?.takeIf { scope.tags.sorts.universeExists(universe) } ?: return null
        val under =
            scope.tags.transaction { t ->
                val under = generalUnder(t, ids, universe)
                t.handUniverses.bind(ids + under, universe, agent, Instant.now())
                refuseGeneralUnderUniverse(t, ids + under)
                if (agent == null) t.owners(ids)
                under
            }
        log.info(
            "{}: {} tags bound to the universe {} by {}, {} under them",
            scope.id,
            ids.size,
            universe,
            agent ?: "the owner",
            under.size,
        )
        return placed(scope, ids, under.size)
    }

    /**
     * The tags [keys] bound by hand to the [universe] no more — to any universe, of none —: what the sites say of them
     * stays; said by the AI agent [agent], the links of agents alone ([TagSorts.unbind]). A general tag is never under
     * a tag of a universe: refused so, as a whole. Null when one of them is no tag.
     */
    fun unbind(scope: TagScope, keys: List<String>, universe: Long?, agent: String?): TagsPlaced? {
        val ids = idsOf(scope, keys) ?: return null
        scope.tags.transaction { t ->
            t.handUniverses.unbind(ids, universe, agent)
            refuseGeneralUnderUniverse(t, ids)
            if (agent == null) t.owners(ids)
        }
        log.info("{}: {} tags bound by hand to the universe {} no more (none: to any)", scope.id, ids.size, universe)
        return placed(scope, ids, 0)
    }

    /** The ids of the tags [keys], all of them; null when one is no tag. */
    private fun idsOf(scope: TagScope, keys: List<String>): List<Long>? =
        keys.mapNotNull(scope::existing).takeIf { it.size == keys.size }

    /** The tags [ids] as they are now, [under] tags with them, told changed to the models of every type. */
    private fun placed(scope: TagScope, ids: List<Long>, under: Int): TagsPlaced {
        scope.types.forEach { events.publishEvent(TagChangeEvent(it)) }
        return TagsPlaced(tags.namingOf(scope, ids).inOrder(ids), under)
    }

    /**
     * Of the tags under the tags [ids], however far — read by the keys of the links, a level at a time — the general
     * ones, to be bound to the [universe] with them. One of universes none of which is the [universe] or one the tags
     * are of, nor under one of them, refused: it would stand under a tag of universes it is not of.
     */
    private fun generalUnder(t: TagRepository, ids: List<Long>, universe: Long): List<Long> {
        val hierarchy = TagHierarchy(t.relations.keyed())
        val under =
            ids.flatMap { hierarchy.descendants(TagRepository.key(it)) }
                .mapNotNull(TagRepository::idOf)
                .filter { it !in ids }
                .distinct()
        val of = t.sorts.universesOf(Which.of(under))
        val own = t.sorts.universesOf(Which.of(ids)).values.flatten().toSet() + universe
        val others = of.values.flatten().filter { it !in own }.distinct()
        // The universes above those of the tags under it: a tag of a universe under one of [own] is of it too
        val relations = stores.types.first().universes.fandoms.relations
        val above = if (others.isEmpty()) emptyMap() else relations.ancestorsOf(others)
        of.entries
            .firstOrNull { (_, its) -> its.none { it in own || above[it].orEmpty().any(own::contains) } }
            ?.let { (tag, its) -> throw refuseOtherUniverse(t, tag, its) }
        return under.filter { it !in of }
    }

    /** The tag [tag], of the universes [its], refused under a tag of others: both named as the user knows them. */
    private fun refuseOtherUniverse(t: TagRepository, tag: Long, its: Set<Long>): Refused {
        val key = TagRepository.key(tag)
        val names = showing.universeNames(its)
        return Refusal.TAG_UNDER_OTHER_UNIVERSE.refuse(
            HttpStatus.BAD_REQUEST,
            "The tag $tag of the universes $its would be under a tag of others",
            "tag" to (t.stats.shown(Which.of(listOf(key)))[key] ?: key),
            "universe" to its.map(FandomRepository::value).joinToString(", ") { names[it] ?: it },
        )
    }
}

/**
 * A general tag right under a tag of a universe refused (docs/tagging.md, section 3): of the tags [ids] and those right
 * above and under them, by the keys of the links — every link kept so, none is anywhere.
 */
internal fun refuseGeneralUnderUniverse(t: TagRepository, ids: Collection<Long>) {
    val keys = ids.map(TagRepository::key)
    val links = t.relations.keyed()
    val pairs =
        links.parentsOf(keys).flatMap { (child, parents) -> parents.map { child to it } } +
            links.childrenOf(keys).flatMap { (parent, children) -> children.map { it to parent } }
    if (pairs.isEmpty()) return
    val of = t.sorts.universesOf(Which.of(pairs.flatMap { it.toList() }.mapNotNull(TagRepository::idOf).distinct()))
    fun ofAny(key: String) = TagRepository.idOf(key)?.let(of::containsKey) == true
    val wrong = pairs.firstOrNull { (child, parent) -> !ofAny(child) && ofAny(parent) }
    if (wrong != null)
        throw Refusal.TAG_GENERAL_UNDER_UNIVERSE.refuse(
            HttpStatus.BAD_REQUEST,
            "The general tag ${wrong.first} would be under ${wrong.second}, a tag of a universe",
        )
}
