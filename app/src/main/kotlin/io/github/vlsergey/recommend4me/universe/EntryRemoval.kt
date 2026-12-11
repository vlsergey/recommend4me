package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/** What taking an entry of a catalogue out of the dictionary takes with it, as the user is told before. */
data class EntryLoss(
    /** Its characters no other entry has: they go. */
    val characters: Int,
    /** Its characters another entry has: they stay, with it. */
    val elsewhere: Int,
    /** The user's answers — ✓, ✕, "?" — on the characters going and on the pairings of any of them. */
    val answers: Int,
    /** The works those answers are of. */
    val works: Int,
    /** The names the user gave the entry and its characters going. */
    val names: Int,
    /** The user's words on which of its classes and characters are kept. */
    val choices: Int,
)

/**
 * TAKING AN ENTRY OF A CATALOGUE OUT OF THE DICTIONARY, AS THE USER SAW IT FIRST (#38; owner, 2026-12-04: "I fear
 * permission to delete blindly may lead to some global problem — a separate request showing how many characters will be
 * deleted, how many works touched"): the database deletes nothing by itself; what goes is counted for the user ([loss])
 * and deleted by its keys ([remove]) — the entry's own rows ([EntryRows]), the user's answers on its characters no
 * other entry has and on the pairings of them ([EntryAnswers]), and the names the user gave the entry and them
 * ([names], in the user's preferences).
 */
class EntryRemoval(private val db: DSLContext, private val names: DictionaryNames) {

    /** What removing the entry [key] would take. */
    fun loss(key: UniverseKey): EntryLoss {
        val all = charactersOf(key)
        val going = goingOf(key, all)
        val answered = EntryAnswers.worksOf(db, CharacterEntries(db).orphanedBy(key.catalogue, going))
        return EntryLoss(
            characters = going.size,
            elsewhere = all.size - going.size,
            answers = answered.size,
            works = answered.toSet().size,
            names = namedOf(key, going).size,
            choices = EntryRows.choicesOf(db, key),
        )
    }

    /**
     * The entry [key] removed with all it takes; the items of the works whose answers went, by their sources: what they
     * are drafted of is no more.
     */
    fun remove(key: UniverseKey): Map<String, List<Long>> {
        val going = goingOf(key, charactersOf(key))
        val works = db.transactionResult { c ->
            val t = c.dsl()
            // The answers on the characters of no other entry, and those characters with the names the user gave them
            val characters = CharacterEntries(t)
            EntryAnswers.drop(t, characters.orphanedBy(key.catalogue, going)).also {
                EntryRows.drop(t, key)
                characters.drop(key.catalogue, going)
            }
        }
        if (names.localNames(Which.of(listOf(key.value))).isNotEmpty())
            names.setLocalName(key.catalogue, key.id, null, Instant.now())
        return itemsOf(works)
    }

    /** Every character of the entry [key]. */
    private fun charactersOf(key: UniverseKey): List<String> =
        db.select(UNIVERSE_CHARACTER.CHARACTER_ID)
            .from(UNIVERSE_CHARACTER)
            .where(UNIVERSE_CHARACTER.CATALOGUE.eq(key.catalogue), UNIVERSE_CHARACTER.UNIVERSE_ID.eq(key.id))
            .fetch { it.value1()!! }

    /** Of the characters [all] of the entry [key], those no other entry has: by the index of the characters. */
    private fun goingOf(key: UniverseKey, all: List<String>): List<String> {
        val c = UNIVERSE_CHARACTER
        val kept =
            all.chunked(CHUNK).flatMapTo(HashSet()) { chunk ->
                db.selectDistinct(c.CHARACTER_ID)
                    .from(c)
                    .where(c.CATALOGUE.eq(key.catalogue), c.CHARACTER_ID.oneOf(chunk), c.UNIVERSE_ID.ne(key.id))
                    .fetch { it.value1()!! }
            }
        return all.filter { it !in kept }
    }

    /** Of the entry [key] and its characters [going], the values of those the user gave a name. */
    private fun namedOf(key: UniverseKey, going: List<String>): Set<String> =
        names.localNames(Which.of(listOf(key.value))).keys +
            names.characterLocalNames(Which.of(going.map { UniverseFacet.valueOf(key.catalogue, it) })).keys

    /** The items of the normalized [works], by their sources: by the index of the works. */
    private fun itemsOf(works: Set<Long>): Map<String, List<Long>> =
        works
            .chunked(CHUNK)
            .flatMap { chunk ->
                db.select(SITE_WORK.SOURCE, SITE_WORK.ITEM)
                    .from(SITE_WORK)
                    .where(SITE_WORK.NORMALIZED.oneOf(chunk))
                    .fetch { it.value1()!! to it.value2()!! }
            }
            .groupBy({ it.first }, { it.second })

    private companion object {
        /** The keys a query asks for at most. */
        const val CHUNK = 500
    }
}
