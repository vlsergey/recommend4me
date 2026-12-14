package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.draft.DictionaryChanges
import io.github.vlsergey.recommend4me.draft.DictionaryKind
import io.github.vlsergey.recommend4me.draft.DraftDictionary
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseRepository
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.time.Instant
import org.jooq.DSLContext
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(CharacterRelations::class.java)

/**
 * What merging the [character] into another would do: it goes into [main] — the one [asked] for, or of one merged into
 * another already that one (then [asked] is told) —, the characters merged into it ([carried]) going with it, the
 * answers of [works] works read as answers on [main].
 */
class MergePreview(val character: Long, val main: Long, val asked: Long?, val carried: List<Long>, val works: Int)

/**
 * THE USER'S AND THE AGENTS' WORD THAT TWO CHARACTERS ARE ONE, OR TWO AGAIN (owner, 2026-12-10: "a way to merge and
 * split the characters through the UI is needed"): a character merged into another, both kept ([CharacterMerging]), or
 * parted from it — shown first what a merge would do. A version of a character the user merges into its original is one
 * with it by the user's word, into another or parted two: no reading of its universe undoes it
 * ([io.github.vlsergey.recommend4me.universe.CharacterSameness.versionsSaid]). Told once kept ([CharacterMerges]): the
 * works answered on the characters read anew, the models refitted, the works of their universes written anew in the
 * list.
 */
@Service
class CharacterRelations(
    private val databases: Databases,
    private val stores: Stores,
    private val merges: CharacterMerges,
) {
    private val db: DSLContext
        get() = databases.dictionaries.dsl

    private fun dictionary(): UniverseRepository = stores.withUniverses().first().universes

    /** What merging the [character] into [asked] would do; nothing changed. */
    fun preview(character: Long, asked: Long): MergePreview {
        val merging = CharacterMerging(db)
        val main = mainOf(merging, character, asked)
        val carried = merging.absorbedOf(listOf(character))[character].orEmpty()
        val works = CharacterAnswersMerge.answeredOn(db, listOf(character) + carried).size
        return MergePreview(character, main, asked.takeIf { it != main }, carried, works)
    }

    /** The [character] merged into [asked] — into the one that one is merged into, of one merged —: that main one. */
    fun merge(character: Long, asked: Long): Long {
        val dictionary = dictionary()
        val (main, related) =
            db.transactionResult { tx ->
                val t = tx.dsl()
                val merging = CharacterMerging(t)
                val main = mainOf(merging, character, asked)
                val moved = merging.merge(character, main)
                changedUniverses(t, moved + main)
                main to CharacterAnswersMerge.related(t, moved)
            }
        log.info("The character {} merged into {}, with {}", character, main, related.characters - character)
        val decided = dictionary.sameness.versionsSaid(character, main).flatMap(dictionary.sameness::decide)
        merges.told(listOf(related) + decided)
        return main
    }

    /** The [character] parted from the one it is merged into. Refused of one merged into none. */
    fun split(character: Long) {
        val dictionary = dictionary()
        val related = db.transactionResult { tx ->
            val t = tx.dsl()
            val main =
                CharacterMerging(t).split(character)
                    ?: Refusal.NO_SUCH_CHARACTER.notFound("No character $character merged into another")
            changedUniverses(t, listOf(character, main))
            // The universes are those of the main one: a character merged has no row of its own while it is
            val answered = CharacterAnswersMerge.related(t, listOf(character))
            log.info("The character {} parted from {}", character, main)
            CharacterRelated(listOf(character, main), answered.items)
        }
        val decided = dictionary.sameness.versionsSaid(character, null).flatMap(dictionary.sameness::decide)
        merges.told(listOf(related) + decided)
    }

    /**
     * The character [character] is to be merged into, asked [asked] ([CharacterMerging.mainFor]): refused of no such
     * character, and of one it would be merged into itself so.
     */
    private fun mainOf(merging: CharacterMerging, character: Long, asked: Long): Long =
        try {
            merging.mainFor(character, asked)
        } catch (e: SameCharacterException) {
            throw Refusal.CHARACTER_MERGED_INTO_ITSELF.refuse(HttpStatus.CONFLICT, e.message.orEmpty()).apply {
                initCause(e)
            }
        } ?: Refusal.NO_SUCH_CHARACTER.notFound("No character $character or $asked")

    /**
     * The universes the [characters] are of changed ([DictionaryChanges]): the works drafted of them written anew in
     * the index of the list.
     */
    private fun changedUniverses(t: DSLContext, characters: Collection<Long>) {
        val universes = DraftDictionary(t).universesOfCharacters(characters).values.flatten().distinct()
        DictionaryChanges(t).values(DictionaryKind.UNIVERSE, universes.map(FandomRepository::value), Instant.now())
    }
}
