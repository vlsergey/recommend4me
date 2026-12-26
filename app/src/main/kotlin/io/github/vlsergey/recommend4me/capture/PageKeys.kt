package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.Source
import org.slf4j.LoggerFactory

/** Only a plugin knows what is in a page. No keys keeps it out of both sides of the comparison. */
object PageKeys {
    private val log = LoggerFactory.getLogger(PageKeys::class.java)
    private const val MAX_KEYS = 65536
    private const val URL_WIDTH = 2000

    fun after(url: String, keys: List<String>): Array<String?>? {
        // An old URL filling the column may have been truncated. It cannot vouch for the role in the original URL.
        if (url.length >= URL_WIDTH || keys.isEmpty() || keys.any(String::isBlank)) return null
        return keys.distinct().takeIf { it.size <= MAX_KEYS }?.toTypedArray<String?>()
    }

    /** An existing page without a parse result. Its original date selects the site's rules for that layout. */
    @Suppress("TooGenericExceptionCaught")
    fun of(source: Source, page: CapturedPage): Array<String?>? {
        return try {
            after(page.url, source.pageKeys(page))
        } catch (e: Exception) {
            log.warn("{}: cannot describe saved page {}, keeping it: {}", source.id, page.url, e.message)
            null
        }
    }
}
