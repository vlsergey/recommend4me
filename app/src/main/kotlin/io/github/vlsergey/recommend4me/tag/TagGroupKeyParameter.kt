package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

/**
 * A group of the tags named in a request's parameter by its value of the API ("canon-events"), as the interface sends
 * it — not by the name of its constant, which Spring would read by itself (`/api/tags?group=` answered 400 to every
 * group).
 */
@Component
class TagGroupKeyParameter : Converter<String, TagGroupKey> {
    override fun convert(source: String): TagGroupKey = TagGroupKey.forValue(source)
}
