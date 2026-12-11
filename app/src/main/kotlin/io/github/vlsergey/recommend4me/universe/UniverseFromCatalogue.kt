package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterNames
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_PROPERTY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_PROPERTY
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.draft.DictionaryChanges
import io.github.vlsergey.recommend4me.draft.DictionaryKind
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.encode
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.encodeAll
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Query

/**
 * A UNIVERSE AS ITS CATALOGUE GIVES IT NOW, WRITTEN INTO THE DICTIONARY: its name and every entry replaced by what the
 * catalogue says, with the classes of the entries and their statements of the properties asked for; the user's words on
 * its classes and entries are kept apart and stay.
 */
internal class UniverseFromCatalogue(private val db: DSLContext, private val names: DictionaryNames) {

    /**
     * Adds the universe, or refreshes it: its name and every entry replaced by what the catalogue says now, with the
     * [classes] of the entries and their statements of [properties], the ones asked for.
     */
    fun write(
        catalogue: String,
        entry: UniverseEntry,
        characters: List<UniverseCharacter>,
        classes: List<UniverseClass>,
        properties: Set<String>,
        now: Instant,
    ) {
        db.transaction { tx ->
            val t = tx.dsl()
            writeUniverse(t, catalogue, entry, properties, now)
            writeStatements(t, catalogue, entry)
            keepNamesOfLeft(t, catalogue, entry.id, characters.mapTo(HashSet()) { it.id }, now)
            writeCharacters(t, catalogue, entry.id, characters)
            writeCharacterStatements(t, catalogue, entry.id, characters)
            writeCharacterClasses(t, catalogue, entry.id, characters)
            writeClasses(t, catalogue, classes)
            changed(t, catalogue, entry, now)
        }
    }

    /**
     * Adds the entry, or refreshes it, its characters not read: its name and its statements of [properties] replaced by
     * what the catalogue says now, the characters kept before staying as they are.
     */
    fun writeEntry(catalogue: String, entry: UniverseEntry, properties: Set<String>, now: Instant) {
        db.transaction { tx ->
            val t = tx.dsl()
            writeUniverse(t, catalogue, entry, properties, now)
            writeStatements(t, catalogue, entry)
            changed(t, catalogue, entry, now)
        }
    }

    /**
     * The universes bound to the [entry] told changed ([DictionaryChanges]): what its statements and its characters
     * draft of their works is read anew.
     */
    private fun changed(t: DSLContext, catalogue: String, entry: UniverseEntry, now: Instant) {
        // The names they are shown by worked out again: the entry's names are theirs
        FandomEntries(t).entryRenamed(UniverseKey(catalogue, entry.id))
        DictionaryChanges(t)
            .values(
                DictionaryKind.UNIVERSE,
                FandomEntries(t).fandomsOf(UniverseKey(catalogue, entry.id)).map(FandomRepository::value),
                now,
            )
    }

    /** The universe's own row: its texts, the languages and the [properties] it was asked in and for. */
    private fun writeUniverse(
        t: DSLContext,
        catalogue: String,
        entry: UniverseEntry,
        properties: Set<String>,
        now: Instant,
    ) {
        val asked = entry.languages.joinToString(",")
        val askedProperties = properties.sorted().joinToString(",")
        t.insertInto(UNIVERSE)
            .set(UNIVERSE.CATALOGUE, catalogue)
            .set(UNIVERSE.UNIVERSE_ID, entry.id)
            .set(UNIVERSE.NAME, entry.name.take(NAME_WIDTH))
            .set(UNIVERSE.DESCRIPTION, entry.description?.take(TEXT_WIDTH))
            .set(UNIVERSE.URL, entry.url.take(TEXT_WIDTH))
            .set(UNIVERSE.LABELS, encode(entry.labels))
            .set(UNIVERSE.DESCRIPTIONS, encode(entry.descriptions))
            .set(UNIVERSE.LANGUAGES, asked)
            .set(UNIVERSE.PROPERTIES, askedProperties)
            .set(UNIVERSE.ADDED_AT, now)
            .set(UNIVERSE.REFRESHED_AT, now)
            .onDuplicateKeyUpdate()
            // Read: a failure of before is no more
            .setNull(UNIVERSE.FAILED_AT)
            .setNull(UNIVERSE.FAILURE)
            .set(UNIVERSE.NAME, entry.name.take(NAME_WIDTH))
            .set(UNIVERSE.DESCRIPTION, entry.description?.take(TEXT_WIDTH))
            .set(UNIVERSE.LABELS, encode(entry.labels))
            .set(UNIVERSE.DESCRIPTIONS, encode(entry.descriptions))
            .set(UNIVERSE.LANGUAGES, asked)
            .set(UNIVERSE.PROPERTIES, askedProperties)
            .set(UNIVERSE.URL, entry.url.take(TEXT_WIDTH))
            .set(UNIVERSE.REFRESHED_AT, now)
            .execute()
    }

