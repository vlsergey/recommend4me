package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.draft.DictionaryChange
import io.github.vlsergey.recommend4me.draft.DictionaryKind
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import org.jooq.DSLContext

/**
 * THE DOCUMENTS OF THE LIST A CHANGE OF THE DICTIONARIES REACHES (2026-11-23): of the changes of the journal
 * ([io.github.vlsergey.recommend4me.draft.DictionaryChanges]) — a universe or a tag whose meaning to its works changed,
 * a site's fandom or tag bound anew — the items whose documents hold one of them: of a value of the layer, as drafted,
 * answered or given by a model — a universe holds every universe above it, the documents of the universes under it are
 * among its own —; of a site's value, as the site said it. Found in the index itself, by the values it holds, not by
 * the works of the databases; [ListRelisting] asks them to be written anew, and [ListIndexing] writes what their drafts
 * make otherwise, the rest compared and left. A change of a dictionary names no work, and a writing of every work is
 * never begun by one.
 */
internal object ListDictionary {

    /** The items of the [type] whose documents in its [index] hold a value one of the [changes] is of. */
    fun reached(type: TypeStore, index: ListIndex, changes: Collection<DictionaryChange>): List<ItemKey> {
        val values = valuesOf(type, changes)
        return if (values.isEmpty()) emptyList() else index.written { holding(it, values) }
    }

    /** The values the [changes] are of, as the documents hold them: of every source they may be in, its facet's id. */
    private fun valuesOf(type: TypeStore, changes: Collection<DictionaryChange>): Set<Pair<String, String>> =
        changes.flatMapTo(HashSet()) { change ->
            type.sources
                .filter { change.source == null || it.id == change.source }
                .flatMap { s ->
                    facetsOf(s, change.kind, site = change.source != null).map {
                        FeatureNames.facetId(s.source, it) to change.key
                    }
                }
        }

    /**
     * Of the source [s], the facets a value of the dictionary [kind] is held in: the layer's it is drafted into, or the
     * site's own it is drafted of when [site].
     */
    private fun facetsOf(s: SourceStore, kind: DictionaryKind, site: Boolean): List<FacetDef> {
        val schema = s.schema
        return when (kind) {
            DictionaryKind.UNIVERSE ->
                listOfNotNull(
                    if (site) UniverseFacet.fandomFacet(schema)?.let(schema::facet) else schema.facet(UniverseFacet.KEY)
                )
            DictionaryKind.TAG -> {
                val layer = schema.facets.filter { it.examplesFrom != null }
                if (site) layer.mapNotNull { def -> def.examplesFrom?.let(schema::facet) } else layer
            }
        }
    }

    /**
     * The items whose documents hold one of the [values] (facet's id, value), by their keys: the values appended to a
     * table of the writing's connection, temporary, and joined.
     */
    private fun holding(db: DSLContext, values: Set<Pair<String, String>>): List<ItemKey> {
        db.execute("CREATE TEMPORARY TABLE IF NOT EXISTS $CHANGED (facet VARCHAR NOT NULL, value_key VARCHAR NOT NULL)")
        try {
            values.chunked(ListIndex.BATCH).forEach { chunk ->
                db.batch(chunk.map { (facet, key) -> db.query("INSERT INTO $CHANGED VALUES (?, ?)", facet, key) })
                    .execute()
            }
            return db.fetch(
                    "SELECT DISTINCT v.item_key FROM item_value v JOIN $CHANGED c " +
                        "ON v.facet = c.facet AND v.value_key = c.value_key"
                )
                .map { ItemKey.parse(it.get(0, String::class.java)) }
        } finally {
            db.execute("DELETE FROM $CHANGED")
        }
    }

    /** The temporary table of the values changed, of the writing's connection. */
    private const val CHANGED = "temp.main.changed_value"
}
