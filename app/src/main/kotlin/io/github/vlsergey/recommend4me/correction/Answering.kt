package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Answering::class.java)

/**
 * THE USER'S ANSWER ON A VALUE OF A WORK'S FACET, written as the marking of a work writes it — from the work's own
 * marking, from the screen of the pairings alike — and told: what learns of it learns anew in the background.
 */
@Component
class Answering(private val events: ApplicationEventPublisher) {

    /**
     * The answer [added] on the value [key] of the [facet] written, given by [saidBy] — an AI agent, none of the owner;
     * [name] kept of a value the site does not name. Of a facet of one value a value added takes the place of the
     * user's others; a character said one of the work's main ones is its secondary one no more, and the other way round
     * — its marks going with it.
     */
    fun write(
        store: SourceStore,
        item: Long,
        facet: String,
        key: String,
        added: Boolean,
        name: String? = null,
        saidBy: String? = null,
    ) {
        store.corrections.setFacet(item, facet, key, added, name, Instant.now(), saidBy)
        if (added && store.schema.facet(facet)?.single == true) {
            store.corrections
                .facetsOf(item)
                .filter { it.facet == facet && it.added && it.key != key }
                .forEach { store.corrections.unsetFacet(item, facet, it.key) }
        }
        UniverseFacet.otherCharacters(facet)
            ?.takeIf { added && key !in UniverseFacet.ORIGINAL_CHARACTERS }
            ?.let { other ->
                val answers = store.corrections.facetsOf(item)
                answers
                    .firstOrNull { it.facet == other && it.key == key && it.added }
                    ?.let { there ->
                        // Each answer as it was given: on an entry merged into the character, maybe (#158)
                        val here = answers.firstOrNull { it.facet == facet && it.key == key }?.stored ?: key
                        store.corrections.marks.move(item, other, there.stored, facet, here)
                        store.corrections.unsetFacet(item, other, key)
                    }
            }
    }

    /**
     * The answer [added] on the [tag] of the [facet] of tags written, given by [saidBy] — an AI agent, none of the
     * owner. A tag is no value of one alone, nor a character: nothing else of the work changes with it.
     */
    fun writeTag(store: SourceStore, item: Long, facet: String, tag: Long, added: Boolean, saidBy: String? = null) =
        store.corrections.setTag(item, facet, tag, added, Instant.now(), saidBy)

    /**
     * The answer [added] on the [value] of the [facet] an answer naming every field's values alike gives — the marking
     * of the works —: of a facet of tags, on its [tag], by its number.
     */
    fun writeMarked(store: SourceStore, item: Long, facet: String, value: String, tag: Long?, added: Boolean) =
        if (tag != null) writeTag(store, item, facet, tag, added) else write(store, item, facet, value, added)

    /** The answer on the [value] of the [facet] taken back — of a facet of tags, on its [tag], by its number. */
    fun unsetMarked(store: SourceStore, item: Long, facet: String, value: String, tag: Long?) =
        if (tag != null) store.corrections.unsetTag(item, facet, tag)
        else store.corrections.unsetFacet(item, facet, value)

    /** The [tag] refused when it is no tag of the dictionary: a model learnt of it would offer it to every work. */
    fun refuseNoTag(store: SourceStore, tag: Long) {
        if (!store.tags.exists(tag)) Refusal.NO_SUCH_TAG.notFound("No tag $tag")
    }

    /**
     * The tag a value of a facet of tags is named by in an answer that names every field's values alike — the marking
     * of the works —: its number; refused when the [key] is no number of a tag of the dictionary.
     */
    fun tagOf(store: SourceStore, key: String): Long =
        TagRepository.idOf(key)?.takeIf(store.tags::exists) ?: Refusal.NO_SUCH_TAG.notFound("No tag $key")

    /**
     * A tag the work has by a tag under it the user confirmed is not said to be not the work's: the answer on that one
     * is.
     */
    fun refuseImplied(store: SourceStore, item: Long, facet: String, key: String) {
        val hierarchy = store.hierarchies()[facet] ?: return
        val under = hierarchy.descendants(key)
        store.corrections
            .facetsOf(item)
            .firstOrNull { it.facet == facet && it.added && it.key in under }
            ?.let { held ->
                throw Refusal.TAG_IMPLIED.refuse(
                    HttpStatus.CONFLICT,
                    "$key is above ${held.key}, which the user confirmed of $item",
                    "tag" to (store.tags.stats.shown(Which.of(listOf(held.key)))[held.key] ?: held.key),
                )
            }
    }

    /**
     * A tag is not confirmed of a work under a tag above it the user said is not the work's (#48): it would have that
     * tag by this one and not have it at once, and the confirmation would be shown nowhere. The answer on that one is
     * taken back first.
     */
    fun refuseUnderRejected(store: SourceStore, item: Long, facet: String, key: String) {
        val hierarchy = store.hierarchies()[facet] ?: return
        val above = hierarchy.ancestors(key)
        store.corrections
            .facetsOf(item)
            .firstOrNull { it.facet == facet && !it.added && it.key in above }
            ?.let { rejected ->
                throw Refusal.TAG_UNDER_REJECTED.refuse(
                    HttpStatus.CONFLICT,
                    "$key is under ${rejected.key}, which the user said is not of $item",
                    "tag" to (store.tags.stats.shown(Which.of(listOf(rejected.key)))[rejected.key] ?: rejected.key),
                )
            }
    }

    /**
     * An answer on the work's [facets]: [change] written, and nothing else — nothing of the work read back. The models
     * of the facets, the search and the model of the grades read the user's answers: fitted, indexed and learnt anew in
     * the background ([WorkFieldChangeEvent]).
     */
    fun answered(store: SourceStore, item: Long, facets: Collection<String>, change: () -> Unit) {
        val started = System.currentTimeMillis()
        change()
        facets.forEach { events.publishEvent(WorkFieldChangeEvent(store.type, store.id, item, it)) }
        log.info(
            "{}: an answer on {} of {} written in {} ms",
            store.id,
            facets.joinToString(),
            item,
            System.currentTimeMillis() - started,
        )
    }
}
