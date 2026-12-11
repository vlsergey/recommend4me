package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.CHARACTER_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_PARENT
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_SITE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_PROPERTY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_PROPERTY
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.pairsOneOf
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseKey
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * A statement asked of the dictionary: of a universe or of a character, of the [property], of the [value] lowercased.
 */
data class Asked(val character: Boolean, val catalogue: String, val property: String, val value: String)

/**
 * THE DICTIONARY OF UNIVERSES AS THE DRAFTS OF A FEW WORKS READ IT — by the keys they have, never whole (owner,
 * 2026-11-19: "an attempt to load ALL the values of any dictionary while loading the card of one work must fail"): the
 * universes the sites' fandoms are bound to and every one above them, the universes and the characters stating the
 * values asked of their entries, the universes the characters drafted are of.
 */
class DraftDictionary(private val db: DSLContext) {

    /**
     * Of the site's fandoms [keys] of the [source], the universes each is bound to and every universe above it, by
     * their numbers; a fandom not bound left out.
     */
    fun universesOfSites(source: String, keys: Collection<String>): Map<String, List<Long>> {
        val bound = HashMap<String, Long>()
        keys.distinct().chunked(BATCH).forEach { chunk ->
            db.select(FANDOM_SITE.SITE_KEY, FANDOM_SITE.FANDOM)
                .from(FANDOM_SITE)
                .where(WholeKeys.of(FANDOM_SITE.SOURCE, FANDOM_SITE.SITE_KEY, source, chunk))
                .fetch { bound[it.value1()!!] = it.value2()!! }
        }
        val above = ancestors(bound.values.toSet())
        return bound.mapValues { (_, id) -> listOf(id) + above[id].orEmpty() }
    }

    /**
     * Of the fandoms [ids], every fandom above each, its parents' parents too, never itself: read a level at a time.
     */
    fun ancestors(ids: Set<Long>): Map<Long, Set<Long>> {
        val parents = HashMap<Long, Set<Long>>()
        var level = ids
        while (level.isNotEmpty()) {
            val read = parentsOf(level)
            level.forEach { parents[it] = read[it].orEmpty() }
            level = read.values.flatten().filterTo(HashSet()) { it !in parents }
        }
        return ids.associateWith { id ->
            val out = LinkedHashSet<Long>()
            val queue = ArrayDeque(parents[id].orEmpty())
            while (queue.isNotEmpty()) {
                val next = queue.removeFirst()
                if (next != id && out.add(next)) queue += parents[next].orEmpty()
            }
            out
        }
    }

    private fun parentsOf(ids: Collection<Long>): Map<Long, Set<Long>> {
        val out = HashMap<Long, MutableSet<Long>>()
        ids.chunked(BATCH).forEach { chunk ->
            db.select(FANDOM_PARENT.CHILD, FANDOM_PARENT.PARENT)
                .from(FANDOM_PARENT)
                .where(FANDOM_PARENT.CHILD.oneOf(chunk))
                .fetch { out.getOrPut(it.value1()!!) { HashSet() } += it.value2()!! }
        }
        return out
    }

    /**
     * What the dictionary answers the statements of universes [asked]: the universes bound to the entries stating each,
     * by their numbers. A statement none states left out.
     */
    fun universesStating(asked: Collection<Asked>): Map<Asked, Set<Long>> = ofEntries(stated(asked))

    /**
     * What the dictionary answers the statements of characters [asked]: the characters stating each, by the numbers of
     * their normalized characters — of two entries of one character, that one. A statement none states left out.
     */
    fun charactersStating(asked: Collection<Asked>): Map<Asked, Set<Long>> {
        val out = HashMap<Asked, MutableSet<Long>>()
        asked
            .groupBy { it.catalogue to it.property }
            .forEach { (of, all) ->
                val (catalogue, property) = of
                val byValue = all.associateBy { it.value }
                byValue.keys.chunked(BATCH).forEach { chunk ->
                    // The values joined to the index of the statements' values ([AskedKeys]), as of the universes
                    val asked = AskedKeys.texts(chunk)
                    val p = UNIVERSE_CHARACTER_PROPERTY
                    val e = CHARACTER_ENTRY
                    db.selectDistinct(e.NORMALIZED, p.VALUE_LOWER)
                        .from(asked.table)
                        .join(p)
                        .on(p.CATALOGUE.eq(catalogue), p.PROPERTY.eq(property), p.VALUE_LOWER.eq(asked.key))
                        .join(e)
                        .on(e.SOURCE.eq(p.CATALOGUE), e.ENTRY.eq(p.CHARACTER_ID))
                        .fetch { r -> out.getOrPut(byValue.getValue(r.value2()!!)) { HashSet() } += r.value1()!! }
                }
            }
        // A character merged into another drafted as that one, as its answers are read
        val mains = CharacterMerging(db).mainsOf(out.values.flatten())
        return if (mains.isEmpty()) out else out.mapValues { (_, of) -> of.mapTo(HashSet()) { mains[it] ?: it } }
    }

