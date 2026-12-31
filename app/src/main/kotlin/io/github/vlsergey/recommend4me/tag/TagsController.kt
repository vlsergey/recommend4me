package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.TagsApi
import io.github.vlsergey.recommend4me.api.model.SimilarTag as ApiSimilarTag
import io.github.vlsergey.recommend4me.api.model.SimilarTagPage
import io.github.vlsergey.recommend4me.api.model.TagBindingRequest
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagIgnoredRequest
import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.api.model.TagKeptOutRequest
import io.github.vlsergey.recommend4me.api.model.TagKeptOutWorks
import io.github.vlsergey.recommend4me.api.model.TagNameRequest
import io.github.vlsergey.recommend4me.api.model.TagPage
import io.github.vlsergey.recommend4me.api.model.TagRelation as ApiTagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.universe.FandomRepository
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** The tags, their table of the alike and the user's word on them. */
@RestController
class TagsController(
    private val tags: Tags,
    private val similar: SimilarTags,
    private val editing: TagEditing,
    private val keptOut: KeptOutWorks,
    private val showing: TagShowing,
) : TagsApi {

    /** What the tags are read over and their facet; 404 when no type has free tags. */
    private fun scope(): Pair<TagScope, String> {
        val scope = tags.requiredScope()
        return scope to scope.facet
    }

    override fun listTags(
        query: String?,
        with: List<String>?,
        without: List<String>?,
        ignored: Boolean?,
        group: TagGroupKey?,
        universe: String?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<TagPage> {
        val (t, facet) = scope()
        val filter =
            TagFilter(
                query,
                with.orEmpty().toSet(),
                without.orEmpty().toSet(),
                ignored,
                group?.value,
                universe?.let { FandomRepository.idOf(it) ?: Refusal.NO_SUCH_UNIVERSE.notFound("No universe $it") },
            )
        val page = tags.page(t, filter, offset.coerceAtLeast(0), limit.coerceIn(1, MAX_PAGE))
        return ResponseEntity.ok(
            TagPage(
                total = t.tags.list.count(filter),
                tags = showing.of(page),
                sources = tags.sources(t, facet),
            )
        )
    }

    override fun getTag(tag: String): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        return tags.one(t, facet, tag)?.let { ResponseEntity.ok(showing.of(it)) }
            ?: Refusal.NO_SUCH_TAG.notFound("No tag $tag")
    }

    override fun listSimilarTags(
        tag: String,
        query: String?,
        offset: Int,
        limit: Int,
        ignored: Boolean?,
        hidden: List<ApiTagRelation>?,
    ): ResponseEntity<SimilarTagPage> {
        val t = tags.requiredScope()
        // Rows of no relation are the offers themselves: never hidden
        val hide = hidden.orEmpty().map { TagRelation.valueOf(it.name) }.toSet() - TagRelation.NONE
        val page =
            similar.similar(t, tag, query, hide, offset, limit.coerceIn(1, MAX_PAGE), ignored)
                ?: Refusal.NO_SUCH_TAG.notFound("No tag $tag")
        val shown = showing.of(page.rows.map { it.tag })
        val rows =
            page.rows.zip(shown) { row, info ->
                ApiSimilarTag(info, row.similarity, ApiTagRelation.valueOf(row.relation.name), row.site?.toApi())
            }
        return ResponseEntity.ok(SimilarTagPage(page.total, rows))
    }

    override fun relateTags(tagRelationRequest: TagRelationRequest): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        val r = tagRelationRequest
        val related = editing.relate(t, facet, r.tag, r.other, TagRelation.valueOf(r.relation.name), r.saidBy)
        return related?.let { ResponseEntity.ok(showing.of(it)) }
            ?: Refusal.NO_SUCH_TAG.notFound("No tag ${r.tag} or ${r.other}")
    }

    override fun nameTag(tagNameRequest: TagNameRequest): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        val r = tagNameRequest
        return editing.name(t, facet, r.tag, r.name, r.saidBy)?.let { ResponseEntity.ok(showing.of(it)) }
            ?: Refusal.NO_SUCH_TAG.notFound("No tag ${r.tag}")
    }

    override fun keepOutTag(tagKeptOutRequest: TagKeptOutRequest): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        return editing.keepOut(t, facet, tagKeptOutRequest.tag, tagKeptOutRequest.keepsOut)?.let {
            ResponseEntity.ok(showing.of(it))
        } ?: Refusal.NO_SUCH_TAG.notFound("No tag ${tagKeptOutRequest.tag}")
    }

    override fun keptOutWorks(tag: String): ResponseEntity<TagKeptOutWorks> {
        val (t, _) = scope()
        if (t.existing(tag) == null) Refusal.NO_SUCH_TAG.notFound("No tag $tag")
        val count = keptOut.count(t, tag)
        return ResponseEntity.ok(TagKeptOutWorks(count.works, count.graded))
    }

    override fun ignoreTag(tagIgnoredRequest: TagIgnoredRequest): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        return editing.ignore(t, facet, tagIgnoredRequest.tag, tagIgnoredRequest.ignored)?.let {
            ResponseEntity.ok(showing.of(it))
        } ?: Refusal.NO_SUCH_TAG.notFound("No tag ${tagIgnoredRequest.tag}")
    }

    override fun bindSiteTag(tagBindingRequest: TagBindingRequest): ResponseEntity<TagInfo> {
        val (t, facet) = scope()
        val r = tagBindingRequest
        return editing.bind(t, facet, SiteTagRef(r.source, r.siteTag), r.tag, r.saidBy)?.let {
            ResponseEntity.ok(showing.of(it))
        } ?: Refusal.NO_SUCH_TAG.notFound("No tag ${r.tag} or ${r.source}:${r.siteTag}")
    }

    private companion object {
        /** The most rows of a page asked for. */
        const val MAX_PAGE = 1000
    }
}
