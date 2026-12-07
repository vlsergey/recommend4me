package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.scenario.picture.HostedPictures
import io.github.vlsergey.recommend4me.scenario.site.SitePage
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.Job
import io.github.vlsergey.recommend4me.source.JobCancelled
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.PageParser
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.source.ScrapeProgress
import io.github.vlsergey.recommend4me.source.SettingDef
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import java.time.Instant
import java.util.Collections
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean

/**
 * The plugins of the two sites of the tests ("alpha", "beta"): a site read in the browser, [Alpha], and one the
 * application scrapes itself, [Beta]; texts encoded by their words.
 */
@TestConfiguration
class TwoSitesPlugins {
    @Bean fun alpha(): Source = Alpha()

    @Bean fun beta(): Source = Beta()

    /**
     * A site read in the browser: pages of a work ([SitePage]) of its title, tags — "<key>=<name>", "<key>=" of one it
     * names none, "<key>" of one named as its key —, annotation, pictures — the cover and the screenshots after it, by
     * commas —, a review, its authors and its betas "<key>:<name>,…"; an author's page of the places on the web it
     * lists as theirs, "places: <address>,…". Its parser's version can be raised: from version 2 it reads the title in
     * capitals.
     */
    class Alpha : Source {
        override val id = "alpha"
        override val contentType = "books"
        override val homepage = "https://alpha.example"
        /** The columns of its texts in the item's row. */
        override val migrations = listOf("classpath:db/test-sites")

        override val pageDecor: PageDecor? = null
        override val schema =
            SourceSchema(
                facets =
                    listOf(
                        Books.TAG.asFacet(),
                        Books.AUTHOR.asFacet(byName = "name:"),
                        FacetDef("beta", people = true),
                    ),
                numbers = listOf(StandardNumbers.WORDS.asNumber()),
                texts = listOf(TextDef("annotation", block = "text:annotation")),
                reviews = true,
            )
        override val pageDownload: PageDownload? = null

        override val catalogueJobs: CatalogueJobs? = null
        override val capturePatterns = listOf(Regex("https://alpha\\.example/(work|author)/.*"))

        override fun itemUrl(siteId: String) = "https://alpha.example/work/$siteId"

        /** An author's page on the site: the author's key after it in the address. */
        private val authorPage = "https://alpha.example/author/"

        override val parserVersion: Int
            get() = version

        /** Of the ways set ([ways]), those; else the one way of its [version]. */
        override val parsers: List<PageParser>
            get() = ways ?: listOf(PageParser(null, version))

        override fun capture(page: CapturedPage, context: SourceContext): List<Long> {
            if (page.url.startsWith(authorPage)) {
                val places = SitePage.read(page.html).only("places").list("places")
                context.authorPlaces(page.url.removePrefix(authorPage), places)
                return emptyList()
            }
            val read =
                SitePage.read(page.html).only("title", "tags", "annotation", "pictures", "review", "authors", "beta")
            val site = SitePage.workOf(page.url)
            val title = read["title"]
            val pictures = read.list("pictures")
            val review = read["review"]
            val id =
                context.items
                    .upsert(
                        ItemHead(
                            site,
                            itemUrl(site),
                            if (PageParser.of(parsers, page.capturedAt).version >= 2) title.uppercase() else title,
                            updatedAt = Instant.parse("2026-01-01T00:00:00Z"),
                        ),
                        page.capturedAt,
                    )
                    .id
            context.items.setFacet(id, Books.TAG.key, read.list("tags").map(::tag))
            context.items.setTexts(id, mapOf("annotation" to read["annotation"]))
            read.named("authors").takeIf { it.isNotEmpty() }?.let { context.items.setFacet(id, Books.AUTHOR.key, it) }
            read.named("beta").takeIf { it.isNotEmpty() }?.let { context.items.setFacet(id, "beta", it) }
            if (pictures.isNotEmpty()) context.items.setPictures(id, pictures.map { "${HostedPictures.BASE}/$it" })
            if (review.isNotBlank())
                context.items.saveReviews(id, listOf(ReviewData("r1", "reader", null, review, null)))
            return listOf(id)
        }

        /** A tag as the page writes it: "<key>=<name>", "<key>=" of a tag it names none, "<key>" named as its key. */
        private fun tag(written: String) =
            if ('=' in written) FacetValue(written.substringBefore('='), written.substringAfter('=').ifEmpty { null })
            else FacetValue(written, written)