    /** Of the statements [asked], the entries stating each, as values ("<catalogue>:<id>"). */
    private fun stated(asked: Collection<Asked>): Map<Asked, Set<String>> {
        val out = HashMap<Asked, MutableSet<String>>()
        asked
            .groupBy { it.catalogue to it.property }
            .forEach { (of, all) ->
                val (catalogue, property) = of
                val byValue = all.associateBy { it.value }
                byValue.keys.chunked(BATCH).forEach { chunk ->
                    // The values joined to the index of the statements' values ([AskedKeys]): of a catalogue, a
                    // property and a list of values, H2 walks every statement of the property
                    val asked = AskedKeys.texts(chunk)
                    val p = UNIVERSE_PROPERTY
                    db.select(p.UNIVERSE_ID, p.VALUE_LOWER)
                        .from(asked.table)
                        .join(p)
                        .on(p.CATALOGUE.eq(catalogue), p.PROPERTY.eq(property), p.VALUE_LOWER.eq(asked.key))
                        .fetch { r ->
                            out.getOrPut(byValue.getValue(r.value2()!!)) { HashSet() } +=
                                UniverseFacet.valueOf(catalogue, r.value1()!!)
                        }
                }
            }
        return out
    }

    /**
     * Of the statements answered by the entries [stated], the universes bound to them instead: an entry of none, none.
     */
    private fun ofEntries(stated: Map<Asked, Set<String>>): Map<Asked, Set<Long>> {
        val fandoms = fandomsOfEntries(stated.values.flatten().toSet())
        return stated
            .mapValues { (_, entries) -> entries.flatMapTo(HashSet()) { fandoms[it].orEmpty() } }
            .filterValues { it.isNotEmpty() }
    }

    /**
     * Of the entries [values] ("wikidata:Q5410773"), the fandoms bound to each, by their numbers; of those whose
     * characters are read alone when [characters].
     */
    private fun fandomsOfEntries(values: Set<String>, characters: Boolean = false): Map<String, Set<Long>> {
        val keys = values.mapNotNull { v -> UniverseFacet.parse(v)?.let { UniverseKey(it.first, it.second) } }
        val out = HashMap<String, MutableSet<Long>>()
        keys.chunked(BATCH).forEach { chunk ->
            db.select(FANDOM_ENTRY.CATALOGUE, FANDOM_ENTRY.ENTRY, FANDOM_ENTRY.FANDOM)
                .from(FANDOM_ENTRY)
                .join(FANDOM)
                .on(FANDOM.ID.eq(FANDOM_ENTRY.FANDOM))
                .where(
                    pairsOneOf(FANDOM_ENTRY.CATALOGUE, FANDOM_ENTRY.ENTRY, chunk.map { it.catalogue to it.id }),
                    if (characters) FANDOM.CHARACTERS.isTrue else DSL.noCondition(),
                )
                .fetch { r ->
                    out.getOrPut(UniverseFacet.valueOf(r.value1()!!, r.value2()!!)) { HashSet() } += r.value3()!!
                }
        }
        return out
    }

    /**
     * Of the characters [values], by their numbers, the universes each is of: the fandoms bound to the entries of the
     * universes its entries are of whose characters are read, by their numbers. A character of none left out.
     */
    fun universesOfCharacters(values: Collection<Long>): Map<Long, Set<Long>> {
        val entries = HashMap<Long, MutableSet<String>>()
        values.distinct().chunked(BATCH).forEach { chunk ->
            val c = UNIVERSE_CHARACTER
            val e = CHARACTER_ENTRY
            db.select(e.NORMALIZED, c.CATALOGUE, c.UNIVERSE_ID)
                .from(e)
                .join(c)
                .on(c.CATALOGUE.eq(e.SOURCE), c.CHARACTER_ID.eq(e.ENTRY))
                .where(e.NORMALIZED.oneOf(chunk))
                .fetch { r ->
                    entries.getOrPut(r.value1()!!) { HashSet() } += UniverseFacet.valueOf(r.value2()!!, r.value3()!!)
                }
        }
        val fandoms = fandomsOfEntries(entries.values.flatten().toSet(), characters = true)
        return entries
            .mapValues { (_, of) -> of.flatMapTo(HashSet()) { fandoms[it].orEmpty() } }
            .filterValues { it.isNotEmpty() }
    }

    private companion object {
        /** The keys one statement asks for: the length of its list, not a meaning. */
        const val BATCH = 1000
    }
}
