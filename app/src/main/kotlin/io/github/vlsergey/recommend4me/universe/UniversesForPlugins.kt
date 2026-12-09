package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.stereotype.Component

/**
 * THE UNIVERSES OF THE DICTIONARY AS THE PLUGINS READ THEM ([PluginUniverses]): by their values, as the API names them.
 */
@Component
class UniversesForPlugins(private val stores: Stores) : PluginUniverses {
    override fun idOf(value: String): Long =
        FandomRepository.idOf(value)?.takeIf(stores.types.first().tags.sorts::universeExists)
            ?: Refusal.NO_SUCH_UNIVERSE.notFound("No universe $value")

    override fun value(id: Long): String = FandomRepository.value(id)
}
