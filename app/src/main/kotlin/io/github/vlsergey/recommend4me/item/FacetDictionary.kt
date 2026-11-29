package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.scanned
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_DESCRIPTION
import java.sql.ResultSet
import org.jooq.DSLContext

/**
 * THE DICTIONARY OF THE FACETS' VALUES of one source, as its source database holds it: what the site names every value
 * and what it says the value means. Which are synonyms of which, and under which: [FacetValueRelations].
 */
interface FacetDictionary {
    /**
     * The names of the facet's values written where new or changed. One writer at a time: a page's reading and the
     * chances made after an answer name the same values at once, and H2's MERGE of two of them is no merge — the second
     * insert breaks the primary key.
     */
    fun nameFacetValues(facet: String, names: Map<String, String>)

    /**
     * The names of the values [keys] of a facet; a key without a name has none here. Every key looked up by the table's
     * key, asked whole ([WholeKeys]): H2 takes a list of keys bound to the query not for the primary key but for a
     * condition of every row of the facet.
     */
    fun facetNames(facet: String, keys: Collection<String>): Map<String, String>

    /** Every named value of one facet: key to name. */
    fun facetNames(reads: WholeReads, facet: String): Map<String, String>

    /**
     * The names of the values [wanted] of every facet, facet to keys, every key looked up by the table's key. Facet to
     * key to name.
     */
    fun facetNames(wanted: Map<String, Collection<String>>): Map<String, Map<String, String>>

    /** The keys of the facet's values named each of the [names], by the index of the names: name to its keys. */
    fun keysNamed(facet: String, names: Collection<String>): Map<String, List<String>>

    /**
     * The keys of the facet's values named alike each of the [names] — of one [NameKey] — by the index of the names'
     * keys: name to its keys.
     */
    fun keysNamedAlike(facet: String, names: Collection<String>): Map<String, List<String>>

    /** Every named value of every facet: facet to key to name. */
    fun allFacetNames(reads: WholeReads): Map<String, Map<String, String>>

    /**
     * What the site says the facet's values mean, written where new or changed; one writer at a time, as of the names.
     */
    fun describeFacetValues(facet: String, descriptions: Map<String, String>)

    /** What the site says the values [keys] of a facet mean: key to description. */
    fun facetDescriptions(facet: String, keys: Collection<String>): Map<String, String>
}

/** The [FacetDictionary] of the source database [db]; one writer at a time of its names and descriptions. */
internal class FacetDictionaryRepository(private val db: DSLContext) : FacetDictionary {

    @Synchronized
    override fun nameFacetValues(facet: String, names: Map<String, String>) {
        if (names.isEmpty()) return
        val known = facetNames(facet, names.keys)
        names
            .filter { (key, name) -> known[key] != name }
            .forEach { (key, name) ->
                db.insertInto(FACET_VALUE)
                    .set(FACET_VALUE.FACET, facet)
                    .set(FACET_VALUE.VALUE_KEY, key.take(VALUE_KEY_LENGTH))
                    .set(FACET_VALUE.NAME, name.take(NAME_LENGTH))
                    .set(FACET_VALUE.NAME_KEY, NameKey.of(name).take(NAME_LENGTH))
                    .onDuplicateKeyUpdate()
                    .set(FACET_VALUE.NAME, name.take(NAME_LENGTH))
                    .set(FACET_VALUE.NAME_KEY, NameKey.of(name).take(NAME_LENGTH))
                    .execute()
            }
    }

    /**
     * The names of the facet's values [keys], each looked up by the table's key, asked whole ([WholeKeys]): never every
     * row of the facet read to pick out the keys asked (2026-11-29: the site's tags of a page of pairs, every name of
     * the site read twice a page, 2.4 s).
     */
    override fun facetNames(facet: String, keys: Collection<String>): Map<String, String> =
        keys.distinct().chunked(BATCH).fold(HashMap()) { out, chunk ->
            db.select(FACET_VALUE.VALUE_KEY, FACET_VALUE.NAME)
                .from(FACET_VALUE)
                .where(WholeKeys.of(FACET_VALUE.FACET, FACET_VALUE.VALUE_KEY, facet, chunk))
                .forEach { out[it.value1()!!] = it.value2()!! }
            out
        }

    /** The names of every value of the facet, of one pass over the table ([scan]). */
    private fun namesInOnePass(facet: String): Map<String, String> {
        val out = HashMap<String, String>()
        scan("SELECT facet, value_key, name FROM facet_value") { r ->
            if (r.getString("facet") == facet) out[r.getString("value_key")] = r.getString("name")
        }
        return out
    }

