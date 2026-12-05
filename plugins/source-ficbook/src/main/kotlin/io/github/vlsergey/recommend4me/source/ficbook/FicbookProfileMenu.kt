package io.github.vlsergey.recommend4me.source.ficbook

import io.github.vlsergey.recommend4me.source.AuthorRole
import io.github.vlsergey.recommend4me.source.CountDecor
import io.github.vlsergey.recommend4me.source.PageText
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.AUTHOR
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.BETA
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.COAUTHOR
import io.github.vlsergey.recommend4me.source.ficbook.Ficbook.Companion.GAMMA
import org.jsoup.nodes.Document

/**
 * THE MENU OF AN AUTHOR'S PROFILE, on every page of it: how many works the site gives the author as their author, a
 * co-author, a beta and a gamma — "Работы 272", "Соавтор 24", "Бета 516", "Гамма 1" — kept with the site's author
 * ([SourceContext.authorWorks]), told against the works the source keeps of them; the extension marks a count that
 * differs ([DECOR]). A role the author has no works of the menu leaves out: none of it, nought.
 */
internal class FicbookProfileMenu(private val context: SourceContext) {

    fun read(doc: Document) {
        val links = doc.select("$MENU a[href]")
        val author = links.firstNotNullOfOrNull { AUTHOR_LINK.find(it.attr("href"))?.groupValues?.get(1) } ?: return
        val counts =
            links
                .mapNotNull { a ->
                    val role = ROLE_LINK.find(a.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
                    PageText.number(a.selectFirst(".counter")?.text())?.let { role to it.toInt() }
                }
                .toMap()
        context.authorWorks(author, ROLES.map { (link, role) -> role.role to (counts[link] ?: 0) }.toMap())
    }

    /** A role of the menu: the author's part in its works, and the facet of the works the author is a value of. */
    private class Role(val role: AuthorRole, val facet: String)

    companion object {
        /** The menu at the side of every page of a profile. */
        private const val MENU = "ul.sidebar-nav-list"

        /** A link of the menu to a page of the profile: "/authors/37873/blog#content" — the author's key. */
        private val AUTHOR_LINK = Regex("^/authors/([^/?#]+)")

        /** A link of the menu to the author's works of a role: "/authors/37873/profile/beta#content". */
        private val ROLE_LINK = Regex("^/authors/[^/?#]+/profile/(works|coauthor|beta|gamma)(?:[?#]|$)")

        /** The roles of the menu by the last word of their links. */
        private val ROLES =
            mapOf(
                "works" to Role(AuthorRole.AUTHOR, AUTHOR),
                "coauthor" to Role(AuthorRole.COAUTHOR, COAUTHOR),
                "beta" to Role(AuthorRole.BETA, BETA),
                "gamma" to Role(AuthorRole.GAMMA, GAMMA),
            )

        /** Where the extension marks each count of the menu: after its link's counter. */
        val DECOR = ROLES.map { (link, role) ->
            CountDecor(role.role, role.facet, "$MENU a[href$='/profile/$link#content'] .counter")
        }
    }
}
