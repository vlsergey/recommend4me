package io.github.vlsergey.recommend4me.source.ao3

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jsoup.nodes.Element

/** AO3's time_in_zone gives the Rails zone name in the title and the abbreviation at that instant as text. */
internal object Ao3TimeZones {
    private val clock = DateTimeFormatter.ofPattern("d MMM yyyy h:mma", Locale.ENGLISH)
    private val parts = listOf("span.date", "abbr.month", "span.year", "span.time")
    private val names =
        checkNotNull(javaClass.getResourceAsStream("rails-zones.txt")).bufferedReader().useLines { lines ->
            lines
                .filter { it.isNotBlank() && !it.startsWith('#') }
                .associate { it.substringBefore('=') to ZoneId.of(it.substringAfter('=')) }
        }
    private val abbreviation = DateTimeFormatter.ofPattern("z", Locale.ENGLISH)

    /** The clock on the comment is local to the reader's archive preference. */
    fun read(posted: Element): Instant? {
        val zone = posted.selectFirst("abbr.timezone") ?: return null
        val date = parts.joinToString(" ") { posted.selectFirst(it)?.text().orEmpty() }
        return runCatching { LocalDateTime.parse(date, clock) }
            .getOrNull()
            ?.let { instant(it, zone.attr("title"), zone.text()) }
    }

    /** A repeated hour needs the displayed offset or abbreviation. A gap has no valid instant. */
    fun instant(local: LocalDateTime, title: String, shown: String): Instant? {
        val name = title.trim()
        val zone = names[name] ?: runCatching { ZoneId.of(name) }.getOrNull()
        val offsets = zone?.rules?.getValidOffsets(local)
        if (offsets == null) return fixedOffset(shown)?.let(local::toInstant)
        val offset =
            when {
                offsets.size <= 1 -> offsets.singleOrNull()
                else -> {
                    val explicit = fixedOffset(shown)
                    offsets.singleOrNull { candidate ->
                        candidate == explicit || abbreviation.withZone(zone).format(local.toInstant(candidate)) == shown
                    }
                }
            }
        return offset?.let(local::toInstant)
    }

    /** Some zones are written as numeric offsets. An abbreviation like CST alone is ambiguous. */
    private fun fixedOffset(shown: String): ZoneOffset? = runCatching {
        ZoneId.of(shown).normalized() as? ZoneOffset
    }
        .getOrNull()
}