    /**
     * THE CHARACTERS THE CATALOGUE LISTS NO MORE KEEP THE NAMES THEY WERE SHOWN BY: of the entries of the universe
     * [universe] not among those [listed] now and of no other universe, the characters of no other entry are named so
     * (their own names, [CharacterNames]) — the user's answers on them stay, and a character is never shown by its
     * number. One the user named keeps that name.
     */
    private fun keepNamesOfLeft(t: DSLContext, catalogue: String, universe: String, listed: Set<String>, now: Instant) {
        val c = UNIVERSE_CHARACTER
        val left =
            t.select(c.CHARACTER_ID)
                .from(c)
                .where(c.CATALOGUE.eq(catalogue), c.UNIVERSE_ID.eq(universe))
                .fetch(c.CHARACTER_ID)
                .filterNotNull()
                .filter { it !in listed }
        // By the index of the characters: those another universe has are named by it
        val elsewhere =
            left.chunked(BATCH).flatMapTo(HashSet()) { chunk ->
                t.selectDistinct(c.CHARACTER_ID)
                    .from(c)
                    .where(c.CATALOGUE.eq(catalogue), c.CHARACTER_ID.oneOf(chunk), c.UNIVERSE_ID.ne(universe))
                    .fetch(c.CHARACTER_ID)
            }
        val gone = left.filter { it !in elsewhere }
        if (gone.isEmpty()) return
        val entries = CharacterEntries(t)
        val alone = entries.orphanedBy(catalogue, gone)
        val shown = names.entryNamesOf(gone.map { UniverseKey(catalogue, it) })
        val named =
            entries
                .of(catalogue, gone)
                .filterValues { it in alone }
                .mapNotNull { (entry, id) -> shown[UniverseKey(catalogue, entry)]?.let { id to it.first } }
                .toMap()
        CharacterNames(t).keepNames(named, now)
    }

    /** The statements of the universe and of the works within it, replaced. */
    private fun writeStatements(t: DSLContext, catalogue: String, entry: UniverseEntry) {
        t.deleteFrom(UNIVERSE_PROPERTY)
            .where(UNIVERSE_PROPERTY.CATALOGUE.eq(catalogue), UNIVERSE_PROPERTY.UNIVERSE_ID.eq(entry.id))
            .execute()
        val fields =
            listOf(
                UNIVERSE_PROPERTY.CATALOGUE,
                UNIVERSE_PROPERTY.UNIVERSE_ID,
                UNIVERSE_PROPERTY.PROPERTY,
                UNIVERSE_PROPERTY.PROPERTY_VALUE,
            )
        bound(
            t,
            t.insertInto(UNIVERSE_PROPERTY, fields).values(fields.map { null }),
            entry.properties.flatMap { (p, values) ->
                values.distinct().map { listOf(catalogue, entry.id, p, it.take(TEXT_WIDTH)) }
            },
        )
    }

    /**
     * The [rows] written by the one [statement], prepared once and bound a row each: not each row's own statement
     * parsed by the database apart.
     */
    private fun bound(t: DSLContext, statement: Query, rows: List<List<Any?>>) {
        rows.chunked(BATCH).forEach { chunk ->
            val batch = t.batch(statement)
            chunk.forEach { batch.bind(*it.toTypedArray()) }
            batch.execute()
        }
    }

