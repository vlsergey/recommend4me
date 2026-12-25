package io.github.vlsergey.recommend4me.series

import io.github.vlsergey.recommend4me.author.AuthorRepository
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.GroupTopRepository
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/**
 * Which series the list shows by their titles, their sites, the user's word, the pages to be visited and the sites of
 * works of their own — chosen in the database, the most works first — and the series kept: of every work, of every
 * series its works and sites.
 */
class SeriesFilterTest {
    @TempDir lateinit var folder: Path

    private fun made(
        title: String,
        works: Set<Long>,
        vararg sources: String,
        said: Boolean = false,
        toVisit: Boolean = false,
        aloneSites: Int = 0,
    ) =
        MadeSeries(
            id = null,
            works = works,
            sites = sources.map { SiteSeriesRef(it, title) }.toSet(),
            title = title,
            titles = "$title\n$title of the site",
            byHand = said,
            toVisit = toVisit,
            aloneSites = aloneSites,
            worksChanged = true,
        )

    /** Four series of seven works written, of their numbers: "a", "b", "c", "d" — and the works. */
    private fun <T> written(test: (NormalizedSeriesRepository, List<Long>, List<Long>, Database) -> T): T =
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { dictionaries ->
            val works = WorkRepository(dictionaries.dsl)
            val now = Instant.now()
            val w = (1..7L).map { works.of(ItemKey("ficbook", it), now) }
            val series = NormalizedSeriesRepository(dictionaries.dsl, "books")
            val ids =
                series.write(
                    listOf(
                        made("a", setOf(w[0]), "ficbook"),
                        made("b", setOf(w[1], w[2], w[3]), "ficbook", "author.today", toVisit = true, aloneSites = 2),
                        made("c", setOf(w[4], w[5]), "author.today", said = true, aloneSites = 1),
                        made("d", setOf(w[6]), said = true),
                    ),
                    emptyList(),
                    now,
                )
            test(series, ids, w, dictionaries)
        }

    @Test
    fun `of every site with it, without it or whatever, of the user's word, of a page to be visited, of a title`() =
        written { series, ids, _, dictionaries ->
            val a = ids[0]
            val b = ids[1]
            val c = ids[2]
            val d = ids[3]
            fun let(filter: SeriesFilter) = series.list.page(filter, 0, 10).second.map { it.id }

            // The most works first, of as many by the title
            assertEquals(listOf(b, c, a, d), let(SeriesFilter()))
            assertEquals(4, series.list.page(SeriesFilter(), 1, 2).first)
            assertEquals(listOf(c, a), series.list.page(SeriesFilter(), 1, 2).second.map { it.id })
            assertEquals(listOf(b, a), let(SeriesFilter(with = listOf("ficbook"))))
            assertEquals(listOf(c, d), let(SeriesFilter(without = listOf("ficbook"))))
            assertEquals(listOf(b), let(SeriesFilter(with = listOf("ficbook", "author.today"))))
            assertEquals(listOf(c, d), let(SeriesFilter(said = true)))
            assertEquals(listOf(c), let(SeriesFilter(with = listOf("author.today"), said = true)))
            // By how many sites have it: none of the user's word alone, one, two
            assertEquals(listOf(b, c, a), let(SeriesFilter(minSites = 1)))
            assertEquals(listOf(b), let(SeriesFilter(minSites = 2)))
            assertEquals(listOf(b), let(SeriesFilter(toVisit = true)))
            assertEquals(listOf(c), let(SeriesFilter(search = "C OF THE")))
            assertEquals(emptyList(), let(SeriesFilter(minSites = 3)))
            // By how many sites have works of their own, no other site having them
            assertEquals(listOf(b, c), let(SeriesFilter(minAloneSites = 1)))
            assertEquals(listOf(b), let(SeriesFilter(minAloneSites = 2)))
            // Of no other type
            assertEquals(
                emptyList(),
                NormalizedSeriesRepository(dictionaries.dsl, "games").list.page(SeriesFilter(), 0, 10).second,
            )
        }

