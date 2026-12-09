package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * THE TAGS AS THE API SHOWS THEM ([toApi]): their entries' texts in the user's first language that has them, the
 * universes they are of named — the names of those universes alone read, by their keys, for every tag shown at once.
 */
@Component
class TagShowing(
    private val stores: Stores,
    /** The user's languages: of an entry's texts, those of the first that has them are shown. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
) {
    /** The [tags] as the API shows them, in their order. */
    fun of(tags: List<NamedTag>): List<TagInfo> {
        val names = universeNames(tags.mapNotNull { it.sort.universe })
        return tags.map { it.toApi(languages, names) }
    }

    /** The tag as the API shows it. */
    fun of(tag: NamedTag): TagInfo = of(listOf(tag)).single()

    /** The names the universes [ids] are shown by, by their values: of those alone. */
    fun universeNames(ids: Collection<Long>): Map<String, String> =
        if (ids.isEmpty()) emptyMap()
        else stores.types.first().universes.shown.of(ids.distinct().map(FandomRepository::value))
}
