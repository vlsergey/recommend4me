package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.TagSortsApi
import io.github.vlsergey.recommend4me.api.model.TagGroup
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagGroupRequest
import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.api.model.TagUniverseRequest
import io.github.vlsergey.recommend4me.api.model.TagsPlaced as ApiTagsPlaced
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.universe.FandomRepository
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * The groups of the tags and the universes they are of (docs/tagging.md, sections 2 and 3): the groups listed, a tag
 * put in one, made of a universe or general.
 */
@RestController
class TagSortsController(
    private val tags: Tags,
    private val editing: TagEditing,
    private val universes: TagUniverses,
    private val showing: TagShowing,
) : TagSortsApi {

    override fun listTagGroups(): ResponseEntity<List<TagGroup>> =
        ResponseEntity.ok(
            tags.requiredScope().tags.sorts.groups().map {
                TagGroup(TagGroupKey.forValue(it.key), it.position, it.spoiler)
            }
        )

    override fun groupTags(tagGroupRequest: TagGroupRequest): ResponseEntity<List<TagInfo>> {
        val t = tags.requiredScope()
        val r = tagGroupRequest
        return editing.group(t, r.tags, r.group.value, r.saidBy)?.let { ResponseEntity.ok(showing.of(it)) }
            ?: Refusal.NO_SUCH_TAG.notFound("No tag of ${r.tags}")
    }

    override fun placeTagsInUniverse(tagUniverseRequest: TagUniverseRequest): ResponseEntity<ApiTagsPlaced> {
        val t = tags.requiredScope()
        val r = tagUniverseRequest
        val universe =
            r.universe?.let { FandomRepository.idOf(it) ?: Refusal.NO_SUCH_UNIVERSE.notFound("No universe $it") }
        val placed =
            if (universe != null && r.bound != false) universes.bind(t, r.tags, universe, r.saidBy)
            else universes.unbind(t, r.tags, universe, r.saidBy)
        return placed?.let {
            ResponseEntity.ok(ApiTagsPlaced(showing.of(it.tags), it.under))
        } ?: Refusal.NO_SUCH_TAG.notFound("No tag of ${r.tags}, or no universe ${r.universe}")
    }
}
