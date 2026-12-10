package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterNames
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.CHARACTER_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.preferences.CatalogueEntity
import io.github.vlsergey.recommend4me.preferences.CatalogueRenameRepository
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.decode
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.decodeAll
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE NAMES AND THE DESCRIPTIONS THE DICTIONARY SHOWS ITS UNIVERSES AND CHARACTERS BY: the name the user gave one, else
 * the catalogue's in the first of the user's languages that has it — the names the user gives in the user's
 * preferences, the catalogue's in the dictionaries.
 */
class DictionaryNames
internal constructor(
    private val db: DSLContext,
    /** The user's languages: the texts are shown in the first of them that has one. */
    private val languages: List<String>,
    /** The names the user gives the universes and the characters, in the user's preferences. */
    private val renames: CatalogueRenameRepository,
) {

    /**
     * The names the user gave the universes [which] names ("<catalogue>:<id>") over the catalogue's, by their keys —
     * every one only with what the queue gave: value to name.
     */
    fun localNames(which: Which<String>): Map<String, String> {
        val entities: Which<CatalogueEntity> =
            when (which) {
                is Which.Every -> which
                is Which.Keys ->
                    Which.of(which.keys.mapNotNull(UniverseFacet::parse).map { (c, id) -> CatalogueEntity(c, id) })
            }
        return renames.namesOf(entities).mapKeys { (e, _) -> UniverseFacet.valueOf(e.catalogue, e.entity) }
    }

    /**
     * The names the user gave the characters of the entries [which] names ("<catalogue>:<id>") over the catalogue's —
     * the names of their normalized characters —, by their keys; of every character only with what the queue gave:
     * value to name.
     */
    fun characterLocalNames(which: Which<String>): Map<String, String> {
        val e = CHARACTER_ENTRY
        val n = NORMALIZED_CHARACTER
        val values =
            which.keysOr("every name the user gave a character")
                ?: return db.select(e.SOURCE, e.ENTRY, n.NAME)
                    .from(e)
                    .join(n)
                    .on(n.ID.eq(e.NORMALIZED))
                    .where(n.NAME.isNotNull)
                    .fetch()
                    .associate { UniverseFacet.valueOf(it.value1()!!, it.value2()!!) to it.value3()!! }
        val entries = CharacterEntries(db)
        val bound =
            byCatalogue(values).flatMap { (catalogue, ids) ->
                entries.of(catalogue, ids).map { (id, character) -> UniverseFacet.valueOf(catalogue, id) to character }
            }
        val named = CharacterNames(db).localNames(bound.map { it.second })
        return bound.mapNotNull { (value, character) -> named[character]?.let { value to it } }.toMap()
    }

    /**
     * The name the user gives a universe or a character of [catalogue] over the catalogue's — of a character, its
     * normalized character's; null or blank takes it back.
     */
    fun setLocalName(catalogue: String, id: String, name: String?, now: Instant) {
        val entries = CharacterEntries(db)
        val character =
            entries.of(catalogue, listOf(id))[id]?.takeUnless {
                db.fetchExists(UNIVERSE, UNIVERSE.CATALOGUE.eq(catalogue), UNIVERSE.UNIVERSE_ID.eq(id))
            }
        if (character != null) CharacterNames(db).setLocalName(character, name, now)
        else renames.rename(CatalogueEntity(catalogue, id), name, now)
    }

    /**
     * The name of every entry of [values] ("<catalogue>:<id>") the dictionary keeps — what a universe bound to it is
     * named by — in the user's languages, read by their keys.
     */
    fun entryNames(values: Collection<String>): Map<String, String> {
        val u = UNIVERSE
        val wanted =
            byCatalogue(values).ifEmpty {
                return emptyMap()
            }
        val rows =
            db.select(u.CATALOGUE, u.UNIVERSE_ID, u.LABELS, u.NAME)
                .from(u)
                .where(WholeKeys.of(u.CATALOGUE, u.UNIVERSE_ID, wanted))
                .fetch()
        val local = localNames(Which.of(values))
        return rows.associate { r ->
            val id = r.value2()!!
            val value = UniverseFacet.valueOf(r.value1()!!, id)
            value to
                (local[value]
                    ?: if (r.value3() != null) TextsByLanguage.shown(r.value3(), languages) ?: id else r.value4()!!)
        }
    }

    /**
     * The name every character of [values] (the numbers of their normalized characters) is shown by — the name the user
     * gave it, else the first of the names of the entry it goes by ([CharacterEntries.entriesOf]), as
     * [UniverseCharacter.names] orders them —, an original character by its word, and its sex, of whichever universe of
     * the dictionary has it. A character of none of these — answered on as an entry the dictionary has no universe of —
     * shown by the key of its entry ("wikidata:Q42"), never by its number; a number of no character left out.
     */
    fun characterNames(values: Collection<String>): Map<String, Pair<String, CharacterSex?>> {
        val numbers = values.mapNotNull { it.toLongOrNull() }.distinct()
        if (numbers.isEmpty()) return emptyMap()
        val entries = CharacterEntries(db)
        val ofCharacter = entries.entriesOf(numbers)
        val byEntry = entryNamesOf(ofCharacter.values.flatten())
        val local = CharacterNames(db).localNames(numbers)
        return numbers
            .mapNotNull { n ->
                val own = ofCharacter[n].orEmpty().mapNotNull { byEntry[it] }
                val sex = own.firstNotNullOfOrNull { it.second }
                val name =
                    local[n]
                        ?: own.firstOrNull()?.first
                        ?: UniverseFacet.ORIGINAL_CHARACTERS[n.toString()]
                        ?: ofCharacter[n]?.firstOrNull()?.value
                        ?: return@mapNotNull null
                n.toString() to (name to sex)
            }
            .toMap()
    }

    /**
     * The name every entry of [keys] the dictionary keeps as a character is shown by, by the catalogue, and its sex.
     */
    fun entryNamesOf(keys: Collection<UniverseKey>): Map<UniverseKey, Pair<String, CharacterSex?>> {
        val wanted =
            keys
                .groupBy({ it.catalogue }, { it.id })
                .mapValues { it.value.distinct() }
                .ifEmpty {
                    return emptyMap()
                }
        val c = UNIVERSE_CHARACTER
        return db.select(c.CATALOGUE, c.CHARACTER_ID, c.LABELS, c.ALIASES, c.NAMES, c.SEX)
            .from(c)
            .where(WholeKeys.of(c.CATALOGUE, c.CHARACTER_ID, wanted))
            .fetch()
            .associate { r ->
                val id = r.value2()!!
                val name =
                    if (r.value3() != null) {
                        val labels = decode(r.value3())
                        val aliases = decodeAll(r.value4())
                        languages.firstNotNullOfOrNull { labels[it] }
                            ?: languages.firstNotNullOfOrNull { aliases[it]?.firstOrNull() }
                            ?: id
                    } else {
                        // Saved before the texts were kept by language: as it was shown then
                        r.value5()!!.substringBefore('\n')
                    }
                UniverseKey(r.value1()!!, id) to (name to r.value6()?.let(CharacterSex::valueOf))
            }
    }

    /**
     * Every name each character of [values] (the numbers of their normalized characters) goes by in the user's
     * languages — the name the user gave it, then the labels and aliases of its entries language by language, the one
     * it goes by first (#158) — for a search by any of them.
     */
    fun characterAllNames(values: Collection<String>): Map<String, List<String>> {
        val numbers = values.mapNotNull { it.toLongOrNull() }.distinct()
        if (numbers.isEmpty()) return emptyMap()
        val entries = CharacterEntries(db)
        val ofCharacter = entries.entriesOf(numbers)
        val own = ownNames(ofCharacter.values.flatten().map { it.value })
        val local = CharacterNames(db).localNames(numbers)
        return numbers
            .associate { n ->
                n.toString() to
                    (listOfNotNull(local[n]) + ofCharacter[n].orEmpty().flatMap { own[it.value].orEmpty() }).distinct()
            }
            .filterValues { it.isNotEmpty() }
    }

    /**
     * What the catalogue says of every character of [values] (the numbers of their normalized characters): of the entry
     * it goes by, else of another of its entries; a character of none left out.
     */
    fun characterDescriptions(values: Collection<String>): Map<String, String> {
        val numbers = values.mapNotNull { it.toLongOrNull() }.distinct()
        val ofCharacter = CharacterEntries(db).entriesOf(numbers)
        val described = descriptions(ofCharacter.values.flatten().map { it.value })
        return ofCharacter
            .mapNotNull { (n, keys) -> keys.firstNotNullOfOrNull { described[it.value] }?.let { n.toString() to it } }
            .toMap()
    }

    /**
     * Every name each entry of [values] ("<catalogue>:<id>") goes by in the user's languages, its own alone: the labels
     * and aliases language by language.
     */
    private fun ownNames(values: Collection<String>): Map<String, List<String>> {
        val wanted =
            byCatalogue(values).ifEmpty {
                return emptyMap()
            }
        val c = UNIVERSE_CHARACTER
        val out = HashMap<String, List<String>>()
        db.select(c.CATALOGUE, c.CHARACTER_ID, c.LABELS, c.ALIASES, c.NAMES)
            .from(c)
            .where(WholeKeys.of(c.CATALOGUE, c.CHARACTER_ID, wanted))
            .fetch()
            .forEach { r ->
                val value = UniverseFacet.valueOf(r.value1()!!, r.value2()!!)
                val own =
                    if (r.value3() != null) {
                        val labels = decode(r.value3())
                        val aliases = decodeAll(r.value4())
                        languages.flatMap { listOfNotNull(labels[it]) + aliases[it].orEmpty() }
                    } else {
                        // Saved before the texts were kept by language: as it was shown then
                        r.value5()!!.split('\n')
                    }
                // A character of several universes is one entry: the same names in each
                out.putIfAbsent(value, own.distinct())
            }
        return out
    }

    /**
     * What the catalogue says of [values] — universes and characters of the dictionary — in the first of the user's
     * languages that has it: value to description; one read of each table.
     */
    fun descriptions(values: Collection<String>): Map<String, String> {
        val wanted =
            byCatalogue(values).ifEmpty {
                return emptyMap()
            }
        val u = UNIVERSE
        val c = UNIVERSE_CHARACTER
        val out = HashMap<String, String>()
        db.select(u.CATALOGUE, u.UNIVERSE_ID, u.LABELS, u.DESCRIPTIONS, u.DESCRIPTION)
            .from(u)
            .where(WholeKeys.of(u.CATALOGUE, u.UNIVERSE_ID, wanted))
            .fetch()
            .forEach { r ->
                // Of a universe saved before the texts were kept by language, the one shown then
                val text = if (r.value3() != null) TextsByLanguage.shown(r.value4(), languages) else r.value5()
                text?.takeIf { it.isNotBlank() }?.let { out[UniverseFacet.valueOf(r.value1()!!, r.value2()!!)] = it }
            }
        // A character of several universes is one entry: its description the same in each
        db.select(c.CATALOGUE, c.CHARACTER_ID, c.LABELS, c.DESCRIPTIONS, c.DESCRIPTION)
            .from(c)
            .where(WholeKeys.of(c.CATALOGUE, c.CHARACTER_ID, wanted))
            .fetch()
            .forEach { r ->
                val text = if (r.value3() != null) TextsByLanguage.shown(r.value4(), languages) else r.value5()
                text
                    ?.takeIf { it.isNotBlank() }
                    ?.let { out.putIfAbsent(UniverseFacet.valueOf(r.value1()!!, r.value2()!!), it) }
            }
        return out
    }

    /** The ids of [values] ("<catalogue>:<id>") by catalogue; a value of no catalogue left out. */
    private fun byCatalogue(values: Collection<String>): Map<String, List<String>> =
        values.mapNotNull(UniverseFacet::parse).groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }
}