    @Test
    fun `newer word dates survive late delivery and stay pending if a change overlaps a computation`() =
        written { series, ids, _, dictionaries ->
            val authors = AuthorRepository(dictionaries.dsl) {}
            val tops = GroupTopRepository(dictionaries.dsl)
            val start = Instant.now().plusSeconds(1)
            authors.bindNew("site", listOf("a", "b"), start)
            val both = authors.bindingsOf("site", listOf("a", "b"))
            val author = both.getValue("b")
            val cycle = ids.first()
            authors.works.mannerMade(both.values, start)
            series.mannerMade(ids, start)
            val latest = start.plusSeconds(3)
            listOf(latest, start.plusSeconds(1)).forEach { at ->
                tops.wordsChanged(MannerGroup.AUTHOR, listOf(author, author), at)
                tops.wordsChanged(MannerGroup.SERIES, listOf(cycle, cycle), at)
            }
            val during = start.plusSeconds(2)
            authors.works.mannerMade(listOf(author), during)
            series.mannerMade(listOf(cycle), during)
            assertEquals(listOf(author), authors.works.mannerWaiting(WAITING))
            assertEquals(listOf(cycle), series.mannerWaiting(WAITING))
            authors.works.mannerMade(listOf(author), latest)
            series.mannerMade(listOf(cycle), latest)
            assertEquals(emptyList(), authors.works.mannerWaiting(WAITING))
            assertEquals(emptyList(), series.mannerWaiting(WAITING))
        }

    @Test
    fun `read by the keys either way, made anew of a work and a site moved, a series gone`() =
        written { series, ids, w, _ ->
            val now = Instant.now()
            val a = ids[0]
            val b = ids[1]
            val c = ids[2]
            val d = ids[3]
            // Read by the keys either way: the series of a work, the works and the sites of a series
            assertEquals(mapOf(w[1] to b, w[6] to d), series.ofWorks(listOf(w[1], w[6])))
            assertEquals(setOf(w[4], w[5]), series.worksOf(listOf(c)).getValue(c))
            assertEquals(
                mapOf(SiteSeriesRef("author.today", "b") to b),
                series.ofSites(listOf(SiteSeriesRef("author.today", "b"))),
            )

            // Made anew: a work and a site moved to another series, a series gone with what it held
            series.write(
                listOf(
                    made("a", setOf(w[0], w[1]), "ficbook").let {
                        MadeSeries(
                            a,
                            it.works,
                            it.sites + SiteSeriesRef("ficbook", "b"),
                            "a",
                            "a",
                            false,
                            false,
                            0,
                            true,
                        )
                    }
                ),
                listOf(d),
                now,
            )
            assertEquals(mapOf(w[1] to a), series.ofWorks(listOf(w[1], w[6])))
            assertEquals(
                setOf(SiteSeriesRef("ficbook", "a"), SiteSeriesRef("ficbook", "b")),
                series.sitesOf(listOf(a)).getValue(a).toSet(),
            )
            assertEquals(listOf(SiteSeriesRef("author.today", "b")), series.sitesOf(listOf(b)).getValue(b))
            assertEquals(setOf(a, b, c), series.list.entries(listOf(a, b, c, d)).keys)
            // Their lists of works changed after their manners were made: every one waits, then none once made
            assertEquals(setOf(a, b, c), series.mannerWaiting(WAITING).filter { it in setOf(a, b, c) }.toSet())
            series.mannerMade(listOf(a, b, c), now.plusSeconds(1))
            assertEquals(emptyList(), series.mannerWaiting(WAITING).filter { it in setOf(a, b, c) })
            val streamed = HashMap<Long, List<Long>>()
            series.forEachSeries { id, of -> streamed[id] = of }
            assertEquals(listOf(w[0], w[1]), streamed[a])
        }
}

/** The series read waiting at most: more than the test's own and those of the others' at once. */
private const val WAITING = 10_000
