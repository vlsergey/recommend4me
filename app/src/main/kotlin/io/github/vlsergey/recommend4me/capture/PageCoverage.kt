package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.source.tables.references.CAPTURED_PAGE as P
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.Source
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PageCoverage::class.java)

internal fun readableSince(since: Instant?): Condition =
    P.CONTENT_KEYS.isNotNull.and(if (since == null) P.READ_AT.isNotNull else P.READ_AT.ge(since))

/**
 * A pass over a single source. The anchor limits which candidates need checking. Any page newer than a candidate can
 * supply a missing fact, even if it predates the anchor. Only dates of capture decide that order.
 */
internal class PageCoverage(private val db: DSLContext, private val html: CapturedHtml, private val source: Source) {
    private class Page(val url: String, val at: Instant, val facts: List<String>)

    fun covered(reads: WholeReads, since: Instant?): List<String> {
        reads.check("saved pages of ${source.id}")
        val candidates = possible(since)
        if (candidates.isEmpty()) return emptyList()
        val newest = replacements(candidates)
        return candidates
            .filter { page ->
                page.facts.all { fact -> newest[fact]?.isAfter(page.at) == true }
            }
            .map { it.url }
    }

    /** Each group needs at least one strictly newer capture. An equal timestamp cannot break a tie. */
    private fun possible(since: Instant?): List<Page> {
        val changed = since?.let { changedSince(it) }
        if (changed != null && changed.isEmpty()) return emptyList()
        val newest = HashMap<String, Instant>()
        val found = ArrayList<Page>()
        scan("finding covered pages") { page ->
            val groups = page.facts.mapTo(HashSet(), source::pageKeyGroup)
            val changedHere = changed == null || page.facts.any(changed::contains)
            if (changedHere && groups.all { newest[it]?.isAfter(page.at) == true } && html.contains(page.url)) {
                found.add(page)
            }
            groups.forEach { newest.putIfAbsent(it, page.at) }
        }
        return found
    }

    private fun changedSince(since: Instant): Set<String> = buildSet {
        db.select(P.CONTENT_KEYS).from(P).where(readableSince(since)).fetchLazy().use { rows ->
            for (row in rows) row.value1()?.filterNotNullTo(this)
        }
    }

    /**
     * A match of a group is not proof. Use the exact keys from the successful parse and verify the body still exists.
     */
    private fun replacements(candidates: List<Page>): Map<String, Instant> {
        val needed = HashSet<String>()
        val oldest = candidates.minOf { it.at }
        for (page in candidates) needed.addAll(page.facts)
        val newest = HashMap<String, Instant>()
        scan("checking replacements") { page ->
            if (page.at > oldest && page.facts.any(needed::contains) && html.contains(page.url)) {
                for (fact in page.facts) if (needed.remove(fact)) newest[fact] = page.at
            }
        }
        return newest
    }

    private fun scan(what: String, take: (Page) -> Unit) {
        val progress = LoggedProgress(log, "${source.id}: $what", db.fetchCount(P).toLong())
        db.select(P.URL, P.CAPTURED_AT, P.CONTENT_KEYS)
            .from(P)
            .where(readableSince(null))
            .orderBy(P.CAPTURED_AT.desc())
            .fetchLazy()
            .use { rows ->
                for (row in rows) {
                    val keys = row.value3()!!
                    if (keys.isNotEmpty() && keys.none { it.isNullOrBlank() })
                        take(Page(row.value1()!!, row.value2()!!, keys.requireNoNulls().asList()))
                    progress.advance()
                }
            }
        progress.endedIfLong()
    }
}
