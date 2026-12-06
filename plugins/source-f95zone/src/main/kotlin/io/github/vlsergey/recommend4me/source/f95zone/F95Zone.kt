package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.contenttype.StandardTags
import io.github.vlsergey.recommend4me.source.BrowserTracking
import io.github.vlsergey.recommend4me.source.CardDecor
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDecor
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.Job
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.NumberRole
import io.github.vlsergey.recommend4me.source.NumberScale
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.PictureDecor
import io.github.vlsergey.recommend4me.source.ReviewDecor
import io.github.vlsergey.recommend4me.source.ScrapeProgress
import io.github.vlsergey.recommend4me.source.SettingDef
import io.github.vlsergey.recommend4me.source.SettingKind
import io.github.vlsergey.recommend4me.source.SitePictures
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceMode
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.source.TextRole
import java.net.URI
import java.net.URLEncoder
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper

/**
 * f95zone.to — adult games. Every mode: the whole catalogue (the feed, then the thread page of every game), the updates
 * since the last time, and the pages the user opens in the browser — thread pages, their reviews, the latest updates
 * page with the names of the tags ([F95Pages]). Its pictures are downloaded as [F95Pictures] says.
 */
class F95Zone private constructor(private val client: SourceClient, private val reading: ReviewReading) :
    Source, BrowserTracking by F95Pages(client, reading), SitePictures by F95Pictures(client) {

    /** The site asked by [http] (SiteClient): the fake sites in the tests. */
    constructor(http: RestClient) : this(SourceClient(JsonMapper.builder().build(), http), ReviewReading())

    override val id = ID
    override val contentType = "games"
    override val homepage = F95Client.BASE
    override val pageDownload = PageDownload { itemId, context -> sync(context).fetchThread(itemId) != null }

    override val catalogueJobs =
        object : CatalogueJobs {
            override val modes = setOf(SourceMode.SCRAPE_ALL, SourceMode.UPDATES)

            override fun scrape(mode: SourceMode, context: SourceContext, job: Job) = sync(context).run(mode, job)

            override fun scrapeProgress(context: SourceContext): ScrapeProgress = F95Sync.progress(context)
        }
    override val migrations = listOf("classpath:db/f95zone")

    override val schema =
        SourceSchema(
            facets =
                listOf(
                    FacetDef(
                        ENGINE,
                        filter = true,
                        onCard = true,
                        searchWeight = 0.7f,
                        none = true,
                        role = FacetRole.FORM,
                    ),
                    FacetDef(
                        STATUS,
                        filter = true,
                        onCard = true,
                        searchWeight = 0.7f,
                        none = true,
                        role = FacetRole.STATUS,
                    ),
                    FacetDef(
                        OTHER,
                        filter = true,
                        onCard = true,
                        searchWeight = 0.7f,
                        none = true,
                        role = FacetRole.FORM,
                    ),
                    // The site's tags: the examples of the normalized tags, one dictionary with the books'
                    StandardTags.TAG.asFacet(TAG),
                    FacetDef(DEVELOPER, searchWeight = 1.0f, onCard = true, names = true, role = FacetRole.AUTHOR),
                    FacetDef(OS),
                    StandardLanguages.LANGUAGE.asFacet(LANGUAGE),
                    FacetDef(CENSORED),
                    FacetDef(VOICED),
                    // Every game of the site is for adults: R to NC-21, which one the model works out of its tags
                    // (user, 2026-10-26); the site says nothing of it, so nothing of it is kept (owner, 2026-12-06)
                    AgeRating.SITE.asFacet(told = AgeRating.toldAlways(AgeRating.between(AgeRating.R, AgeRating.NC21))),
                ),
            numbers =
                listOf(
                    StandardNumbers.LIKES.asNumber(LIKES),
                    StandardNumbers.VIEWS.asNumber(VIEWS),
                    NumberDef(SITE_RATING, NumberScale.LINEAR),
                    NumberDef(VOTES, NumberScale.LOG),
                    NumberDef(THREAD_RATING, NumberScale.LINEAR, sortable = true, role = NumberRole.APPROVAL),
                    NumberDef(REVIEWS, NumberScale.LOG),
                ),
            texts =
                listOf(
                    TextDef(OVERVIEW, block = "text:overview", searchWeight = 0.6f, role = TextRole.DESCRIPTION),
                    TextDef(GENRE, block = "text:genre", searchWeight = 0.7f),
                    TextDef(NOTES, block = "text:notes", searchWeight = 0.5f, role = TextRole.NOTES),
                    TextDef(CHANGELOG_LATEST, searchWeight = 0f, searchByMeaning = true),
                    TextDef(CHANGELOG, searchWeight = 0.4f, spoiler = true),
                    TextDef(ATTRIBUTES, searchWeight = 0.7f),
                ),
            reviews = true,
            versioned = true,
            // A game is chosen by its screenshots
            picturesTell = true,
        )

    override val settings =
        listOf(
            SettingDef(F95Client.COOKIE, secret = true, hint = true),
            SettingDef(F95Client.USER_AGENT, default = F95Client.DEFAULT_USER_AGENT),
            SettingDef(F95Client.REQUEST_DELAY_MS, SettingKind.NUMBER, default = "1500"),
            SettingDef(F95Client.MAX_PAGES, SettingKind.NUMBER, default = "5"),
        )

    override val messages = setOf(F95Sync.NO_COOKIE, F95Sync.COOKIE_REJECTED)

    override fun itemUrl(siteId: String) = F95Client.threadUrl(siteId.toLong())

    /** A developer has no page of their own: the latest games of the site found by their name. */
    override fun valueUrl(facet: String, key: String, name: String) =
        if (facet == DEVELOPER)
            "${F95Client.BASE}/sam/latest_alpha/#/cat=games/page=1/creator=" +
                URLEncoder.encode(name, Charsets.UTF_8).replace("+", "%20")
        else null

    override fun siteIdOf(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull()?.takeIf { it.host?.removePrefix("www.") == "f95zone.to" }
        return uri?.path?.let { THREAD.find(it) }?.groupValues?.get(1)
    }

    override val pageDecor =
        PageDecor(
            panelAfter = ".p-body-header, .p-title",
            // The site's tags are its word: the work's tags, the normalized ones answered on, after them
            facets = listOf(FacetDecor(StandardTags.TAGS.key, after = ".js-tagList")),
            reviews = ReviewDecor("article.f95rv-card", idAttribute = "data-content", idPrefix = "review-"),
            // The pictures of the first post; the others are matched by their files and come to nothing
            pictures = PictureDecor(".message-threadStarterPost .bbWrapper img, article.message-body .bbWrapper img"),
            cards =
                CardDecor(
                    ".resource-tile, .structItem--thread",
                    "a.resource-tile_link, .structItem-title a[href*='/threads/']",
                ),
        )

    private fun sync(context: SourceContext): F95Sync {
        val threads = F95Threads(context.database)
        return F95Sync(
            context,
            client.of(context),
            threads,
            F95Prefixes(context.database),
            F95Games(context, threads, reading::wanted),
            TagNames(context),
        )
    }

    override fun start(context: SourceContext) =
        reading.start(F95Reviews(context, client.of(context), ReviewQueue(context.database)))

    override fun stop() = reading.stop()

    companion object {
        const val ID = "f95zone"

        const val ENGINE = "engine"
        const val STATUS = "status"
        const val OTHER = "other"
        val PREFIX_FACETS = listOf(ENGINE, STATUS, OTHER)
        const val TAG = "tag"
        const val DEVELOPER = "developer"
        const val OS = "os"
        const val LANGUAGE = "language"
        const val CENSORED = "censored"
        const val VOICED = "voiced"
        val ATTRIBUTE_FACETS = listOf(OS, LANGUAGE, CENSORED, VOICED)

        const val LIKES = "likes"
        const val VIEWS = "views"
        const val SITE_RATING = "siteRating"
        const val VOTES = "votes"
        const val THREAD_RATING = "threadRating"
        const val REVIEWS = "reviews"

        const val OVERVIEW = "overview"
        const val GENRE = "genre"
        const val NOTES = "notes"
        const val CHANGELOG_LATEST = "changelogLatest"
        const val CHANGELOG = "changelog"
        const val ATTRIBUTES = "attributes"

        /** "/threads/<slug>.<id>/…" or "/threads/<id>/…", and what follows. */
        internal val THREAD = Regex("^/threads/(?:[^/]*\\.)?(\\d+)/?([^?#]*)")
    }
}