        companion object {
            @Volatile var version = 1

            /**
             * The ways of reading of the site by the date of a page, when set: the site changed the form of its pages.
             */
            @Volatile var ways: List<PageParser>? = null
        }
    }

    /**
     * A site the application scrapes: a job of the whole catalogue writes three works and waits till it is stopped; a
     * job of the updates writes one and ends. The page of a work it is asked to refresh is "loaded" and remembered.
     */
    class Beta : Source {
        override val id = "beta"
        override val contentType = "books"
        override val homepage = "https://beta.example"
        /** The columns of its texts in the item's row. */
        override val migrations = listOf("classpath:db/test-sites")

        override val pageDecor: PageDecor? = null
        override val schema =
            SourceSchema(
                facets = listOf(Books.TAG.asFacet(), Books.AUTHOR.asFacet(byName = "name:")),
                numbers = listOf(StandardNumbers.CHARS.asNumber()),
                texts = listOf(TextDef("annotation", block = "text:annotation")),
            )
        override val pageDownload = PageDownload(::refresh)

        override val catalogueJobs =
            object : CatalogueJobs {
                override val modes = setOf(SourceMode.SCRAPE_ALL, SourceMode.UPDATES)

                override fun scrape(mode: SourceMode, context: SourceContext, job: Job) =
                    this@Beta.scrape(mode, context, job)

                // The catalogue of the tests tells nothing of how far it is loaded
                override fun scrapeProgress(context: SourceContext): ScrapeProgress? = null
            }
        override val capturePatterns = listOf(Regex("https://beta\\.example/work/.*"))

        override fun itemUrl(siteId: String) = "https://beta.example/work/$siteId"

        override fun valueUrl(facet: String, key: String, name: String) =
            if (facet == Books.AUTHOR.key) "https://beta.example/author/$key" else null

        override fun authorOf(url: String): String? =
            Regex("^https://beta\\.example/author/([^/?#]+)").find(url)?.groupValues?.get(1)

        override val settings = listOf(SettingDef("cookie", secret = true), SettingDef("delay", default = "5"))

        override fun capture(page: CapturedPage, context: SourceContext): List<Long> {
            val read = SitePage.read(page.html).only("title", "tags", "annotation", "authors")
            val site = SitePage.workOf(page.url)
            val id = write(context, site, read["title"], read["tags"], read["annotation"], page.capturedAt)
            read.named("authors").takeIf { it.isNotEmpty() }?.let { context.items.setFacet(id, Books.AUTHOR.key, it) }
            return listOf(id)
        }

        /** The work the site names [site] written: its number. */
        private fun write(
            context: SourceContext,
            site: String,
            title: String,
            tags: String,
            annotation: String,
            now: Instant,
        ): Long {
            val id =
                context.items
                    .upsert(
                        ItemHead(site, itemUrl(site), title, updatedAt = Instant.parse("2026-01-01T00:00:00Z")),
                        now,
                    )
                    .id
            context.items.setFacet(
                id,
                Books.TAG.key,
                tags.split(',').filter { it.isNotBlank() }.map { FacetValue(it, it) },
            )
            context.items.setTexts(id, mapOf("annotation" to annotation))
            return id
        }

        private fun scrape(mode: SourceMode, context: SourceContext, job: Job) {
            if (mode == SourceMode.UPDATES) {
                write(context, "u1", "An update", "ocean", "News from the sea", Instant.now())
                job.found(1)
                return
            }
            job.phase("catalogue", total = 3)
            (1..3).forEach { k ->
                write(context, "s$k", "Scraped $k", "ocean", "A scraped tale of the sea $k", Instant.now())
                job.progress(k, 3)
            }
            job.found(3)
            // The rest of a long catalogue: till the user stops it — the scenario stops it before it runs
            check(job.cancelled) { "a job of the whole catalogue of the tests runs till it is stopped" }
            throw JobCancelled()
        }

        private fun refresh(itemId: Long, context: SourceContext): Boolean {
            refreshed += itemId
            val site = context.items.find(itemId)?.siteId
            context.items.setTexts(itemId, mapOf("annotation" to "The whole page of $site, loaded on the user's press"))
            return true
        }

        companion object {
            val refreshed: MutableList<Long> = Collections.synchronizedList(ArrayList())
        }
    }
}
