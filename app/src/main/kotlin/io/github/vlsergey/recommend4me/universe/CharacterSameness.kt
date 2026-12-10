package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterAnswersMerge
import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterMerged
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CHOICE
import io.github.vlsergey.recommend4me.draft.DictionaryChanges
import io.github.vlsergey.recommend4me.draft.DictionaryKind
import java.time.Instant
import org.jooq.DSLContext

/**
 * ONE CHARACTER IN TWO ENTRIES OF A UNIVERSE (#158; owner, 2026-12-09): a hero and the person behind the mask, a
 * pseudonym and its bearer, a form and the one taking it — two entries the catalogue says are the same
 * ([UniverseCharacter.sameAs]), each the other's only such entry within the universe, both kept as characters — are one
 * character, shown as the one the catalogue tells the real name ([UniverseCharacter.realName]), the other merged into
 * it, one normalized character ([CharacterEntries]); of two the catalogue cannot tell apart, the user says which, or
 * that they are two. The user's word on a pair comes first, at every reading of the universe anew. What is decided is
 * kept with the entries (universe_character.main_id): decided anew as the universe's characters are read, as the user's
 * words on its classes, its entries or a pair change — never at a reading of a work.
 */
class CharacterSameness(private val db: DSLContext, private val entries: UniverseEntries) {

