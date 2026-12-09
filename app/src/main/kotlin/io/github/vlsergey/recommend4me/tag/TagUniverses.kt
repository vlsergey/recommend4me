package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TagUniverses::class.java)

/** The tags made of a universe or general, in the order asked, and how many general tags [under] them went too. */
class TagsPlaced(val tags: List<NamedTag>, val under: Int)

/**
 * THE UNIVERSES THE TAGS ARE OF, as the user says them (docs/tagging.md, section 3): a tag of a universe is offered to
 * the works of that universe alone, a crossover taking the tags of each of its universes; a tag under a tag of a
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
     * The tags [keys] made of the [universe] — general of none. Made of one, a tag takes every general tag under it,
     * however far, in the same write; one under it of the universe or of a universe under it stays as it is, one of
     * another universe is refused. A general tag is never under a tag of a universe: refused so, as a whole. The models
     * of the tags learn anew of the works they are offered to. Null when one of them is no tag, or the universe is
     * none.
     */
    fun place(scope: TagScope, keys: List<String>, universe: Long?): TagsPlaced? {
        val known = universe == null || scope.tags.sorts.universeExists(universe)
        val ids = keys.mapNotNull(scope::existing).takeIf { known && it.size == keys.size } ?: return null
        val under =
            scope.tags.transaction { t ->
                val under = if (universe == null) emptyList() else generalUnder(t, ids, universe)
                t.sorts.setUniverse(ids + under, universe)
                refuseGeneralUnderUniverse(t, ids + under)
                under
            }
        log.info("{}: {} tags made of the universe {}, {} under them", scope.id, ids.size, universe, under.size)
        scope.types.forEach { events.publishEvent(TagChangeEvent(it)) }
        return TagsPlaced(tags.namingOf(scope, ids).inOrder(ids), under.size)
    }

    /**
     * Of the tags under the tags [ids], however far — read by the keys of the links, a level at a time — the general
     * ones, to be made of the [universe] with them. One of another universe, not under the [universe], refused: it
     * would stand under a tag of a universe it is not of.
     */
    private fun generalUnder(t: TagRepository, ids: List<Long>, universe: Long): List<Long> {
        val hierarchy = TagHierarchy(t.relations.keyed())
        val under =
            ids.flatMap { hierarchy.descendants(TagRepository.key(it)) }
                .mapNotNull(TagRepository::idOf)
                .filter { it !in ids }
                .distinct()
        val of = t.sorts.universesOf(Which.of(under))
        val others = of.values.filter { it != universe }.distinct()
        // The universes above those of the tags under it: a tag of a universe under the [universe] is of it too
        val relations = stores.types.first().universes.fandoms.relations
        val above = if (others.isEmpty()) emptyMap() else relations.ancestorsOf(others)
        of.entries
            .firstOrNull { (_, its) -> its != universe && universe !in above[its].orEmpty() }
            ?.let { (tag, its) -> throw refuseOtherUniverse(t, tag, its) }
        return under.filter { it !in of }
    }

    /** The tag [tag], of the universe [its], refused under a tag of another: both named as the user knows them. */
    private fun refuseOtherUniverse(t: TagRepository, tag: Long, its: Long): Refused {
        val key = TagRepository.key(tag)
        val value = FandomRepository.value(its)
        return Refusal.TAG_UNDER_OTHER_UNIVERSE.refuse(
            HttpStatus.BAD_REQUEST,
            "The tag $tag of the universe $its would be under a tag of another universe",
            "tag" to (t.stats.shown(Which.of(listOf(key)))[key] ?: key),
            "universe" to (showing.universeNames(listOf(its))[value] ?: value),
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
    val sorts = t.sorts.of(Which.of(pairs.flatMap { it.toList() }.mapNotNull(TagRepository::idOf).distinct()))
    fun universeOf(key: String) = TagRepository.idOf(key)?.let(sorts::get)?.universe
    val wrong = pairs.firstOrNull { (child, parent) -> universeOf(child) == null && universeOf(parent) != null }
    if (wrong != null)
        throw Refusal.TAG_GENERAL_UNDER_UNIVERSE.refuse(
            HttpStatus.BAD_REQUEST,
            "The general tag ${wrong.first} would be under ${wrong.second}, a tag of a universe",
        )
}