    /**
     * Every row of the table [sql] reads, handed to [row]: the table's own rows in the order they are kept, no
     * condition and no order of a key — by JDBC, not jOOQ's records. A table keyed by text keeps its rows by a number
     * of its own: a reading by its key, or by a facet, takes them a row at a time by that number, a seek of the disk
     * each (2026-11-23: the descriptions of every site's fandom by their keys, 6 s of every request of the universes
     * alike); read whole, they come page after page. Read whole by the statement, not lazily: a lazy reading of H2 as
     * the site's pages write the table lost a part of the file under it ("Chunk not found").
     */
    private fun scan(sql: String, row: (ResultSet) -> Unit) = db.scanned(sql, row)

    override fun facetNames(reads: WholeReads, facet: String): Map<String, String> =
        reads.reading("every name of the facet $facet") { namesInOnePass(facet) }

    override fun facetNames(wanted: Map<String, Collection<String>>): Map<String, Map<String, String>> =
        wanted.mapValues { (facet, keys) ->
            facetNames(facet, keys)
        }

    /** One lookup a name, by the index of the names: H2 matches a list bound to the query against every row. */
    override fun keysNamed(facet: String, names: Collection<String>): Map<String, List<String>> =
        names
            .distinct()
            .associateWith { name ->
                db.select(FACET_VALUE.VALUE_KEY)
                    .from(FACET_VALUE)
                    .where(FACET_VALUE.FACET.eq(facet), FACET_VALUE.NAME.eq(name.take(NAME_LENGTH)))
                    .fetch(FACET_VALUE.VALUE_KEY)
                    .filterNotNull()
            }
            .filterValues { it.isNotEmpty() }

    override fun keysNamedAlike(facet: String, names: Collection<String>): Map<String, List<String>> =
        names
            .distinct()
            .associateWith { name ->
                db.select(FACET_VALUE.VALUE_KEY)
                    .from(FACET_VALUE)
                    .where(FACET_VALUE.FACET.eq(facet), FACET_VALUE.NAME_KEY.eq(NameKey.of(name).take(NAME_LENGTH)))
                    .fetch(FACET_VALUE.VALUE_KEY)
                    .filterNotNull()
            }
            .filterValues { it.isNotEmpty() }

    override fun allFacetNames(reads: WholeReads): Map<String, Map<String, String>> {
        reads.check("every name of every facet")
        val out = HashMap<String, HashMap<String, String>>()
        scan("SELECT facet, value_key, name FROM facet_value") { r ->
            out.getOrPut(r.getString("facet")) { HashMap() }[r.getString("value_key")] = r.getString("name")
        }
        return out
    }

    @Synchronized
    override fun describeFacetValues(facet: String, descriptions: Map<String, String>) {
        if (descriptions.isEmpty()) return
        val d = FACET_VALUE_DESCRIPTION
        val known = facetDescriptions(facet, descriptions.keys)
        descriptions
            .filter { (key, text) -> known[key] != text }
            .forEach { (key, text) ->
                db.insertInto(d)
                    .set(d.FACET, facet)
                    .set(d.VALUE_KEY, key.take(VALUE_KEY_LENGTH))
                    .set(d.DESCRIPTION, text.take(DESCRIPTION_LENGTH))
                    .onDuplicateKeyUpdate()
                    .set(d.DESCRIPTION, text.take(DESCRIPTION_LENGTH))
                    .execute()
            }
    }

    /** What the site says the values [keys] of the facet mean, each looked up by the table's key ([WholeKeys]). */
    override fun facetDescriptions(facet: String, keys: Collection<String>): Map<String, String> {
        val d = FACET_VALUE_DESCRIPTION
        return keys.distinct().chunked(BATCH).fold(HashMap()) { out, chunk ->
            db.select(d.VALUE_KEY, d.DESCRIPTION)
                .from(d)
                .where(WholeKeys.of(d.FACET, d.VALUE_KEY, facet, chunk))
                .forEach { out[it.value1()!!] = it.value2()!! }
            out
        }
    }

    private companion object {
        /** The longest description of a value the table holds (`VARCHAR(4000)`). */
        const val DESCRIPTION_LENGTH = 4000

        /** The keys asked of the table by one query. */
        const val BATCH = 1000
    }
}
