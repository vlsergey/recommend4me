package db.dictionaries

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.series.SiteSeriesRef
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V61__series_alone_sites_counted::class.java)

/**
 * A source of series a migration of the dictionaries reads: its id, its file without its `.mv.db`, its facet of them.
 */
class SeriesSourceFile(val id: String, val file: Path, val facet: String)

/**
 * HOW MANY SITES OF EVERY NORMALIZED SERIES KEPT HAVE A WORK OF THEIR OWN, COUNTED (owner, 2026-12-03: the series
 * filtered by how many sites have works not linked to others): of every source's file [sources] — opened by a
 * connection of its own and closed before the application opens it — every item of a series of its site; of the
 * dictionaries the work of each, the sites of every item of those works and the normalized series every series of a
 * site is bound to. A site's series has a work alone when no other site has an item of it ([SiteSeriesWorks]); the
 * series of each counted and written ([NormalizedSeries]'s `alone_sites`), a thousand at a time, each portion kept as
 * it is done and told in the log. A migration of the application's own code, given the files it reads; what it writes
 * the application writes of every series it makes anew ([SeriesColumns]).
 */
@Suppress("ClassName")
class V61__series_alone_sites_counted(private val sources: List<SeriesSourceFile>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        // Every item of a series of a site: item to the series of its site it is of
        val seriesOfItem = HashMap<ItemKey, MutableList<SiteSeriesRef>>()
        sources
            .filter { Files.exists(Path.of("${it.file}.mv.db")) }
            .forEach { s -> fileOf(s.file).use { itemsOfSeries(s, it, seriesOfItem) } }
        val workOf = HashMap<ItemKey, Long>()
        streamed(c, "SELECT source, item, normalized FROM site_work") {
            val item = ItemKey(it.getString("source"), it.getLong("item"))
            if (item in seriesOfItem) workOf[item] = it.getLong("normalized")
        }
        val works = workOf.values.toHashSet()
        val sitesOfWork = HashMap<Long, MutableSet<String>>()
        streamed(c, "SELECT source, normalized FROM site_work") {
            val work = it.getLong("normalized")
            if (work in works) sitesOfWork.getOrPut(work) { HashSet() } += it.getString("source")
        }
        val normalizedOf = HashMap<SiteSeriesRef, Long>()
        streamed(c, "SELECT source, series_key, normalized FROM site_series") {
            normalizedOf[SiteSeriesRef(it.getString("source"), it.getString("series_key"))] = it.getLong("normalized")
        }
        // Of every normalized series, the sites whose series has a work no other site has an item of
        val aloneSites = HashMap<Long, MutableSet<String>>()
        seriesOfItem.forEach { (item, refs) ->
            val work = workOf[item] ?: return@forEach
            if (sitesOfWork[work].orEmpty().any { it != item.source }) return@forEach
            refs.forEach { ref -> normalizedOf[ref]?.let { aloneSites.getOrPut(it) { HashSet() } += ref.source } }
        }
        log.info(
            "{} normalized series with works of a site alone, of {} items of a series",
            aloneSites.size,
            workOf.size,
        )
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            write(c, aloneSites.mapValues { it.value.size })
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** Of the source [s] read by the connection [c], every item of a series of its site, put in [into]. */
    private fun itemsOfSeries(
        s: SeriesSourceFile,
        c: Connection,
        into: MutableMap<ItemKey, MutableList<SiteSeriesRef>>,
    ) {
        c.prepareStatement("SELECT item_id, value_key FROM item_facet WHERE facet = ?").use { st ->
            st.setString(1, s.facet)
            st.executeQuery().use { rs ->
                while (rs.next()) into.getOrPut(ItemKey(s.id, rs.getLong(1))) { ArrayList() } +=
                    SiteSeriesRef(s.id, rs.getString(2))
            }
        }
        log.info("{}: {} items of a series of the site", s.id, into.keys.count { it.source == s.id })
    }

    /** Every series' [counts] written, a portion at a time, each kept as it is done. */
    private fun write(c: Connection, counts: Map<Long, Int>) {
        val progress = LoggedProgress(log, "normalized series' sites of works alone counted", counts.size.toLong())
        c.prepareStatement("UPDATE normalized_series SET alone_sites = ? WHERE id = ?").use { update ->
            counts.entries.chunked(PORTION).forEach { portion ->
                portion.forEach { (series, sites) ->
                    update.setInt(1, sites)
                    update.setLong(2, series)
                    update.addBatch()
                }
                update.executeBatch()
                c.commit()
                progress.advance(portion.size.toLong())
            }
        }
        progress.ended()
    }

    private companion object {
        /** The series of one portion: kept together, a commit each. */
        const val PORTION = 1000
    }
}
