package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.character.CharacterNames
import io.github.vlsergey.recommend4me.database.AskedPairs
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.records.UniverseCharacterRecord
import io.github.vlsergey.recommend4me.database.dictionaries.tables.records.UniverseClassRecord
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CHOICE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_PROPERTY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CLASS_CHOICE
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.LOCAL
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.SHOWN
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.decode
import io.github.vlsergey.recommend4me.universe.TextsByLanguage.decodeAll
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL

/**
 * THE ENTRIES OF THE UNIVERSES OF THE DICTIONARY AND WHICH OF THEM ARE KEPT AS CHARACTERS, with the user's words on
 * them. AN ENTRY IS KEPT AS A CHARACTER by the user's word on it; else when any of its classes is kept — a class by the
 * user's word on it within the universe, else when its entries are characters; an entry the catalogue gave no class is
 * kept: nothing says it is not one.
 */
class UniverseEntries
internal constructor(
    private val db: DSLContext,
    /** The user's languages: the texts are shown in the first of them that has one. */
    private val languages: List<String>,
    /** The names the user gave the universes and the characters, read when no reading hands them over. */
    private val names: DictionaryNames,
) {

    /** Every entry of the universe, kept or not, by name; the names the user gave first. */
    fun of(catalogue: String, id: String): List<KeptEntry> =
        UniverseKey(catalogue, id).let { key -> ofUniverses(Which.of(listOf(key)))[key].orEmpty() }

    /**
     * EVERY ENTRY OF EACH OF THE UNIVERSES [which] NAMES — of every universe of the dictionary only with what the queue
     * gave — kept or not, by name, the names the user gave first, of the entries read: every table read once for them
     * all. A universe at a time was seven queries a universe, and a reading of a catalogue's chances read every
     * universe of the dictionary so — most of the time of the facets' dictionaries.
     */
    fun ofUniverses(which: Which<UniverseKey>): Map<UniverseKey, List<KeptEntry>> {
        val universes = which.keysOr("every universe's entries")
        if (universes != null && universes.isEmpty()) return emptyMap()
        val classes = classesOf(universes)
        val ofEntry = entryClasses(universes)
        val choices = entryChoices(universes)
        val statements = entryStatements(universes)
        val out = HashMap<UniverseKey, MutableList<KeptEntry>>()
        val rows =
            db.select(*UNIVERSE_CHARACTER.fields())
                .from(
                    within(universes, UNIVERSE_CHARACTER, UNIVERSE_CHARACTER.CATALOGUE, UNIVERSE_CHARACTER.UNIVERSE_ID)
                )
                .fetchInto(UNIVERSE_CHARACTER)
        // The normalized characters of the entries and the names the user gave them, read by their keys alone; of
        // every universe, every one
        val numbers =
            when (which) {
                is Which.Every -> CharacterEntries(db).every(which)
                is Which.Keys ->
                    rows
                        .groupBy({ it.catalogue!! }, { it.characterId!! })
                        .flatMap { (catalogue, ids) ->
                            CharacterEntries(db).of(catalogue, ids).map { (id, n) -> UniverseKey(catalogue, id) to n }
                        }
                        .toMap()
            }
        val local = CharacterNames(db).localNames(numbers.values)
        // The characters merged into others, read as them ([CharacterMerging]), by their keys
        val mains = CharacterMerging(db).mainsOf(numbers.values)
        rows.forEach { r ->
            val key = UniverseKey(r.catalogue!!, r.universeId!!)
            val own = ofEntry[key]?.get(r.characterId!!).orEmpty()
            val stated = statements[key]?.get(r.characterId!!).orEmpty()
            val number = numbers[UniverseKey(key.catalogue, r.characterId!!)]
            val given = number?.let { local[it] }
            val said = choices[key]?.get(r.characterId!!)
            val kept = classes[key]
            out.getOrPut(key) { ArrayList() } +=
                KeptEntry(
                    characterOf(r, own, stated, given),
                    said?.included ?: (own.isEmpty() || own.any { kept?.get(it)?.included == true }),
                    said?.included,
                    given,
                    SameEntry(
                        r.sameAs,
                        r.realName!!,
                        r.mainId,
                        said?.main,
                        r.versionOf?.split(',')?.filter { it.isNotEmpty() }.orEmpty(),
                        r.originalId,
                        said?.original,
                    ),
                    number,
                    number?.let(mains::get),
                    null,
                )
        }
        return CharacterSameness.withMergedNames(out.mapValues { (_, entries) -> shownAsMains(entries) }).mapValues {
            (_, entries) ->
            entries.sortedBy { it.character.names.first().lowercase() }
        }
    }

    /**
     * The [entries] of a universe, each of a character merged into the character of another of them, kept as a
     * character and merged into no other entry ([KeptEntry.mergedInto]), shown as that entry: the same character is
     * never listed twice.
     */
    private fun shownAsMains(entries: List<KeptEntry>): List<KeptEntry> {
        if (entries.none { it.main != null }) return entries
        val byNumber = entries.filter { it.shown && it.main == null }.associateBy { it.number }
        return entries.map { e ->
            val into = e.main?.let(byNumber::get)?.takeIf { it !== e && e.same.main == null } ?: return@map e
            KeptEntry(e.character, e.included, e.choice, e.localName, e.same, e.number, e.main, into.character.id)
        }
    }

    /**
     * The entry of the record [r] as a character: of the [classes] it is of, with the statements [stated] of it; the
     * name the user [given] it, as a label of a language of its own before the user's — its first name, and one more it
     * goes by.
     */
    private fun characterOf(
        r: UniverseCharacterRecord,
        classes: List<String>,
        stated: Map<String, List<String>>,
        given: String?,
    ): UniverseCharacter {
        val sex = r.sex?.let(CharacterSex::valueOf)
        val localLabel = listOfNotNull(given?.let { LOCAL to it }).toMap()
        val localFirst = if (given == null) emptyList() else listOf(LOCAL)
        return if (r.labels != null) {
            UniverseCharacter(
                r.characterId!!,
                localLabel + decode(r.labels),
                decodeAll(r.aliases),
                decode(r.descriptions),
                r.url!!,
                localFirst + languages,
                classes,
                sex,
                stated,
            )
        } else {
            // Saved before the texts were kept by language: its texts as they were shown then
            val names = r.names!!.split('\n')
            UniverseCharacter(
                r.characterId!!,
                localLabel + (SHOWN to names.first()),
                mapOf(SHOWN to names.drop(1)),
                listOfNotNull(r.description?.let { SHOWN to it }).toMap(),
                r.url!!,
                localFirst + languages + SHOWN,
                classes,
                sex,
                stated,
            )
        }
    }

    /** Of each of the [universes] — of every universe when null — the classes every entry is of. */
    private fun entryClasses(universes: Collection<UniverseKey>?): Map<UniverseKey, Map<String, List<String>>> {
        val cc = UNIVERSE_CHARACTER_CLASS
        val ofEntry = HashMap<UniverseKey, HashMap<String, MutableList<String>>>()
        db.select(cc.CATALOGUE, cc.UNIVERSE_ID, cc.CHARACTER_ID, cc.CLASS_ID)
            .from(within(universes, cc, cc.CATALOGUE, cc.UNIVERSE_ID))
            .fetch {
                ofEntry
                    .getOrPut(UniverseKey(it.value1()!!, it.value2()!!)) { HashMap() }
                    .getOrPut(it.value3()!!) { ArrayList() } += it.value4()!!
            }
        return ofEntry
    }

    /**
     * Of each of the [universes] — of every universe when null — the user's words on each entry it has one on: whether
     * it is kept, the entry it is of a pair of one character ([SameEntry.chosen]), and of a version whether it is its
     * original ([SameEntry.originalChosen]), each null when not said.
     */
    private fun entryChoices(universes: Collection<UniverseKey>?): Map<UniverseKey, Map<String, EntryWords>> {
        val ch = UNIVERSE_CHARACTER_CHOICE
        val choices = HashMap<UniverseKey, HashMap<String, EntryWords>>()
        db.select(ch.CATALOGUE, ch.UNIVERSE_ID, ch.CHARACTER_ID, ch.INCLUDED, ch.MAIN_ID, ch.ORIGINAL_ID)
            .from(within(universes, ch, ch.CATALOGUE, ch.UNIVERSE_ID))
            .fetch {
                choices.getOrPut(UniverseKey(it.value1()!!, it.value2()!!)) { HashMap() }[it.value3()!!] =
                    EntryWords(it.value4(), it.value5(), it.value6())
            }
        return choices
    }

    /** The user's words on an entry: kept or not, the entry of its pair it is, whether a version is its original. */
    private class EntryWords(val included: Boolean?, val main: String?, val original: String?)

    /**
     * Of each of the [universes] — of every universe when null — the statements of every entry: property to its values.
     */
    private fun entryStatements(
        universes: Collection<UniverseKey>?
    ): Map<UniverseKey, Map<String, Map<String, List<String>>>> {
        val p = UNIVERSE_CHARACTER_PROPERTY
        val statements = HashMap<UniverseKey, HashMap<String, MutableMap<String, MutableList<String>>>>()
        db.select(p.CATALOGUE, p.UNIVERSE_ID, p.CHARACTER_ID, p.PROPERTY, p.PROPERTY_VALUE)
            .from(within(universes, p, p.CATALOGUE, p.UNIVERSE_ID))
            .fetch {
                statements
                    .getOrPut(UniverseKey(it.value1()!!, it.value2()!!)) { HashMap() }
                    .getOrPut(it.value3()!!) { HashMap() }
                    .getOrPut(it.value4()!!) { ArrayList() } += it.value5()!!
            }
        return statements
    }

    /** Every class the entries of the universe are of, the most entries first. */
    fun classes(catalogue: String, id: String): List<ClassInUniverse> =
        UniverseKey(catalogue, id).let { key ->
            classesOf(listOf(key))[key].orEmpty().values.sortedByDescending { it.entries }
        }

    /**
     * Of each of the [universes] — of every universe when null — the classes its entries are of: every table read once
     * for them all.
     */
    private fun classesOf(universes: Collection<UniverseKey>?): Map<UniverseKey, Map<String, ClassInUniverse>> {
        val cc = UNIVERSE_CHARACTER_CLASS
        val counts = HashMap<UniverseKey, HashMap<String, Int>>()
        db.select(cc.CATALOGUE, cc.UNIVERSE_ID, cc.CLASS_ID, DSL.count())
            .from(within(universes, cc, cc.CATALOGUE, cc.UNIVERSE_ID))
            .groupBy(cc.CATALOGUE, cc.UNIVERSE_ID, cc.CLASS_ID)
            .fetch {
                counts.getOrPut(UniverseKey(it.value1()!!, it.value2()!!)) { HashMap() }[it.value3()!!] = it.value4()!!
            }
        if (counts.isEmpty()) return emptyMap()
        val wanted = HashMap<String, MutableSet<String>>()
        counts.forEach { (key, of) -> wanted.getOrPut(key.catalogue) { HashSet() } += of.keys }
        val known = HashMap<Pair<String, String>, UniverseClassRecord>()
        db.selectFrom(UNIVERSE_CLASS)
            .where(WholeKeys.of(UNIVERSE_CLASS.CATALOGUE, UNIVERSE_CLASS.CLASS_ID, wanted))
            .fetch()
            .forEach { known[it.catalogue!! to it.classId!!] = it }
        val ch = UNIVERSE_CLASS_CHOICE
        val choices = HashMap<UniverseKey, HashMap<String, Boolean>>()
        db.select(ch.CATALOGUE, ch.UNIVERSE_ID, ch.CLASS_ID, ch.INCLUDED)
            .from(within(universes, ch, ch.CATALOGUE, ch.UNIVERSE_ID))
            .fetch {
                choices.getOrPut(UniverseKey(it.value1()!!, it.value2()!!)) { HashMap() }[it.value3()!!] = it.value4()!!
            }
        return counts.mapValues { (key, of) ->
            of.mapValues { (cls, n) ->
                val k = known[key.catalogue to cls]
                val character = k?.isCharacter ?: false
                val choice = choices[key]?.get(cls)
                val name =
                    k?.let { if (it.labels != null) TextsByLanguage.shown(it.labels, languages) else it.name } ?: cls
                ClassInUniverse(cls, name, character, n, choice ?: character, choice)
            }
        }
    }

    /** The user's word on a class within the universe: its entries kept, or left out; null takes it back. */
    fun chooseClass(catalogue: String, id: String, cls: String, included: Boolean?) {
        db.deleteFrom(UNIVERSE_CLASS_CHOICE)
            .where(
                UNIVERSE_CLASS_CHOICE.CATALOGUE.eq(catalogue),
                UNIVERSE_CLASS_CHOICE.UNIVERSE_ID.eq(id),
                UNIVERSE_CLASS_CHOICE.CLASS_ID.eq(cls),
            )
            .execute()
        if (included != null) {
            db.insertInto(UNIVERSE_CLASS_CHOICE)
                .set(UNIVERSE_CLASS_CHOICE.CATALOGUE, catalogue)
                .set(UNIVERSE_CLASS_CHOICE.UNIVERSE_ID, id)
                .set(UNIVERSE_CLASS_CHOICE.CLASS_ID, cls)
                .set(UNIVERSE_CLASS_CHOICE.INCLUDED, included)
                .execute()
        }
    }

    /**
     * The user's word on one entry of the universe, over its classes; null takes it back — its word on the entry's pair
     * of one character staying ([CharacterSameness.choose]).
     */
    fun chooseEntry(catalogue: String, id: String, character: String, included: Boolean?) {
        val ch = UNIVERSE_CHARACTER_CHOICE
        db.transaction { tx ->
            val t = tx.dsl()
            t.insertInto(ch)
                .set(ch.CATALOGUE, catalogue)
                .set(ch.UNIVERSE_ID, id)
                .set(ch.CHARACTER_ID, character)
                .set(ch.INCLUDED, included)
                .onDuplicateKeyUpdate()
                .set(ch.INCLUDED, included)
                .execute()
            unsaid(t, UniverseKey(catalogue, id), listOf(character))
        }
    }

    internal companion object {
        /** Of the [characters] of the universe [key], the rows of the user's words that say nothing any more gone. */
        fun unsaid(t: DSLContext, key: UniverseKey, characters: Collection<String>) {
            val ch = UNIVERSE_CHARACTER_CHOICE
            t.deleteFrom(ch)
                .where(
                    ch.CATALOGUE.eq(key.catalogue),
                    ch.UNIVERSE_ID.eq(key.id),
                    ch.CHARACTER_ID.oneOf(characters),
                    ch.INCLUDED.isNull,
                    ch.MAIN_ID.isNull,
                    ch.ORIGINAL_ID.isNull,
                )
                .execute()
        }
    }
}

/**
 * The rows of the table [t] of the [universes] alone, by its [catalogue] and [universe] fields — the first of its key —
 * joined to the universes asked ([AskedPairs]): H2 walks every row of a catalogue for a list of its universes, the
 * whole table for a chain of "or". Every row when null.
 */
private fun within(
    universes: Collection<UniverseKey>?,
    t: Table<*>,
    catalogue: Field<String?>,
    universe: Field<String?>,
): Table<*> =
    if (universes == null) t
    else
        AskedPairs.of(universes.map { it.catalogue to it.id }).let { asked ->
            asked.table.join(t).on(catalogue.eq(asked.first), universe.eq(asked.second))
        }
