package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.stereotype.Component

/** THE TAGS OF THE DICTIONARY AS THE PLUGINS READ THEM ([PluginTags]): by their keys, as the screens read them. */
@Component
class TagsForPlugins(private val stores: Stores) : PluginTags {
    /** The dictionary of the tags, one of every content type. */
    private val tags: TagRepository
        get() = stores.types.first().tags

    override fun idOf(key: String): Long =
        TagRepository.idOf(key)?.takeIf(tags::exists) ?: Refusal.NO_SUCH_TAG.notFound("No tag $key")

    override fun key(id: Long): String = TagRepository.key(id)

    override fun names(ids: Collection<Long>): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        val names = tags.stats.shown(Which.of(ids.map(TagRepository::key)))
        return ids.associateWith { names[TagRepository.key(it)] ?: TagRepository.key(it) }
    }

    override fun groups(): List<String> = tags.sorts.groups().map { it.key }
}
