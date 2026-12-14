package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterChange
import io.github.vlsergey.recommend4me.character.CharacterUniverses
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import io.github.vlsergey.recommend4me.preferences.CatalogueRenameRepository
import java.time.Instant
import org.jooq.DSLContext

/** A universe of the dictionary by its key: its catalogue and its id there. */
data class UniverseKey(val catalogue: String, val id: String) {
    val value: String
        get() = UniverseFacet.valueOf(catalogue, id)
}

/** A universe of the dictionary, with how many of its entries are kept as characters, of how many. */
class StoredUniverse(
    val catalogue: String,
    val id: String,
    /** The catalogue's name, in the user's languages. */
    val catalogueName: String,
    val description: String?,
    val url: String,
    private val addedAt: Instant,
    val refreshedAt: Instant,
    /** When the catalogue last did not answer of it, asked again in the background; null once read. */
    val failedAt: Instant?,
    val characters: Int,
    val entries: Int,
    /** The languages the catalogue was asked in for it; none of a universe saved before they were kept. */
    private val languages: List<String>,
    /** The name the user gave it over the catalogue's; null when none. */
    val localName: String?,
) {
    val value: String
        get() = UniverseFacet.valueOf(catalogue, id)

    /** What it is shown by: the user's name, else the catalogue's. */
    val name: String
        get() = localName ?: catalogueName
}

/**
 * An entry of a universe of the dictionary, whether it is kept as a character ([included]), and the user's word on it
 * alone ([choice]; null when its classes decide). Its [character]'s names begin with the name the user gave it
 * ([localName]), when given; of a main one, the names of the entries merged into it follow its own.
 */
class KeptEntry(
    val character: UniverseCharacter,
    val included: Boolean,
    val choice: Boolean?,
    val localName: String?,
    /** What the catalogue says of it beside the other entries of the universe, and how it is shown. */
    val same: SameEntry,
    /** The number of the normalized character it is of; none of an entry bound to none yet. */
    val number: Long?,
    /**
     * Of a character merged into another ([io.github.vlsergey.recommend4me.character.CharacterMerging]), the number of
     * that one: what the works know it by.
     */
    val main: Long?,
    /**
     * Of a character merged into another, the entry of the same universe that one is of, when it has one: it is shown
     * as that entry, its names that one's.
     */
    val mergedInto: String?,
) {
    /**
     * The character as a value of the works' facets of characters: its number written out — of one merged into another,
     * that one's —; none of no number.
     */
    val value: String?
        get() = (main ?: number)?.toString()

    /** A character of the universe: kept, and merged into no other entry. */
    val shown: Boolean
        get() = included && same.main == null && mergedInto == null

    /**
     * The entry of the universe it is shown as: the one it is merged into, of a pair or of the characters' relation.
     */
    val shownAs: String?
        get() = same.main ?: mergedInto
}

/**
 * Of an entry of a universe, its other entry of one character (#158): the entry of the universe it is one to one the
 * same as ([sameAs]), how much it is the real name ([realName]), both as the catalogue said; the entry it is merged
 * into ([main]), and the user's word on the pair ([chosen]: the entry this one is, its own id when it is a main one).
 * Of a version of a character (owner, 2026-12-10): the entry the catalogue says it is a version of ([versionOf], one at
 * most), it when a character of its universes of the dictionary ([original]), and the user's word on the two
 * ([originalChosen]: the original, one character; its own id, two).
 */
class SameEntry(
    val sameAs: String?,
    val realName: Int,
    val main: String?,
    val chosen: String?,
    val versionOf: List<String>,
    val original: String?,
    val originalChosen: String?,
)

/**
 * A class the entries of a universe are of: whether its entries are characters, how many of the universe's entries are
 * of it, whether they are kept ([included]) and the user's word on it ([choice]; null when it is kept as the catalogue
 * says — kept when of characters).
 */
class ClassInUniverse(
    val id: String,
    val name: String,
    val character: Boolean,
    val entries: Int,
    val included: Boolean,
    val choice: Boolean?,
)

/**
 * THE DICTIONARY OF UNIVERSES, in the dictionaries: the universes — the normalized fandoms, the sites' fandoms bound to
 * them ([fandoms]) — and the entries of the catalogue they are bound to, as the catalogue gave them, with their
 * statements here; the entries' characters and the user's words on them ([entries]), the names the universes and the
 * characters are shown by ([names]) each of its own.
 */
