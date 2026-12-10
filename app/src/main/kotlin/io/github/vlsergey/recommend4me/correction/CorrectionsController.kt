package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.CorrectionsApi
import io.github.vlsergey.recommend4me.api.model.CharacterMarkRequest
import io.github.vlsergey.recommend4me.api.model.FacetAnswer
import io.github.vlsergey.recommend4me.api.model.FacetCorrection as ApiFacetCorrection
import io.github.vlsergey.recommend4me.api.model.FieldCorrection
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.item.ItemDetailsReader
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.model.Recommendations
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.tag.TagEntries
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.work.WorkEvents
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

private fun noField(store: SourceStore, field: String) =
    Refusal.NO_FIELD.refuse(HttpStatus.BAD_REQUEST, "The source ${store.id} has no field '$field'", "field" to field)

/** The site's word is shown and read as it is: only the application's layer over it is corrected. */
private fun siteField(store: SourceStore, def: FacetDef) =
    Refusal.SITE_FIELD.refuse(
        HttpStatus.BAD_REQUEST,
        "The field '${def.key}' of ${store.id} is the site's word, it is not corrected",
        "field" to I18nKeys.facetLabel(store.id, def),
    )

/** The source [source] when it has the item [item]; null when it has not. */
private fun Stores.withItem(source: String, item: Long): SourceStore? =
    source(source)?.takeIf { it.items.find(item) != null }

/**
 * The [facet] of the [store] as the user answers on it; refused when the source has no such facet, or it is the site's
 * word — shown and read as it is: only the application's layer over it is corrected.
 */
private fun editableFacet(store: SourceStore, facet: String): FacetDef {
    val def = store.schema.facet(facet) ?: throw noField(store, facet)
    if (!def.editable) throw siteField(store, def)
    return def
}

/**
 * The tag an entry of a catalogue ([c] offered it as a new tag) is bound to, made of it when there is none; null when
 * the answer names no entry, or its facet is not of tags.
 */
private fun tagOfEntry(tags: Tags, tagEntries: TagEntries, store: SourceStore, c: ApiFacetCorrection): String? =
    c.entry
        ?.takeIf { c.facet in store.tagFacets }
        ?.let { e ->
            val scope =
                tags.scope()
                    ?: throw Refusal.NO_VALUE.refuse(
                        HttpStatus.BAD_REQUEST,
                        "No tags to make one of ${e.catalogue}:${e.entry}",
                    )
            // No such catalogue or entry refused as such (NO_SUCH_CATALOGUE, NO_SUCH_ENTRY)
            tagEntries.tagOfEntry(scope, c.facet, e.catalogue, e.entry)
        }

/** "title", "text:<a text of the source>", "number:<a number of the source>". */
private fun knownField(store: SourceStore, field: String): Boolean =
    when {
        field == Corrected.TITLE -> true
        field.startsWith("text:") -> store.schema.text(field.removePrefix("text:")) != null
        field.startsWith("number:") -> store.schema.number(field.removePrefix("number:")) != null
        else -> false
    }

/**
 * The work [other] of a source is joined with the work [item] of the [store]: refused of two content types, and of a
 * work with itself.
 */
private fun refuseJoin(store: SourceStore, item: Long, other: SourceStore, otherItem: Long) {
    if (other.type != store.type) {
        throw Refusal.JOIN_TYPES.refuse(
            HttpStatus.BAD_REQUEST,
            "A work of ${store.type} is not joined with one of ${other.type}",
        )
    }
    if (other.id == store.id && otherItem == item) {
        throw Refusal.JOIN_SELF.refuse(HttpStatus.BAD_REQUEST, "The work ${store.id}/$item is not joined with itself")
    }
}

/**
 * The user's corrections of an item. Every correction of its fields and links is a change of the item's searchable data
 * — its texts are encoded again and it is indexed again — and of what the model reads. An answer on a facet is written,
 * and nothing else — nothing of the work read back: a second answer right after the first waits for no reading. It
 * answers with what the answers make of the facets it touched, read of the answers alone ([AnsweredFacets]): the page
 * shows the answer whole once it is kept, and reads the work anew once the answers have settled; its chances are made
 * of the answer when it is read ([FacetSuggestions.chances]).
 */
