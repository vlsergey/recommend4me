package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.model.CharacterMark as ShownMark
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import java.time.Instant
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/**
 * THE MARKS OF A CHARACTER IN A WORK, set and taken back (docs/tagging.md, section 2a): of a character the work has by
 * an answer, a normative tag of the group of the characters each — "Драко (омега)", "Гарри (девушка)" — with who set
 * it. A mark brings its tag to the work by the hierarchy, as a tag under it answered would ([MarkedTags]); nothing more
 * is computed of it: the models of the facets read the marks as features of the work.
 */
@Component
class CharacterMarking {

    /**
     * The owner's mark [tag] of the [character] of the [facet] of the work of the [item] set ([marked]) or taken back —
     * set, an agent's mark the owner's. A character the work has not by an answer is answered as the work's first, as
     * the owner's.
     */
    fun markByOwner(store: SourceStore, item: Long, facet: String, character: String, tag: String, marked: Boolean) {
        if (facet !in UniverseFacet.CHARACTER_FACETS) throw noCharacter(item, character)
        val id = tagOf(store, tag)
        val answer = store.corrections.facetsOf(item).firstOrNull { it.facet == facet && it.key.text == character }
        // Of the answer as it was given: on an entry merged into the character, maybe (#158)
        val given = answer?.stored?.text ?: character
        if (!marked) {
            store.corrections.marks.unset(item, facet, given, id)
            return
        }
        if (answer?.added != true)
            store.corrections.setFacet(item, facet, character, true, answer?.name, Instant.now(), null)
        store.corrections.marks.set(item, facet, given, id, null, Instant.now())
    }

    /**
     * The marks the AI agents set on the [character] of the work of the [item] made [tags], said by [saidBy]: an
     * agent's mark not among them taken back, the owner's left as they are. Refused of a character the work has not by
     * an answer of either facet of the characters, and of a tag not of the group of the characters, nothing changed
     * then. The facet the character is answered in, and its marks after, every one's.
     */
    fun markByAgent(
        store: SourceStore,
        item: Long,
        character: String,
        tags: Collection<String>,
        saidBy: String,
    ): Marked {
        val answer =
            store.corrections.facetsOf(item).firstOrNull {
                it.facet in UniverseFacet.CHARACTER_FACETS && it.key.text == character && it.added
            } ?: throw noCharacter(item, character)
        val facet = answer.facet
        val ids = tags.distinct().map { tagOf(store, it) }
        val now = Instant.now()
        val own = store.corrections.marks.of(item).filter { it.facet == facet && it.character == character }
        val owners = own.filter { it.saidBy == null }.map { it.tag }.toSet()
        // Set and taken back on the answer as it was given: on an entry merged into the character, maybe (#158)
        own.filter { it.saidBy != null && it.tag !in ids }
            .forEach { store.corrections.marks.unset(item, facet, answer.stored.text, it.tag) }
        ids.filter { it !in owners }
            .forEach { store.corrections.marks.set(item, facet, answer.stored.text, it, saidBy, now) }
        return Marked(facet, store.corrections.marks.of(item).filter { it.character == character })
    }

    /** The [marks] of a character answered in the [facet] of the characters. */
    class Marked(val facet: String, val marks: List<CharacterMark>)

    /** The tag [key] of a mark: refused of no such tag, and of one not of the group of the characters. */
    private fun tagOf(store: SourceStore, key: String): Long {
        val id = TagRepository.idOf(key)?.takeIf(store.tags::exists) ?: Refusal.NO_SUCH_TAG.notFound("No tag $key")
        val group = store.tags.sorts.of(Which.of(listOf(id)))[id]?.group
        if (group != TagGroupKey.CHARACTERS.value)
            throw Refusal.MARK_NOT_OF_CHARACTERS.refuse(
                HttpStatus.CONFLICT,
                "The tag $key is of the group $group, not of the characters: no mark of a character",
                "tag" to (store.tags.stats.shown(Which.of(listOf(key)))[key] ?: key),
            )
        return id
    }

    private fun noCharacter(item: Long, character: String) =
        Refusal.MARK_OF_NO_CHARACTER.refuse(
            HttpStatus.CONFLICT,
            "The work of $item has not the character $character by an answer: it carries no marks",
        )

    companion object {
        /**
         * The [marks] of the work's characters as the screen shows them ([ShownMarks]), each with the names of its tag
         * and its character.
         */
        fun shown(store: SourceStore, marks: List<CharacterMark>): ShownMarks {
            if (marks.isEmpty()) return ShownMarks(emptyMap(), emptySet())
            val tags = store.tags.stats.shown(Which.of(marks.map { TagRepository.key(it.tag) }.distinct()))
            val characters = store.names(UniverseFacets.CHARACTERS, marks.map { it.character }.distinct())
            val byCharacter =
                marks.groupBy({ it.character }) {
                    val tag = TagRepository.key(it.tag)
                    ShownMark(
                        character = it.character,
                        characterName = characters[it.character] ?: it.character,
                        tag = tag,
                        name = tags[tag] ?: tag,
                        saidBy = it.saidBy,
                    )
                }
            return ShownMarks(byCharacter, marks.map { it.facet to it.character }.toSet())
        }
    }
}

/**
 * The marks of a work's characters as they are shown by its values ([of]): a character's own in the facet it is
 * answered in, and of a pairing those of its two members, the first member's first.
 */
class ShownMarks(
    private val byCharacter: Map<String, List<ShownMark>>,
    private val answered: Set<Pair<String, String>>,
) {
    /** The marks shown by the value [key] of the [facet]; none of a value of no marks. */
    fun of(facet: String, key: String): List<ShownMark>? =
        if ((facet to key) in answered) byCharacter[key]
        else if (facet != UniverseFacets.PAIRINGS) null
        else
            UniverseFacet.members(key)?.let { (a, b) ->
                (byCharacter[a].orEmpty() + byCharacter[b].orEmpty()).takeIf { it.isNotEmpty() }
            }
}

/**
 * THE TAGS THE MARKS OF THE CHARACTERS BRING TO A WORK: a mark's tag is the work's as a tag under it answered would
 * make it — with every tag above it, by the hierarchy —, in the source's facet of the tags: answers on it as the
 * hierarchy reads them ([io.github.vlsergey.recommend4me.tag.TagHierarchy]), never shown as answers of their own.
 */
object MarkedTags {
    /** The tags of the [marks] as answers on the facet of the tags of the [store]; none of a source with none. */
    fun answers(store: SourceStore, marks: List<CharacterMark>): List<FacetCorrection> {
        val facet = store.tagFacets.firstOrNull() ?: return emptyList()
        return marks
            .distinctBy { it.itemId to it.tag }
            .map {
                FacetCorrection(it.itemId, facet, ValueKey.Tag(it.tag), true, null, it.saidBy)
            }
    }
}
