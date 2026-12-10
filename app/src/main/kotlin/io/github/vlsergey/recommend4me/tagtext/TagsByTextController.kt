package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.api.TagsByTextApi
import io.github.vlsergey.recommend4me.api.model.AnsweredFacet
import io.github.vlsergey.recommend4me.api.model.TagByText
import io.github.vlsergey.recommend4me.api.model.TagByTextAnswer
import io.github.vlsergey.recommend4me.api.model.TagsByText
import io.github.vlsergey.recommend4me.api.model.TextRange
import io.github.vlsergey.recommend4me.correction.AnsweredFacets
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** The tags a work's own text is closest to, and the user's word on them ([TextTags]). */
@RestController
class TagsByTextController(private val stores: Stores, private val tags: TextTags) : TagsByTextApi {

    override fun getTagsByText(source: String, item: Long): ResponseEntity<TagsByText> {
        val store = withItem(source, item)
        val list = tags.of(store, item) ?: Refusal.NO_SITE_TAGS.notFound("$source has no tags")
        val facet = store.tagFacets.first()
        val names = store.names(facet, list.tags.map { it.key })
        return ResponseEntity.ok(
            TagsByText(
                pending = list.pending,
                fitted = list.fitted,
                tags =
                    list.tags.map {
                        TagByText(
                            key = it.key,
                            tag = it.key.toLong(),
                            name = names[it.key] ?: it.key,
                            closeness = it.closeness,
                            part = it.partId,
                            from = it.from,
                            to = it.to,
                            quote = it.quote,
                            highlights = it.highlights.map { (start, end) -> TextRange(start, end) },
                            url = it.url,
                            chance = it.chance,
                            partTitle = it.partTitle,
                        )
                    },
            )
        )
    }

    /** The user's word on a pair kept; of a yes, what the answer made of the facet of tags ([AnsweredFacets]). */
    override fun answerTagByText(
        source: String,
        item: Long,
        tagByTextAnswer: TagByTextAnswer,
    ): ResponseEntity<List<AnsweredFacet>> {
        val a = tagByTextAnswer
        val verdict = TagTextVerdict.valueOf(a.verdict.value)
        val store = withItem(source, item)
        if (!tags.answer(store, item, a.key, TagPlace(a.part, a.from, a.to), verdict))
            Refusal.NO_SUCH_TAG.notFound("No tag ${a.key} at ${a.part}:${a.from} of $item of $source")
        val yes = verdict == TagTextVerdict.YES
        return ResponseEntity.ok(if (yes) AnsweredFacets.of(store, item, store.tagFacets.first()) else emptyList())
    }

    /** The source [source] holding the [item]; refused when either is unknown. */
    private fun withItem(source: String, item: Long): SourceStore {
        val store = stores.source(source) ?: Refusal.NO_SUCH_SOURCE.notFound("No source $source")
        if (store.items.find(item) == null) Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        return store
    }
}
