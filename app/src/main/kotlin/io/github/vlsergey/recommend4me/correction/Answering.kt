package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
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
     * user's others.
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
        // A value of a facet answered on by its word is a word ([CorrectionRepository.setFacet])
        val value = ValueKey.Word(key)
        if (added && store.schema.facet(facet)?.single == true) {
            store.corrections
                .facetsOf(item)
                .filter { it.facet == facet && it.added && it.key != value }
                .forEach { store.corrections.unsetFacet(item, facet, it.key.text) }
        }
    }

    /**
     * The answer [added] on the normative [value] of the [facet] — a tag, a universe, a character, a pairing, by its
     * number — written, given by [saidBy] — an AI agent, none of the owner. None is a value of a facet of one alone; a
     * character said one of the work's main ones is its secondary one no more, and the other way round — its marks
     * going with it —, an original character aside: they are many persons.
     */
    fun writeNormative(
        store: SourceStore,
        item: Long,
        facet: String,
        value: ValueKey,
        added: Boolean,
        saidBy: String? = null,
    ) {
        store.corrections.setNormative(item, facet, value, added, Instant.now(), saidBy)
        val character = value.character?.takeIf { added && it.toString() !in UniverseFacet.ORIGINAL_CHARACTERS }
        val other = UniverseFacet.otherCharacters(facet)
        if (character == null || other == null) return
        val there = store.corrections.facetsOf(item).any { it.facet == other && it.key == value && it.added }
        if (there) {
            store.corrections.marks.move(item, other, value.text, facet, value.text)
            store.corrections.unsetNormative(item, other, value)
        }
    }

    /**
     * The answer [added] on the [value] of the [facet] an answer naming every field's values alike gives — the marking
     * of the works —: of a facet of normative values, on its [normative] value, by its number.
     */
    fun writeMarked(
        store: SourceStore,
        item: Long,
        facet: String,
        value: String,
        normative: ValueKey?,
        added: Boolean,
    ) =
        if (normative != null) writeNormative(store, item, facet, normative, added)
        else write(store, item, facet, value, added)

    /** The answer on the [value] of the [facet] taken back — of a facet of normative values, on its [normative] one. */
    fun unsetMarked(store: SourceStore, item: Long, facet: String, value: String, normative: ValueKey?) =
        if (normative != null) store.corrections.unsetNormative(item, facet, normative)
        else store.corrections.unsetFacet(item, facet, value)

    /**
     * The normative [value] refused when it is none of its dictionary — a tag of the tags, a normalized fandom of the
     * universes, a normalized character of the characters and of the pairings: a model learnt of it would offer it to
     * every work.
     */
    fun refuseNoValue(store: SourceStore, value: ValueKey) {
        val characters = listOfNotNull(value.character) + value.pairing?.toList().orEmpty()
        if (characters.isNotEmpty()) {
            val known = store.characters.existing(characters)
            characters.firstOrNull { it !in known }?.let { Refusal.NO_SUCH_CHARACTER.notFound("No character $it") }
        }
        value.tag?.let { if (!store.tags.exists(it)) Refusal.NO_SUCH_TAG.notFound("No tag $it") }
        value.universe?.let {
            if (!store.tags.sorts.universeExists(it)) Refusal.NO_SUCH_UNIVERSE.notFound("No universe $it")
        }
    }

    /**
     * The normative value a value of the [facet] is named by in an answer that names every field's values alike — the
     * marking of the works —: of the tags a tag, of the universes a universe, of the characters a character, of the
     * pairings a pairing, by its number, refused when the [key] is none of its dictionary; null of a facet of words.
     */
    fun normativeOf(store: SourceStore, facet: String, key: String): ValueKey? {
        val kind = store.kinds.of(facet)
        if (kind == ValueKind.WORD) return null
        val value =
            kind.read(key)
                ?: when (kind) {
                    ValueKind.TAG -> Refusal.NO_SUCH_TAG.notFound("No tag $key")
                    ValueKind.UNIVERSE -> Refusal.NO_SUCH_UNIVERSE.notFound("No universe $key")
                    else -> Refusal.NO_SUCH_CHARACTER.notFound("No character $key")
                }
        refuseNoValue(store, value)
        return value
    }

    /**
     * A tag the work has by a tag under it the user confirmed is not said to be not the work's: the answer on that one
     * is.
     */
    fun refuseImplied(store: SourceStore, item: Long, facet: String, tag: Long) {
        val hierarchy = store.hierarchies()[facet] ?: return
        val under = hierarchy.descendants(tag)
        store.corrections
            .facetsOf(item)
            .firstOrNull { it.facet == facet && it.added && it.key.tag in under }
            ?.let { held ->
                throw Refusal.TAG_IMPLIED.refuse(
                    HttpStatus.CONFLICT,
                    "$tag is above ${held.key}, which the user confirmed of $item",
                    "tag" to shownTag(store, held.key),
                )
            }
    }

    /** The tag [key] as the user and every site name it. */
    fun shownTag(store: SourceStore, key: ValueKey): String =
        store.tags.stats.shown(Which.of(listOf(key.text)))[key.text] ?: key.text

    /**
     * A tag is not confirmed of a work under a tag above it the user said is not the work's (#48): it would have that
     * tag by this one and not have it at once, and the confirmation would be shown nowhere. The answer on that one is
     * taken back first.
     */
    fun refuseUnderRejected(store: SourceStore, item: Long, facet: String, tag: Long) {
        val hierarchy = store.hierarchies()[facet] ?: return
        val above = hierarchy.ancestors(tag)
        store.corrections
            .facetsOf(item)
            .firstOrNull { it.facet == facet && !it.added && it.key.tag in above }
            ?.let { rejected ->
                throw Refusal.TAG_UNDER_REJECTED.refuse(
                    HttpStatus.CONFLICT,
                    "$tag is under ${rejected.key}, which the user said is not of $item",
                    "tag" to shownTag(store, rejected.key),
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
        facets.forEach { events.publishEvent(WorkFieldChangeEvent(store.type, store.id, listOf(item), it)) }
        log.info(
            "{}: an answer on {} of {} written in {} ms",
            store.id,
            facets.joinToString(),
            item,
            System.currentTimeMillis() - started,
        )
    }
}
