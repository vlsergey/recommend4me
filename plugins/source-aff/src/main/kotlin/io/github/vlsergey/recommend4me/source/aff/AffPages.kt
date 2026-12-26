package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.ANNOTATION
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.AUTHOR
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.PARTS
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.READING
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.RECOMMENDED
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.REVIEWS
import io.github.vlsergey.recommend4me.source.aff.Aff.Companion.VIEWS
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Reads the pages of adult-fanfiction.org and writes what they say: the cards of a list (an archive's latest, a
 * category, a search; an author's works, [AffProfiles]), a work's page — its header and the chapter it shows, every
 * chapter named — and its reviews; the site's legend of its codes, where a page shows it ([AffFields.legend]); the
 * pages of the categories it links ([AffCategories]). A work is written by its card: its page and its reviews add to a
 * work known by one.
 */
class AffPages(
    private val context: SourceContext,
    private val categories: (Document) -> Unit = { AffCategories(context.database).learn(AffCategories.links(it)) },
) {

    private val items = context.items
    private val fields = AffFields(items)
    private val profiles = AffProfiles(items, fields)
    private val chapters = AffChapters(items)

    /** The works the page wrote, by their numbers. */
    fun read(page: CapturedPage, keepForRetry: Boolean = false): List<Long> {
        val doc = Jsoup.parse(page.html, page.url)
        val path = runCatching { URI(page.url).path }.getOrDefault("")
        val site = if (path == "/story.php") AffStoryAddress.work(doc, page.url) else Aff.workOf(page.url)
        if (keepForRetry && page.url.substringBefore('#').endsWith("/story.php")) {
            val id = site?.let(items::idOf)
            if (page.rereading || id == null) return chapters.recover(doc, site, id)
        }
        val touched = LinkedHashSet<Long>()
        touched += cards(doc, page.capturedAt)
        touched += profiles.read(doc, page.url, page.capturedAt)
        fields.legend(doc)
        categories(doc)
        // A work's own pages of a work known by its card alone
        val id = site?.let(items::idOf)
        if (site != null && id != null) {
            if (path.endsWith("/story.php") && work(doc, site, page.capturedAt)) touched += id
            if (path.endsWith("/reviews.php") && reviews(doc, id)) touched += id
        }
        return touched.toList()
    }

    // --- Cards of a list ---

    private fun cards(doc: Document, now: Instant): List<Long> = doc.select(CARD).mapNotNull { card -> card(card, now) }

    /** The work of a card, written whole; its number. None of a card that names no work. */
    private fun card(card: Element, now: Instant): Long? {
        val link = card.selectFirst("a.story-title")
        val site = link?.let { Aff.workOf(it.absUrl("href")) }
        val title = link?.text()?.trim()?.ifEmpty { null }
        val codes = card.select("span.story-tag").map { it.text().trim() }.filter { it.isNotEmpty() }
        return if (site == null || title == null) null else write(card, site, title, codes, now)
    }

    /**
     * The work the site names [site] of the [card] written whole: its head, author, place, rating, statistics,
     * description, codes; its number.
     */
    private fun write(card: Element, site: String, title: String, codes: List<String>, now: Instant): Long {
        val meta = metaOf(card.select("div.story-meta-item"))
        val updated = (meta["Updated"] ?: meta["Published"])?.let(::cardDate)
        val id = items.upsert(ItemHead(site, Aff.workUrl(site), title, updatedAt = updated), now).id
        fields.archive(id, site.substringBeforeLast('-'))
        author(id, card.selectFirst("a.story-author"))
        card.selectFirst("div.story-location")?.let { location ->
            fields.located(id, Aff.archiveOf(site), location.ownText().split('»', '�'))
        }
        meta["Rated"]?.let { fields.rating(id, it) }
        numbers(id, meta)
        card.selectFirst("div.story-description")?.let { items.setTexts(id, mapOf(ANNOTATION to PageText.of(it))) }
        fields.codes(id, codes)
        return id
    }

    /** The author of the link [a] to their profile: their id there, their name. */
    private fun author(id: Long, a: Element?) {
        val key = a?.attr("href")?.let { PROFILE.find(it)?.groupValues?.get(1) } ?: return
        items.setFacet(id, AUTHOR, listOf(FacetValue(key, a.text().trim())))
    }

    /** The statistics a card or a header tells, by their labels: the chapters, the views, the reviews… */
    private fun numbers(id: Long, meta: Map<String, String>) {
        fun count(label: String) =
            meta[label]?.let { Regex("\\d[\\d,]*").find(it)?.value?.replace(",", "") }?.toDoubleOrNull()
        items.setNumbers(
            id,
            listOfNotNull(
                    count("Chapters")?.let { PARTS to it },
                    count("Views")?.let { VIEWS to it },
                    count("Reviews")?.let { REVIEWS to it },
                    (count("Recommendations") ?: count("Recommended"))?.let { RECOMMENDED to it },
                    count("Currently Reading")?.let { READING to it },
                )
                .toMap(),
        )
    }

    // --- A work's page ---

    /**
     * A work's page: its header — its title, author, rating, statistics and place in the archive's tree — every chapter
     * its menu names and the text of the one it shows, of the work the site names [site]. False of a page without the
     * header.
     */
    private fun work(doc: Document, site: String, now: Instant): Boolean {
        val header = doc.selectFirst("div.story-header-two-column")
        val title = header?.selectFirst("div.story-header-left h1")?.text()?.trim()?.ifEmpty { null }
        if (header == null || title == null) return false
        val id = items.upsert(ItemHead(site, Aff.workUrl(site), title), now).id
        author(id, header.selectFirst("div.story-header-author a[href]"))
        val stats =
            header.select("div.story-header-stats > div").associate { d ->
                d.selectFirst("strong")?.text()?.trim()?.removeSuffix(":").orEmpty() to
                    d.selectFirst("span")?.text()?.trim().orEmpty()
            }
        stats["Rating"]?.let { fields.rating(id, it) }
        numbers(id, stats)
        // Its place in the archive's tree, "AtS/BtVS Crossovers › FemmeSlash - Female/Female": the fandom, the kind of
        // its relationships and its pairing read out of it, as of a card
        header.selectFirst("div.story-header-category > span:not(.material-symbols-outlined)")?.let {
            fields.located(id, Aff.archiveOf(site), it.text().split('›'))
        }
        chapters.read(doc, site, id)
        return true
    }

    // --- Reviews ---

    /** The reviews the page shows, each known by its reviewer and its time — the site gives them no id of their own. */
    private fun reviews(doc: Document, id: Long): Boolean {
        val list = doc.select("div.review-entry")
        if (list.isEmpty()) return false
        items.saveReviews(
            id,
            list.mapNotNull { r ->
                val text =
                    r.selectFirst("div.review-content")?.let(PageText::of)?.ifBlank { null } ?: return@mapNotNull null
                val author =
                    r.selectFirst("div.review-author")?.ownText()?.trim()?.ifEmpty { null }
                        ?: r.selectFirst("div.review-author a")?.text()?.trim()?.ifEmpty { null }
                val posted = r.selectFirst("div.review-date")?.ownText()?.trim()
                ReviewData("${author.orEmpty()}@${posted.orEmpty()}", author, null, text, posted?.let(::reviewDate))
            },
        )
        return true
    }

    companion object {
        /** A work's card in a list. */
        const val CARD = "div.story-entry"

        /** A member's profile: "profile.php?id=<number>". */
        private val PROFILE = Regex("profile\\.php\\?(?:[^#]*&)?id=(\\d+)")

        private val CARD_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
        private val REVIEW_TIME =
            DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern("MMMM d, yyyy 'at' h:mm a")
                .toFormatter(Locale.ENGLISH)

        /** The statistics of a card by their labels: "Published: Nov 10, 2026" → "Published" to "Nov 10, 2026". */
        private fun metaOf(items: List<Element>): Map<String, String> = items.associate { item ->
            item.selectFirst("strong")?.text()?.trim()?.removeSuffix(":").orEmpty() to
                item.text().substringAfter(':').trim()
        }

        /** "Nov 10, 2026" — the site's days are of no zone given: taken as UTC. */
        private fun cardDate(text: String): Instant? = runCatching {
            LocalDate.parse(text.trim(), CARD_DATE).atStartOfDay(ZoneOffset.UTC).toInstant()
        }
            .getOrNull()

        /** "April 20, 2023 at 12:00 AM". */
        private fun reviewDate(text: String): Instant? = runCatching {
            LocalDateTime.parse(text.trim(), REVIEW_TIME).toInstant(ZoneOffset.UTC)
        }
            .getOrNull()
    }
}