@RestController
class CorrectionsController(
    private val stores: Stores,
    private val details: ItemDetailsReader,
    private val recommendations: Recommendations,
    private val suggestions: FacetSuggestions,
    private val events: ApplicationEventPublisher,
    private val workEvents: WorkEvents,
    private val tags: Tags,
    private val tagEntries: TagEntries,
    private val answering: Answering,
    private val indexes: ListIndexes,
    private val marking: CharacterMarking,
) : CorrectionsApi {

    private fun corrected(store: SourceStore, item: Long): ResponseEntity<ItemDetails> {
        events.publishEvent(WorkChangeEvent(store.id, listOf(item)))
        recommendations.scheduleRetrain(store.type, "correction")
        // Its chances made of the change as the work is read
        return details.read(ItemKey(store.id, item))?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of ${store.id}")
    }

    override fun correctFacet(
        source: String,
        item: Long,
        facetCorrection: ApiFacetCorrection,
    ): ResponseEntity<FacetAnswer> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val c = facetCorrection
        editableFacet(store, c.facet)
        val name = c.name?.trim()?.takeIf { it.isNotEmpty() }
        // An entry of a catalogue offered as a new tag: the tag bound to it, made of it when there is none
        val ofEntry = tagOfEntry(tags, tagEntries, store, c)
        val key =
            ofEntry
                ?: c.key?.trim()?.takeIf { it.isNotEmpty() }
                ?: name?.let { n ->
                    val type = stores.typeOf(store.id)
                    FacetValues.keyOf(
                        store,
                        type.takeIf { it.type.universes }?.universes,
                        indexes.of(type.id),
                        c.facet,
                        n,
                    )
                }
                ?: throw Refusal.NO_VALUE.refuse(
                    HttpStatus.BAD_REQUEST,
                    "Neither a key nor a name of a value of '${c.facet}' given",
                )
        answering.refuseNoTag(store, c.facet, key)
        if (c.added) answering.refuseUnderRejected(store, item, c.facet, key)
        else answering.refuseImplied(store, item, c.facet, key)
        answering.answered(store, item, listOf(c.facet)) {
            // A name is kept for a value the site does not name: one the user made up
            val known = store.names(c.facet, listOf(key)).isNotEmpty()
            answering.write(store, item, c.facet, key, c.added, name.takeIf { !known })
        }
        return ResponseEntity.ok(
            FacetAnswer(
                c.facet,
                key,
                AnsweredFacets.of(store, item, c.facet),
                name ?: ofEntry?.let { store.names(c.facet, listOf(it))[it] },
            )
        )
    }

    override fun uncorrectFacet(
        source: String,
        item: Long,
        facet: String,
        key: String,
    ): ResponseEntity<FacetAnswer> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        answering.answered(store, item, listOf(facet)) { store.corrections.unsetFacet(item, facet, key) }
        return ResponseEntity.ok(FacetAnswer(facet, key, AnsweredFacets.of(store, item, facet)))
    }

    override fun markCharacter(
        source: String,
        item: Long,
        characterMarkRequest: CharacterMarkRequest,
    ): ResponseEntity<FacetAnswer> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val r = characterMarkRequest
        // The tags the work has by the marks change with the character's field
        val tagFacets = store.tagFacets.toList()
        answering.answered(store, item, listOf(r.facet) + tagFacets) {
            marking.markByOwner(store, item, r.facet, r.character, r.tag, r.marked)
        }
        return ResponseEntity.ok(FacetAnswer(r.facet, r.character, AnsweredFacets.of(store, item, r.facet, tagFacets)))
    }

    override fun completeFacet(source: String, item: Long, facet: String): ResponseEntity<Unit> =
        complete(source, item, facet, true)

    override fun uncompleteFacet(source: String, item: Long, facet: String): ResponseEntity<Unit> =
        complete(source, item, facet, false)

    /**
     * The user's word that the item's values of the [facet] are all named, or its taking back; the facet's chances made
     * current apart.
     */
    private fun complete(source: String, item: Long, facet: String, complete: Boolean): ResponseEntity<Unit> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        editableFacet(store, facet)
        answering.answered(store, item, listOf(facet)) {
            store.corrections.setComplete(item, facet, complete, Instant.now())
        }
        return ResponseEntity.noContent().build()
    }

    override fun correctField(
        source: String,
        item: Long,
        field: String,
        fieldCorrection: FieldCorrection,
    ): ResponseEntity<ItemDetails> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        if (!knownField(store, field)) throw noField(store, field)
        store.corrections.setField(item, field, fieldCorrection.content, Instant.now())
        return corrected(store, item)
    }

    override fun uncorrectField(source: String, item: Long, field: String): ResponseEntity<ItemDetails> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        store.corrections.unsetField(item, field)
        return corrected(store, item)
    }

    override fun linkItem(source: String, item: Long, itemRef: ItemRef): ResponseEntity<ItemDetails> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        val other =
            stores.withItem(itemRef.source, itemRef.item)
                ?: throw Refusal.NO_SUCH_WORK.refuse(
                    HttpStatus.BAD_REQUEST,
                    "There is no work ${itemRef.source}/${itemRef.item}",
                )
        refuseJoin(store, item, other, itemRef.item)
        stores.typeOf(source).links.link(ItemKey(source, item), ItemKey(itemRef.source, itemRef.item), Instant.now())
        workEvents.merged(ItemKey(source, item))
        return corrected(store, item)
    }

    override fun unlinkItem(
        source: String,
        item: Long,
        otherSource: String,
        otherItem: Long,
    ): ResponseEntity<ItemDetails> {
        val store = stores.withItem(source, item) ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        stores.typeOf(source).links.unlink(ItemKey(source, item), ItemKey(otherSource, otherItem), Instant.now())
        return corrected(store, item)
    }
}
