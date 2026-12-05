package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.source.AuthorRole
import io.github.vlsergey.recommend4me.source.CountDecor
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.AUTHOR
import org.jsoup.nodes.Document

/**
 * THE MENU OF AN AUTHOR'S PAGE, over every page of it: how many works the site gives the author — "Произведения 49" —
 * kept with the site's author ([SourceContext.authorWorks]), told against the works the source keeps of them; the
 * extension marks the count when it differs ([DECOR]). The site counts no other role.
 */
internal class AuthorTodayProfileMenu(private val context: SourceContext) {

    fun read(doc: Document) {
        doc.select(WORKS).forEach { a ->
            val login = WORKS_LINK.matchEntire(a.attr("href"))?.groupValues?.get(1) ?: return@forEach
            val count = PageText.number(a.selectFirst(".nav-value")?.text()) ?: return@forEach
            context.authorWorks(login, mapOf(AuthorRole.AUTHOR to count.toInt()))
        }
    }

    companion object {
        /** The link of the menu to the author's works, its count in it. */
        private const val WORKS = "ul.nav-pills a.nav-with-value[href$='/works']"

        /** The address of an author's works: "/u/denratmanov/works" — the author's login. */
        private val WORKS_LINK = Regex("/u/([^/?#]+)/works")

        /** Where the extension marks the count: after the number of the menu's link. */
        val DECOR = listOf(CountDecor(AuthorRole.AUTHOR, AUTHOR, "$WORKS .nav-value"))
    }
}
