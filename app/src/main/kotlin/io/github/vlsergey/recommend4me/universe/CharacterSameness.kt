package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterAnswersMerge
import io.github.vlsergey.recommend4me.character.CharacterChange
import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.character.CharacterRelated
import io.github.vlsergey.recommend4me.character.SameCharacterException
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CHOICE
import io.github.vlsergey.recommend4me.database.oneOf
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
 *
 * A VERSION OF A CHARACTER IS THAT CHARACTER (owner, 2026-12-10): of a film or a series, based on the character of the
 * original work ([UniverseCharacter.versionOf]) — merged into its original, the one entry it is a version of kept as a
 * character of the universes of the dictionary the entry is bound to, of this entry or another, itself a version of
 * none ([originalsOf]), many versions into one, never a chain — merged by the catalogue's word unless the user says
 * they are two, both characters kept ([CharacterMerging]): the version keeps its number and the answers given on it,
 * read as its original's, and parted again is what it was. Decided anew as an entry is bound or taken off too. A pair
 * of one character is one normalized character still, its answers moved: the plugins keep what they keep of a character
 * merged so by the one kept (#158).
 */
class CharacterSameness(private val db: DSLContext, private val entries: UniverseEntries) {

    /**
     * The entry every entry of the universe [key] is merged into decided anew — by the user's word on its pair, else by
     * the catalogue's; a version by the user's word on it, else into its original ([originalsOf]) —, of the entries
     * kept as characters; so of every other entry of the universes of the dictionary [key] is bound to, whose versions'
     * originals it may hold. The works of the universe told their characters changed when any is merged otherwise than
     * it was. The normalized characters merged so — of a pair the answers on them moved, of a version kept — for the
     * caller to tell.
     */
    fun decide(key: UniverseKey): List<CharacterChange> {
        val fandoms = FandomEntries(db)
        val near = (listOf(key) + fandoms.fandomsOf(key).flatMap(fandoms::of)).distinct()
        val scopes = near.associateWith { k -> (listOf(k) + fandoms.fandomsOf(k).flatMap(fandoms::of)).distinct() }
        val read = entries.ofUniverses(Which.of(scopes.values.flatten().distinct()))
        return near.flatMap { k -> decided(k, read[k].orEmpty(), scopes.getValue(k).flatMap { read[it].orEmpty() }) }
    }

    /**
     * The entry every one of the entries [kept] of the universe [key] is merged into decided anew, of the originals
     * among the entries of its universes of the dictionary [scope].
     */
    private fun decided(key: UniverseKey, kept: List<KeptEntry>, scope: List<KeptEntry>): List<CharacterChange> {
        val pairs = mainsOf(kept)
        val originals = originalsOf(kept, scope)
        val versions = versionMains(kept, originals, pairs.keys)
        val mains = pairs + versions
        val was = kept.mapNotNull { e -> e.same.main?.let { e.character.id to it } }.toMap()
        val wasOriginals = kept.mapNotNull { e -> e.same.original?.let { e.character.id to it } }.toMap()
        if (mains == was && originals == wasOriginals) return emptyList()
        // Of the entries merged before, the versions: merged into their original, of no pair
        val wasVersions = was.filter { (entry, main) -> main == wasOriginals[entry] && entry !in pairs }
        val c = UNIVERSE_CHARACTER
        return db.transactionResult { tx ->
            val t = tx.dsl()
            t.update(c)
                .setNull(c.MAIN_ID)
                .setNull(c.ORIGINAL_ID)
                .where(
                    c.CATALOGUE.eq(key.catalogue),
                    c.UNIVERSE_ID.eq(key.id),
                    c.MAIN_ID.isNotNull.or(c.ORIGINAL_ID.isNotNull),
                )
                .execute()
            originals.forEach { (version, original) ->
                t.update(c)
                    .set(c.ORIGINAL_ID, original)
                    .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.CHARACTER_ID.eq(version))
                    .execute()
            }
            mains.forEach { (other, main) ->
                t.update(c)
                    .set(c.MAIN_ID, main)
                    .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.CHARACTER_ID.eq(other))
                    .execute()
            }
            val changed =
                joined(t, key.catalogue, pairs, was - wasVersions.keys) +
                    related(t, key.catalogue, versions, wasVersions)
            // The works of the universes bound to the entry written anew in the index of the list: their characters
            DictionaryChanges(t)
                .values(
                    DictionaryKind.UNIVERSE,
                    FandomEntries(t).fandomsOf(key).map(FandomRepository::value),
                    Instant.now(),
                )
            changed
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
    ): List<CharacterChange> {
        val entries = CharacterEntries(t)
        entries.bind(catalogue, mains.keys + mains.values + was.keys + was.values)
        was.filter { (other, main) -> mains[other] != main }
            .keys
            .filter { !mergedElsewhere(t, catalogue, it) }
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
     * The characters of the versions of the [catalogue] merged into their originals' as they are merged now
     * ([versions]: the entry to its original), both kept ([CharacterMerging]) — the answers on each staying its own —,
     * and parted as they were and are no more ([was]), a version merged in another universe still merged; one made one
     * character with its original before the relation parted as then ([CharacterEntries.part]). The characters merged
     * and parted, with the works answered on them.
     */
    private fun related(
        t: DSLContext,
        catalogue: String,
        versions: Map<String, String>,
        was: Map<String, String>,
    ): List<CharacterChange> {
        val entries = CharacterEntries(t)
        val merging = CharacterMerging(t)
        val bound = entries.bind(catalogue, versions.keys + versions.values + was.keys + was.values)
        val parted =
            was.filter { (version, original) ->
                    versions[version] != original && !mergedElsewhere(t, catalogue, version)
                }
                .mapNotNull { (version, original) ->
                    val own = bound.getValue(version)
                    val into = bound.getValue(original)
                    when {
                        own == into -> null.also { entries.part(catalogue, version) }
                        merging.mainsOf(listOf(own))[own] != (merging.mainsOf(listOf(into))[into] ?: into) -> null
                        else -> merging.split(own)?.let { CharacterRelated(listOf(own)) }
                    }
                }
        val merged =
            versions
                .filter { (version, original) -> was[version] != original }
                .mapNotNull { (version, original) ->
                    val own = bound.getValue(version)
                    val main =
                        try {
                            merging.mainFor(own, bound.getValue(original))
                        } catch (_: SameCharacterException) {
                            // One character already, or the original merged into the version: nothing to merge
                            null
                        }
                    if (main == null || merging.mainsOf(listOf(own))[own] == main) null
                    else CharacterRelated(merging.merge(own, main))
                }
        return parted + merged
    }

    /**
     * The user's word on every version the entries of the character [number] are, as the user merges it into [main] —
     * one with its original when that is the original's character, two else — or parts it from the one it was merged
     * into ([main] null): two. So no reading of a universe merges again what the user parted, nor parts what the user
     * merged. The universes the words are of, to be decided anew ([decide]).
     */
    fun versionsSaid(number: Long, main: Long?): List<UniverseKey> {
        val keys = CharacterEntries(db).entriesOf(listOf(number))[number].orEmpty()
        val c = UNIVERSE_CHARACTER
        val versions =
            if (keys.isEmpty()) emptyList()
            else
                db.select(c.CATALOGUE, c.UNIVERSE_ID, c.CHARACTER_ID, c.ORIGINAL_ID)
                    .from(c)
                    .where(
                        WholeKeys.of(c.CATALOGUE, c.CHARACTER_ID, keys.groupBy({ it.catalogue }, { it.id })),
                        c.ORIGINAL_ID.isNotNull,
                    )
                    .fetch()
        val originals =
            versions
                .groupBy({ it.value1()!! }, { it.value4()!! })
                .flatMap { (catalogue, ids) ->
                    CharacterEntries(db).of(catalogue, ids).map { (id, n) -> UniverseKey(catalogue, id) to n }
                }
                .toMap()
        val mains = CharacterMerging(db).mainsOf(originals.values)
        val ch = UNIVERSE_CHARACTER_CHOICE
        return versions
            .map { r ->
                val catalogue = r.value1()!!
                val universe = r.value2()!!
                val character = r.value3()!!
                val original = r.value4()!!
                val of = originals[UniverseKey(catalogue, original)]
                val said = if (main != null && of != null && (mains[of] ?: of) == main) original else character
                db.insertInto(ch)
                    .set(ch.CATALOGUE, catalogue)
                    .set(ch.UNIVERSE_ID, universe)
                    .set(ch.CHARACTER_ID, character)
                    .set(ch.ORIGINAL_ID, said)
                    .onDuplicateKeyUpdate()
                    .set(ch.ORIGINAL_ID, said)
                    .execute()
                UniverseKey(catalogue, universe)
            }
            .distinct()
    }

    /** Whether the entry [character] of the [catalogue] is merged into another in any universe still. */
    private fun mergedElsewhere(t: DSLContext, catalogue: String, character: String): Boolean {
        val c = UNIVERSE_CHARACTER
        return t.fetchExists(c, c.CATALOGUE.eq(catalogue), c.CHARACTER_ID.eq(character), c.MAIN_ID.isNotNull)
    }

    /**
     * The user's word on the pair of one character the entry [character] of the universe [key] is of: [main] — either
     * of the two — is the character, the other merged into it; null, they are two characters. Refused
     * ([NoSuchElementException]) of an entry of no pair.
     */
    fun choose(key: UniverseKey, character: String, main: String?): List<CharacterChange> {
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
    fun reset(key: UniverseKey, character: String): List<CharacterChange> {
        val pair = pairOf(key, character).toList()
        val ch = UNIVERSE_CHARACTER_CHOICE
        db.transaction { tx ->
            val t = tx.dsl()
            t.update(ch)
                .setNull(ch.MAIN_ID)
                .where(ch.CATALOGUE.eq(key.catalogue), ch.UNIVERSE_ID.eq(key.id), ch.CHARACTER_ID.oneOf(pair))
                .execute()
            UniverseEntries.unsaid(t, key, pair)
        }
        return decide(key)
    }

    /**
     * The user's word on the version [character] of the universe [key] and its original: [one] character, the version
     * merged into the original, or two, each of its own; null takes the word back — the catalogue decides. Refused
     * ([NoSuchElementException]) of an entry that is no version of a character of the universe.
     */
    fun chooseVersion(key: UniverseKey, character: String, one: Boolean?): List<CharacterChange> {
        val c = UNIVERSE_CHARACTER
        val original =
            db.select(c.ORIGINAL_ID)
                .from(c)
                .where(c.CATALOGUE.eq(key.catalogue), c.UNIVERSE_ID.eq(key.id), c.CHARACTER_ID.eq(character))
                .fetchOne()
                ?.value1() ?: throw NoSuchElementException("${key.value}: $character is a version of no character")
        val said =
            when (one) {
                true -> original
                false -> character
                null -> null
            }
        val ch = UNIVERSE_CHARACTER_CHOICE
        db.insertInto(ch)
            .set(ch.CATALOGUE, key.catalogue)
            .set(ch.UNIVERSE_ID, key.id)
            .set(ch.CHARACTER_ID, character)
            .set(ch.ORIGINAL_ID, said)
            .onDuplicateKeyUpdate()
            .set(ch.ORIGINAL_ID, said)
            .execute()
        if (said == null) db.transaction { tx -> UniverseEntries.unsaid(tx.dsl(), key, listOf(character)) }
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
         * Of the [entries] of a universe kept as characters, each version of a character (owner, 2026-12-10: the
         * character of a film or a series based on the one of the original work is that character) to its original: the
         * one entry the catalogue says it is a version of ([SameEntry.versionOf]), kept as a character among the
         * entries of its universes of the dictionary [scope] and itself a version of none — never a chain: a version of
         * two is of none, and a version of a version merges into neither, each a character of its own. Before this rule
         * an item based on two characters (Amalgam's Super-Soldier, of Superman and of Captain America) made the two
         * one.
         */
        fun originalsOf(entries: List<KeptEntry>, scope: List<KeptEntry>): Map<String, String> {
            val kept = scope.filter { it.included }.associateBy { it.character.id }
            fun originalOf(e: KeptEntry): String? = e.same.versionOf.singleOrNull()?.takeIf { it != e.character.id }
            return entries
                .filter { it.included }
                .mapNotNull { e ->
                    val original = originalOf(e)?.let(kept::get) ?: return@mapNotNull null
                    if (originalOf(original) != null) null else e.character.id to original.character.id
                }
                .toMap()
        }

        /**
         * Of the [entries] of a universe, each version merged into its original ([originals]) — by the catalogue's word
         * as by the user's, both characters kept ([io.github.vlsergey.recommend4me.character.CharacterMerging]; owner,
         * 2026-12-10) — but one the user said is a character of its own, and one of a pair of one character merged into
         * its other entry ([paired]).
         */
        fun versionMains(
            entries: List<KeptEntry>,
            originals: Map<String, String>,
            paired: Set<String>,
        ): Map<String, String> {
            val byId = entries.associateBy { it.character.id }
            return originals.filter { (version, _) ->
                version !in paired && byId[version]?.same?.originalChosen != version
            }
        }

        /**
         * The entries of the [universes] read together, of every main one the names of the entries merged into it — of
         * whichever of them — following its own: by any of them a work's character is found.
         */
        fun withMergedNames(universes: Map<UniverseKey, List<KeptEntry>>): Map<UniverseKey, List<KeptEntry>> {
            val merged = universes.values.flatten().filter { it.shownAs != null }.groupBy { it.shownAs!! }
            if (merged.isEmpty()) return universes
            return universes.mapValues { (_, entries) ->
                entries.map { e ->
                    val others = merged[e.character.id] ?: return@map e
                    KeptEntry(
                        others.distinctBy { it.character.id }.fold(e.character, ::withNamesOf),
                        e.included,
                        e.choice,
                        e.localName,
                        e.same,
                        e.number,
                        e.main,
                        e.mergedInto,
                    )
                }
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
