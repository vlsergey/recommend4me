package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.TagAnswersApi
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.TagAnswer
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagEntries
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.value.ValueKey
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** The facet of the tags of the [store]; refused of a source with none. */
private fun tagFacetOf(store: SourceStore): String = store.tagFacets.firstOrNull() ?: throw noField(store, "tags")

/**
 * THE USER'S ANSWERS ON THE TAGS OF A WORK, the tags named by their numbers (owner, 2026-12-10): a tag is no word, and
 * the answer on a field of any value refuses the tags ([CorrectionsController.correctFacet]). Written as any answer is,
 * and nothing else: what the answers now make of the field of the tags ([AnsweredFacets]).
 */
@RestController
class TagAnswersController(
    private val stores: Stores,
    private val tags: Tags,
    private val tagEntries: TagEntries,
    private val answering: Answering,
) : TagAnswersApi {

    /**
     * The answer on a tag of the work: the tag by its number, or the one of a name — found, made when there is none —,
     * or the one of an entry of a catalogue — bound to it, made of it when there is none.
     */
    override fun answerTag(source: String, item: Long, tagAnswer: TagAnswer): ResponseEntity<FacetAnswer> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val facet = tagFacetOf(store)
        val a = tagAnswer
        val name = a.name?.trim()?.takeIf { it.isNotEmpty() }
        val tag =
            a.tag?.also { answering.refuseNoValue(store, ValueKey.Tag(it)) }
                ?: a.entry?.let { e ->
                    val scope =
                        tags.scope()
                            ?: throw Refusal.NO_VALUE.refuse(
                                HttpStatus.BAD_REQUEST,
                                "No tags to make one of ${e.catalogue}:${e.entry}",
                            )
                    // No such catalogue or entry refused as such (NO_SUCH_CATALOGUE, NO_SUCH_ENTRY)
                    tagEntries.tagOfEntry(scope, facet, e.catalogue, e.entry)
                }
                ?: name?.let { FacetValues.tagOfName(store, facet, it) }
                ?: throw Refusal.NO_VALUE.refuse(HttpStatus.BAD_REQUEST, "Neither a tag, a name nor an entry given")
        val key = TagRepository.key(tag)
        if (a.added) answering.refuseUnderRejected(store, item, facet, tag)
        else answering.refuseImplied(store, item, facet, tag)
        answering.answered(store, item, listOf(facet)) {
            answering.writeNormative(store, item, facet, ValueKey.Tag(tag), a.added)
        }
        val named = name ?: a.entry?.let { store.names(facet, listOf(key))[key] }
        return ResponseEntity.ok(FacetAnswer(facet, key, AnsweredFacets.of(store, item, facet), named))
    }

    override fun unanswerTag(source: String, item: Long, tag: Long): ResponseEntity<FacetAnswer> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val facet = tagFacetOf(store)
        answering.answered(store, item, listOf(facet)) {
            store.corrections.unsetNormative(item, facet, ValueKey.Tag(tag))
        }
        return ResponseEntity.ok(FacetAnswer(facet, TagRepository.key(tag), AnsweredFacets.of(store, item, facet)))
    }
}
