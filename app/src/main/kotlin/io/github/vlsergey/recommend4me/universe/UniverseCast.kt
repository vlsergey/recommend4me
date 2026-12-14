package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterUniverses
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(UniverseCast::class.java)

/**
 * THE CHARACTERS OF THE NORMALIZED UNIVERSES MADE OF THE CATALOGUES' ENTRIES, AT ONCE ([CharacterUniverses]; owner,
 * 2026-12-14: "the rebuilding is a synchronous operation: the classes' settings changed, the table updated"): every
 * write changing what a universe's characters are — an entry read of its catalogue or bound, the characters of a
 * universe read or not, the user's word on a class, an entry, a pair or a version, a name given, characters merged or
 * parted — makes the universes it touched anew as it is done. Of a universe, a row of every normalized character of its
 * entries, ignored when none of its entries there is a character shown ([KeptEntry.shown]); of every character among
 * them before or now, its names of every entry of every universe it is of — those of the entries shown first — none of
 * a character of no universe left.
 */
class UniverseCast
internal constructor(
    private val db: DSLContext,
    private val entries: UniverseEntries,
    private val fandoms: FandomRepository,
) {
    /** The characters of the universes [ids] made anew, and the names of every character they had or have now. */
    fun remake(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val rows = CharacterUniverses(db)
        val before = rows.everyOf(ids)
        val read = entriesOf(ids)
        val made = ids.associateWith { charactersOf(read[it].orEmpty()) }
        rows.keep(made)
        named(rows, before + made.values.flatMap { it.keys }, read)
    }

    /** The universes the [characters] have a row of made anew: of characters merged, parted or named. */
    fun remakeOfCharacters(characters: Collection<Long>) =
        remake(CharacterUniverses(db).universesOf(characters).values.flatten().toSet())

    /** The universes bound to the entry [key] made anew: of the entry read, or the user's word on it. */
    fun remakeOfEntry(key: UniverseKey) = remake(fandoms.entries.fandomsOf(key))

    /**
     * Of the entry [id] of the [catalogue] named by the user: the universes bound to it, or of a character's entry the
     * universes its character is of, made anew — its names begin with the name given.
     */
    fun remakeOfNamed(catalogue: String, id: String) {
        remakeOfEntry(UniverseKey(catalogue, id))
        remakeOfCharacters(CharacterEntries(db).of(catalogue, listOf(id)).values)
    }

    /**
     * The universes whose characters are read and that have no row made — of a database made before they were kept —
     * made, a [PORTION] at a time, how far told in the log.
     */
    fun remakeUnmade() {
        val unmade = CharacterUniverses(db).unmade()
        if (unmade.isEmpty()) return
        val progress = LoggedProgress(log, "the characters of the universes made", unmade.size.toLong())
        unmade.chunked(PORTION).forEach {
            remake(it)
            progress.advance(it.size.toLong())
        }
        log.info("The characters of {} universes made", unmade.size)
    }

    /** Of each of the universes [ids], the entries whose characters it reads, as the dictionary keeps them. */
    private fun entriesOf(ids: Collection<Long>): Map<Long, List<KeptEntry>> {
        val dictionary = FandomDictionary.ofFandoms(fandoms, ids)
        val keys = ids.associateWith { dictionary.characterEntries(it) }
        val read = entries.ofUniverses(Which.of(keys.values.flatten().distinct()))
        return keys.mapValues { (_, own) -> own.flatMap { read[it].orEmpty() } }
    }

    /** Of the [entries] of a universe, its characters by their numbers, each ignored when no entry of it is shown. */
    private fun charactersOf(entries: List<KeptEntry>): Map<Long, Boolean> {
        val out = HashMap<Long, Boolean>()
        entries.forEach { e ->
            val number = e.main ?: e.number ?: return@forEach
            out[number] = (out[number] ?: true) && !e.shown
        }
        return out
    }

    /**
     * The names of the [characters] made of every universe each has a row of: of the universes [read] already their
     * entries, of the others read now.
     */
    private fun named(rows: CharacterUniverses, characters: Set<Long>, read: Map<Long, List<KeptEntry>>) {
        if (characters.isEmpty()) return
        val universes = rows.universesOf(characters)
        val others = universes.values.flatten().toSet() - read.keys
        val all = read + entriesOf(others)
        val names = HashMap<Long, LinkedHashSet<String>>()
        // The names of the entries shown first: the character's own, then those of the entries it is shown as too
        val of = universes.values.flatten().toSet().flatMap { all[it].orEmpty() }
        (of.filter { it.shown } + of.filterNot { it.shown }).forEach { e ->
            val number = e.main ?: e.number ?: return@forEach
            if (number in characters) names.getOrPut(number) { LinkedHashSet() } += e.character.names
        }
        rows.name(characters.associateWith { names[it]?.toList() })
    }

    private companion object {
        /** The universes made at once at a start: the memory of their entries, not a meaning. */
        const val PORTION = 20
    }
}
