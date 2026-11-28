package io.github.vlsergey.recommend4me.history

import io.github.vlsergey.recommend4me.api.HistoryApi
import io.github.vlsergey.recommend4me.api.model.HistoryEntry
import io.github.vlsergey.recommend4me.api.model.HistoryPage
import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE USER'S HISTORY: every grade and mark of interest as it stands, of every source of every type, the newest first —
 * a grade given by mistake, its work gone from the list it was given in, is found here and taken back in the work's
 * window. A page at a time, chosen in the database ([HistoryRows]); of the page's works alone the items they are shown
 * by, their titles and the titles the user gave them read, by their keys.
 */
@RestController
class HistoryController(private val stores: Stores, databases: Databases) : HistoryApi {
    private val rows = HistoryRows(databases.dictionaries.dsl)
    private val works = WorkRepository(databases.dictionaries.dsl)

    override fun listHistory(limit: Int, after: String?): ResponseEntity<HistoryPage> {
        val wanted = limit.coerceIn(1, MOST_ENTRIES)
        // One more than shown: whether a page follows
        val page = rows.page(HistoryCursor.parse(after), wanted + 1)
        val shown = page.take(wanted)
        val items = itemsOf(shown)
        val titles = titlesOf(items.values)
        val entries = shown.mapNotNull { row ->
            val key = items[row] ?: return@mapNotNull null
            if (stores.source(key.source) == null) return@mapNotNull null
            val type = stores.typeOf(key.source).id
            val at = row.at.atOffset(ZoneOffset.UTC)
            val title = titles[key] ?: key.id.toString()
            row.grade?.let { g ->
                HistoryEntry(type, key.source, key.id, title, HistoryEntry.Kind.GRADE, at, g.grade, g.version)
            }
                ?: HistoryEntry(
                    type,
                    key.source,
                    key.id,
                    title,
                    HistoryEntry.Kind.INTEREST,
                    at,
                    interesting = row.interesting,
                )
        }
        val next = if (page.size > wanted) shown.lastOrNull()?.cursor?.toString() else null
        return ResponseEntity.ok(HistoryPage(entries, next))
    }

    /**
     * The item every row is shown by: of a grade, the one it was given through; of a mark, of the work's items, the
     * first by its key — as a work is named.
     */
    private fun itemsOf(page: List<HistoryRow>): Map<HistoryRow, ItemKey> {
        val sources = stores.sources.map { it.id }
        val marked = page.filter { it.grade == null }.map { it.work }
        val ofWorks = works.itemsOf(marked, sources)
        return page
            .mapNotNull { row ->
                val key =
                    row.grade?.let { ItemKey(it.source, it.item) }
                        ?: ofWorks[row.work]?.minWithOrNull(compareBy({ it.source }, { it.id }))
                key?.let { row to it }
            }
            .toMap()
    }

    /** The titles of the [keys], the user's over the site's: by their keys, a source at a time. */
    private fun titlesOf(keys: Collection<ItemKey>): Map<ItemKey, String> =
        keys
            .groupBy({ it.source }, { it.id })
            .flatMap { (source, ids) ->
                val s = stores.source(source) ?: return@flatMap emptyList()
                val heads = s.items.heads(ids)
                val fields = s.corrections.fieldsOf(ids)
                ids.mapNotNull { id ->
                    heads[id]?.let { ItemKey(source, id) to Corrected.title(it.title, fields[id].orEmpty()) }
                }
            }
            .toMap()
}

/** The most entries the history is asked for at once. */
private const val MOST_ENTRIES = 1000