class UniverseRepository(
    private val db: DSLContext,
    /** The user's languages: the texts are shown in the first of them that has one. */
    private val languages: List<String>,
    /** The names the user gives the universes and the characters, in the user's preferences. */
    renames: CatalogueRenameRepository,
) {
    /** The names and the descriptions the universes and their characters are shown by. */
    val names = DictionaryNames(db, languages, renames)

    /** The entries of the universes, which of them are kept as characters, and the user's words on them. */
    val entries = UniverseEntries(db, languages, names)

    /** The entries of a universe that are one character, merged as the catalogue and the user say. */
    val sameness = CharacterSameness(db, entries)

    /** The universes: the normalized fandoms, the sites' fandoms and the entries bound to them. */
    val fandoms = FandomRepository(db)

    /** The normalized characters of every universe and their names, as the models read them. */
    val characters = CharacterUniverses(db)

    /** The characters of the universes made anew of their entries as these change. */
    val cast = UniverseCast(db, entries, fandoms)

    /** An entry of a catalogue taken out of the dictionary: what it takes counted, then deleted. */
    val removal = EntryRemoval(db, names)

    /** The universes as one operation reads them. */
    fun dictionary(reads: WholeReads): FandomDictionary = FandomDictionary.load(reads, fandoms)

    /** The dictionary of the universes [ids] alone ([FandomDictionary.ofFandoms]): of a few works'. */
    fun dictionaryOf(ids: Collection<Long>): FandomDictionary = FandomDictionary.ofFandoms(fandoms, ids)

    /** The names and the descriptions the universes are shown by. */
    val shown = FandomNames(names, fandoms)

    /** The list of the universes, a page at a time chosen in the database. */
    val list = UniverseList(db)

    /** The universes and the characters found by a piece of their names. */
    val search = UniverseSearch(db)

    /** The pages of the characters in their catalogues, by their keys. */
    val characterPages = CharacterPages(db)

    /** What a catalogue answers of a universe, written into the dictionary, and how each was asked of it. */
    private val fromCatalogue = UniverseFromCatalogue(db, names)

    /** The entries asked of their catalogue again after a start. */
    internal val askedAgain = EntriesAskedAgain(db)

    /** Every entry of the catalogue the dictionary keeps, by its key alone, its characters not read: read whole. */
    fun entryKeys(reads: WholeReads): List<UniverseKey> =
        reads
            .check("every entry of the catalogue")
            .let { _ -> db }
            .select(UNIVERSE.CATALOGUE, UNIVERSE.UNIVERSE_ID)
            .from(UNIVERSE)
            .fetch {
                UniverseKey(it.value1()!!, it.value2()!!)
            }

    /**
     * The entries [keys] of the catalogue the dictionary keeps, with their counts, read by their keys; their characters
     * of [read], read once for the operation that reads them too.
     */
    fun storedOf(read: CharactersRead = CharactersRead(this), keys: Collection<UniverseKey>): List<StoredUniverse> {
        // Of the [keys] alone, by their keys: their entries, the names the user gave them
        read.read(keys)
        val local = names.localNames(Which.of(keys.map { UniverseFacet.valueOf(it.catalogue, it.id) }))
        val asked =
            // The universes by their keys asked whole: H2 walks the whole table for a chain of "or" of pairs, and every
            // universe of a catalogue for a list of its ids
            WholeKeys.of(UNIVERSE.CATALOGUE, UNIVERSE.UNIVERSE_ID, keys.groupBy({ k -> k.catalogue }, { k -> k.id }))
        return db.selectFrom(UNIVERSE)
            .where(asked)
            .fetch()
            .map { u ->
                val entries = read.entries(UniverseKey(u.catalogue!!, u.universeId!!))
                StoredUniverse(
                    // Of a universe saved before the texts were kept by language, the ones shown then
                    u.catalogue!!,
                    u.universeId!!,
                    if (u.labels != null) TextsByLanguage.shown(u.labels, languages) ?: u.universeId!! else u.name!!,
                    if (u.labels != null) TextsByLanguage.shown(u.descriptions, languages) else u.description,
                    u.url!!,
                    u.addedAt!!,
                    u.refreshedAt!!,
                    u.failedAt,
                    entries.count { it.included },
                    entries.size,
                    u.languages?.split(',')?.filter { it.isNotEmpty() }.orEmpty(),
                    local[UniverseFacet.valueOf(u.catalogue!!, u.universeId!!)],
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun findEntry(catalogue: String, id: String): StoredUniverse? =
        storedOf(keys = listOf(UniverseKey(catalogue, id))).firstOrNull()

    /**
     * Adds the universe, or refreshes it: its name and every entry replaced by what the catalogue says now, with the
     * [classes] of the entries and their statements of [properties], the ones asked for; the user's words on its
     * classes and entries stay. Its entries of one character merged as the catalogue and the user say
     * ([CharacterSameness]): the normalized characters merged so, for the caller to tell.
     */
    fun save(
        catalogue: String,
        entry: UniverseEntry,
        characters: List<UniverseCharacter>,
        classes: List<UniverseClass>,
        properties: Set<String>,
        now: Instant,
    ): List<CharacterChange> {
        fromCatalogue.write(catalogue, entry, characters, classes, properties, now)
        return sameness.decide(UniverseKey(catalogue, entry.id))
    }

    /** Adds the entry, or refreshes it, its characters not read: those kept before stay as they are. */
    fun saveEntry(catalogue: String, entry: UniverseEntry, properties: Set<String>, now: Instant) =
        fromCatalogue.writeEntry(catalogue, entry, properties, now)
}