    /**
     * Every entry of the universe [universe] replaced by the [characters]; their statements and classes go before them
     * — the database deletes nothing by itself (#38) —, written after; an entry new to the dictionary given its
     * normalized character.
     */
    private fun writeCharacters(
        t: DSLContext,
        catalogue: String,
        universe: String,
        characters: List<UniverseCharacter>,
    ) {
        t.deleteFrom(UNIVERSE_CHARACTER_PROPERTY)
            .where(
                UNIVERSE_CHARACTER_PROPERTY.CATALOGUE.eq(catalogue),
                UNIVERSE_CHARACTER_PROPERTY.UNIVERSE_ID.eq(universe),
            )
            .execute()
        t.deleteFrom(UNIVERSE_CHARACTER_CLASS)
            .where(UNIVERSE_CHARACTER_CLASS.CATALOGUE.eq(catalogue), UNIVERSE_CHARACTER_CLASS.UNIVERSE_ID.eq(universe))
            .execute()
        t.deleteFrom(UNIVERSE_CHARACTER)
            .where(UNIVERSE_CHARACTER.CATALOGUE.eq(catalogue), UNIVERSE_CHARACTER.UNIVERSE_ID.eq(universe))
            .execute()
        val fields =
            listOf(
                UNIVERSE_CHARACTER.CATALOGUE,
                UNIVERSE_CHARACTER.UNIVERSE_ID,
                UNIVERSE_CHARACTER.CHARACTER_ID,
                UNIVERSE_CHARACTER.NAMES,
                UNIVERSE_CHARACTER.DESCRIPTION,
                UNIVERSE_CHARACTER.URL,
                UNIVERSE_CHARACTER.SEX,
                UNIVERSE_CHARACTER.LABELS,
                UNIVERSE_CHARACTER.ALIASES,
                UNIVERSE_CHARACTER.DESCRIPTIONS,
                UNIVERSE_CHARACTER.SAME_AS,
                UNIVERSE_CHARACTER.REAL_NAME,
                UNIVERSE_CHARACTER.VERSION_OF,
            )
        // The entry of the universe each is one character with, by the catalogue's word: merged as it is decided after
        val same = CharacterSameness.pairs(characters)
        bound(
            t,
            t.insertInto(UNIVERSE_CHARACTER, fields).values(fields.map { null }),
            characters.map { c ->
                listOf(
                    catalogue,
                    universe,
                    c.id,
                    c.names.joinToString("\n"),
                    c.description?.take(TEXT_WIDTH),
                    c.url.take(TEXT_WIDTH),
                    c.sex?.name,
                    encode(c.labels),
                    encodeAll(c.aliases),
                    encode(c.descriptions),
                    same[c.id],
                    c.realName,
                    c.versionOf.joinToString(",").takeIf { it.isNotEmpty() && it.length <= VERSIONS_WIDTH },
                )
            },
        )
        // Every entry read is a character of its own, by its number, from the moment it is read: one read before is
        // the character it was
        CharacterEntries(t).bind(catalogue, characters.map { it.id })
    }

    /** The statements of every entry of the universe [universe]: an entry given twice states them once. */
    private fun writeCharacterStatements(
        t: DSLContext,
        catalogue: String,
        universe: String,
        characters: List<UniverseCharacter>,
    ) {
        val fields =
            listOf(
                UNIVERSE_CHARACTER_PROPERTY.CATALOGUE,
                UNIVERSE_CHARACTER_PROPERTY.UNIVERSE_ID,
                UNIVERSE_CHARACTER_PROPERTY.CHARACTER_ID,
                UNIVERSE_CHARACTER_PROPERTY.PROPERTY,
                UNIVERSE_CHARACTER_PROPERTY.PROPERTY_VALUE,
            )
        bound(
            t,
            t.insertInto(UNIVERSE_CHARACTER_PROPERTY, fields).values(fields.map { null }),
            characters
                .distinctBy { it.id }
                .flatMap { c ->
                    c.properties.flatMap { (p, values) ->
                        values.distinct().map { listOf(catalogue, universe, c.id, p, it.take(TEXT_WIDTH)) }
                    }
                },
        )
    }

    /** The classes every entry of the universe [universe] is of. */
    private fun writeCharacterClasses(
        t: DSLContext,
        catalogue: String,
        universe: String,
        characters: List<UniverseCharacter>,
    ) {
        val fields =
            listOf(
                UNIVERSE_CHARACTER_CLASS.CATALOGUE,
                UNIVERSE_CHARACTER_CLASS.UNIVERSE_ID,
                UNIVERSE_CHARACTER_CLASS.CHARACTER_ID,
                UNIVERSE_CHARACTER_CLASS.CLASS_ID,
            )
        bound(
            t,
            t.insertInto(UNIVERSE_CHARACTER_CLASS, fields).values(fields.map { null }),
            characters.flatMap { c -> c.classes.distinct().map { listOf(catalogue, universe, c.id, it) } },
        )
    }

    /** The [classes] of the catalogue, named, each with whether its entries are characters: added or refreshed. */
    private fun writeClasses(t: DSLContext, catalogue: String, classes: List<UniverseClass>) {
        val fields =
            listOf(
                UNIVERSE_CLASS.CATALOGUE,
                UNIVERSE_CLASS.CLASS_ID,
                UNIVERSE_CLASS.NAME,
                UNIVERSE_CLASS.IS_CHARACTER,
                UNIVERSE_CLASS.LABELS,
            )
        bound(
            t,
            t.mergeInto(UNIVERSE_CLASS, fields)
                .key(UNIVERSE_CLASS.CATALOGUE, UNIVERSE_CLASS.CLASS_ID)
                .values(fields.map { null }),
            classes.map { c -> listOf(catalogue, c.id, c.name.take(NAME_WIDTH), c.character, encode(c.labels)) },
        )
    }

    private companion object {
        /** The rows of a batch of inserts: memory, not meaning. */
        const val BATCH = 1000

        /** The width of the columns of a name (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000

        /**
         * The width of the columns of a description, an address and a statement's value (VARCHAR(2000)): a longer one
         * is cut.
         */
        const val TEXT_WIDTH = 2000

        /**
         * The width of the column of the entries a character is a version of (VARCHAR(1000)): a character based on more
         * than fit is a version of none.
         */
        const val VERSIONS_WIDTH = 1000
    }
}
