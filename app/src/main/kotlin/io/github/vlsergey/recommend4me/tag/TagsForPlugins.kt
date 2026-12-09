package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(TagsForPlugins::class.java)

/**
 * THE TAGS OF THE DICTIONARY AS THE PLUGINS READ AND MAKE THEM ([PluginTags]): by their keys, as the screens read them;
 * a tag an AI agent makes kept with who made it, as its answers are.
 */
@Component
class TagsForPlugins(
    private val stores: Stores,
    private val tags: Tags,
    private val renaming: TagRenaming,
) : PluginTags {
    /** The dictionary of the tags, one of every content type. */
    private val dictionary: TagRepository
        get() = stores.types.first().tags

    override fun idOf(key: String): Long =
        TagRepository.idOf(key)?.takeIf(dictionary::exists) ?: Refusal.NO_SUCH_TAG.notFound("No tag $key")

    override fun key(id: Long): String = TagRepository.key(id)

    override fun names(ids: Collection<Long>): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        val names = dictionary.stats.shown(Which.of(ids.map(TagRepository::key)))
        return ids.associateWith { names[TagRepository.key(it)] ?: TagRepository.key(it) }
    }

    override fun groups(): List<String> = dictionary.sorts.groups().map { it.key }

    override fun make(
        name: String,
        group: String,
        universes: Collection<Long>,
        above: Collection<Long>,
        saidBy: String,
    ): Long {
        val scope = tags.requiredScope()
        val named = name.trim()
        require(named.isNotEmpty()) { "A tag of no name" }
        require(group in groups()) { "No group of the tags $group" }
        refuseNamed(scope, named)
        universes.forEach {
            if (!scope.tags.sorts.universeExists(it)) Refusal.NO_SUCH_UNIVERSE.notFound("No universe $it")
        }
        above.forEach { if (!scope.tags.exists(it)) Refusal.NO_SUCH_TAG.notFound("No tag $it") }
        val now = Instant.now()
        // Made whole or not at all: a general tag under a tag of a universe refuses it
        val made =
            scope.tags.transaction { t ->
                val id = t.create(named)
                t.madeBy(id, saidBy)
                t.sorts.setGroup(listOf(id), group)
                universes.distinct().forEach { t.handUniverses.bind(listOf(id), it, saidBy, now) }
                above.distinct().forEach { t.relations.setParent(id, it, true, now) }
                refuseGeneralUnderUniverse(t, listOf(id))
                id
            }
        log.info("{}: tag {} \"{}\" made by {}, of {} under {}", scope.id, made, named, saidBy, universes, above)
        // The names and the works of the tags worked out anew, the models of the tags told
        renaming.changed(scope)
        return made
    }

    /** A tag named [name], any case, refused: the agent answers that one (`tagNamed`, its name and key told). */
    private fun refuseNamed(scope: TagScope, name: String) {
        val found = scope.tags.list.ids(TagFilter(name)).map(TagRepository::key)
        val same = scope.tags.stats.shown(Which.of(found)).entries.firstOrNull { it.value.equals(name, true) }
        if (same != null)
            throw Refusal.TAG_NAMED.refuse(
                HttpStatus.CONFLICT,
                "The tag ${same.key} is named $name already",
                "tag" to same.value,
                "key" to same.key,
            )
    }
}