    /**
     * The entry every entry of the universe [key] is merged into decided anew — by the user's word on its pair, else by
     * the catalogue's —, of the entries kept as characters; the works of the universe told their characters changed
     * when any is merged otherwise than it was. The normalized characters merged so, the answers on them moved — for
     * the caller to tell.
     */
    fun decide(key: UniverseKey): List<CharacterMerged> {
        val kept = entries.of(key.catalogue, key.id)
        val mains = mainsOf(kept)
        val was = kept.mapNotNull { e -> e.same.main?.let { e.character.id to it } }.toMap()
        if (mains == was) return emptyList()
        val c = UNIVERSE_CHARACTER
        return db.transactionResult { tx ->
            val t = tx.dsl()
            t.update(c)
                .setNull(c.MAIN_ID)
                .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.MAIN_ID.isNotNull)
                .execute()
            mains.forEach { (other, main) ->
                t.update(c)
                    .set(c.MAIN_ID, main)
                    .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.CHARACTER_ID.eq(other))
                    .execute()
            }
            val merged = joined(t, key.catalogue, mains, was)
            // The works of the universes bound to the entry written anew in the index of the list: their characters
            DictionaryChanges(t)
                .values(
                    DictionaryKind.UNIVERSE,
                    FandomEntries(t).fandomsOf(key).map(FandomRepository::value),
                    Instant.now(),
                )
            merged
        }
    }

    /**
     * The normalized characters of the entries of the [catalogue] joined as their entries are merged now ([mains]: the
     * entry to the one it is merged into) — of two, the one of the entry merged into kept — and parted as they were and
     * are no more ([was]), an entry merged in another universe still one character: the entry merged gets a character
     * of its own, what was said of the two staying with the one it was merged into. The characters merged, the answers
     * on them moved to the one kept ([CharacterAnswersMerge]).
     */
    private fun joined(
        t: DSLContext,
        catalogue: String,
        mains: Map<String, String>,
        was: Map<String, String>,
    ): List<CharacterMerged> {
        val entries = CharacterEntries(t)
        entries.bind(catalogue, mains.keys + mains.values + was.keys + was.values)
        val c = UNIVERSE_CHARACTER
        was.filter { (other, main) -> mains[other] != main }
            .keys
            .filter { other ->
                !t.fetchExists(c, c.CATALOGUE.eq(catalogue), c.CHARACTER_ID.eq(other), c.MAIN_ID.isNotNull)
            }
            .forEach { entries.part(catalogue, it) }
        return mains.mapNotNull { (other, main) ->
            val bound = entries.of(catalogue, listOf(other, main))
            val from = bound.getValue(other)
            val into = bound.getValue(main)
            if (from == into) return@mapNotNull null
            entries.merge(from, into)
            CharacterAnswersMerge.merged(t, from, into)
        }
    }

    /**
     * The user's word on the pair of one character the entry [character] of the universe [key] is of: [main] — either
     * of the two — is the character, the other merged into it; null, they are two characters. Refused
     * ([NoSuchElementException]) of an entry of no pair.
     */
    fun choose(key: UniverseKey, character: String, main: String?): List<CharacterMerged> {
        val (a, b) = pairOf(key, character)
        val words =
            if (main == null) mapOf(a to a, b to b)
            else if (main == a || main == b) mapOf(a to main, b to main)
            else throw NoSuchElementException("${key.value}: $main is neither $a nor $b")
        val ch = UNIVERSE_CHARACTER_CHOICE
        db.transaction { tx ->
            val t = tx.dsl()
            words.forEach { (entry, said) ->
                t.insertInto(ch)
                    .set(ch.CATALOGUE, key.catalogue)
                    .set(ch.UNIVERSE_ID, key.id)
                    .set(ch.CHARACTER_ID, entry)
                    .set(ch.MAIN_ID, said)
                    .onDuplicateKeyUpdate()
                    .set(ch.MAIN_ID, said)
                    .execute()
            }
        }
        return decide(key)
    }

    /** The user's word on the pair of the entry [character] of the universe [key] taken back: the catalogue decides. */
    fun reset(key: UniverseKey, character: String): List<CharacterMerged> {
        val pair = pairOf(key, character).toList()
        val ch = UNIVERSE_CHARACTER_CHOICE
        db.transaction { tx ->
            val t = tx.dsl()
            t.update(ch)
                .setNull(ch.MAIN_ID)
                .where(ch.CATALOGUE.eq(key.catalogue), ch.UNIVERSE_ID.eq(key.id), ch.CHARACTER_ID.`in`(pair))
                .execute()
            UniverseEntries.unsaid(t, key, pair)
        }
        return decide(key)
    }

    /** The entry [character] of the universe [key] and the one it is one character with, by the catalogue's word. */
    private fun pairOf(key: UniverseKey, character: String): Pair<String, String> {
        val c = UNIVERSE_CHARACTER
        val other =
            db.select(c.SAME_AS)
                .from(c)
                .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.CHARACTER_ID.eq(character))
                .fetchOne()
                ?.value1() ?: throw NoSuchElementException("${key.value}: $character is of no pair of one character")
        return character to other
    }

    companion object {
        /**
         * Of the [characters] the catalogue gives a universe, each that is the same as one other of them alone, and
         * that one the same as it alone: id to the other's id. The catalogue's word is taken either way.
         */
        fun pairs(characters: List<UniverseCharacter>): Map<String, String> {
            val ids = characters.map { it.id }.toSet()
            val same = HashMap<String, MutableSet<String>>()
            characters.forEach { c ->
                c.sameAs
                    .filter { it in ids && it != c.id }
                    .forEach { other ->
                        same.getOrPut(c.id) { HashSet() } += other
                        same.getOrPut(other) { HashSet() } += c.id
                    }
            }
            return same
                .mapNotNull { (id, others) ->
                    others.singleOrNull()?.takeIf { same[it]?.singleOrNull() == id }?.let { id to it }
                }
                .toMap()
        }

        /**
         * Of the [entries] of a universe, each merged into another: id to the main one's. A pair is of two entries kept
         * as characters, each the other's ([SameEntry.sameAs]); its main one is the user's word, else the one of the
         * greater real name — none of equal ones, nor of two the user said are two.
         */
        fun mainsOf(entries: List<KeptEntry>): Map<String, String> {
            val byId = entries.associateBy { it.character.id }
            val out = HashMap<String, String>()
            entries.forEach { a ->
                val b = a.same.sameAs?.let(byId::get) ?: return@forEach
                if (b.same.sameAs != a.character.id || !a.included || !b.included) return@forEach
                if (a.character.id > b.character.id) return@forEach
                val main = chosen(a, b) ?: byCatalogue(a, b) ?: return@forEach
                out[if (main == a) b.character.id else a.character.id] = main.character.id
            }
            return out
        }

        /**
         * The main one of the pair [a] and [b] by the user's word: the one either names; none of none, nor of two each
         * naming itself — two characters.
         */
        private fun chosen(a: KeptEntry, b: KeptEntry): KeptEntry? {
            val ofA = a.same.chosen
            val ofB = b.same.chosen
            return when {
                ofA == b.character.id || ofB == b.character.id && ofA == null -> b
                ofB == a.character.id || ofA == a.character.id && ofB == null -> a
                else -> null
            }
        }

        /**
         * The main one of the pair [a] and [b] by the catalogue: of the greater real name; none when the user parted
         * them.
         */
        private fun byCatalogue(a: KeptEntry, b: KeptEntry): KeptEntry? =
            when {
                a.same.chosen != null || b.same.chosen != null -> null
                a.same.realName > b.same.realName -> a
                b.same.realName > a.same.realName -> b
                else -> null
            }

        /**
         * The [entries] of a universe, of every main one the names of the entries merged into it following its own: by
         * any of them a work's character is found.
         */
        fun withMergedNames(entries: List<KeptEntry>): List<KeptEntry> {
            val merged = entries.filter { it.same.main != null }.groupBy { it.same.main!! }
            if (merged.isEmpty()) return entries
            return entries.map { e ->
                val others = merged[e.character.id] ?: return@map e
                KeptEntry(
                    others.fold(e.character, ::withNamesOf),
                    e.included,
                    e.choice,
                    e.localName,
                    e.same,
                    e.number,
                )
            }
        }

        /** The [main] character with the names of the [other] entry merged into it after its own, by language. */
        private fun withNamesOf(main: UniverseCharacter, other: KeptEntry): UniverseCharacter {
            val o = other.character
            val first = main.languages.first()
            val aliases = LinkedHashMap(main.aliases.mapValues { it.value.toMutableList() })
            o.languages.forEach { lang ->
                val names = listOfNotNull(o.labels[lang]) + o.aliases[lang].orEmpty()
                if (names.isNotEmpty())
                    aliases.getOrPut(if (lang in main.languages) lang else first) { ArrayList() } += names
            }
            return UniverseCharacter(
                main.id,
                main.labels,
                aliases.mapValues { it.value.distinct() },
                main.descriptions,
                main.url,
                main.languages,
                main.classes,
                main.sex,
                main.properties,
            )
        }
    }
}
