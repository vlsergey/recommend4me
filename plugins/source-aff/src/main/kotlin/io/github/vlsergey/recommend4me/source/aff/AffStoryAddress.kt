package io.github.vlsergey.recommend4me.source.aff

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Some browser captures have just the archive and /story.php. The chapter selectors and the reviews button both name
 * the work even on a single-chapter page with no previous or next link. Read only the navigation, never a link inside
 * the chapter. No script is executed.
 */
internal object AffStoryAddress {
    private val MENU = Regex("""['"]story\.php\?no=(\d+)&chapter=['"]""")
    private val CHAPTER = Regex("[?&]chapter=([^&#]*)")

    fun work(doc: Document, url: String): String? {
        val address = url.substringBefore('#')
        val menus = doc.select("div.chapter-navigation select.chapter-select")
        val reviews = doc.select("main > div.container > div > a.btn[href*='reviews.php?no=']")
        val previousAndNext = doc.select("div.chapter-navigation a.chapter-btn[href]")
        val menuSites = menus.map { menu ->
            val number = MENU.find(menu.attr("onchange"))?.groupValues?.get(1)
            number?.let { Aff.workOf(address.substringBefore('?') + "?no=$it") }
        }
        val requested = Aff.workOf(address)
        val recovered = address.endsWith("/story.php") && menus.isNotEmpty() && reviews.isNotEmpty()
        val site = requested ?: menuSites.firstOrNull()?.takeIf { recovered }
        return site?.takeIf { expected ->
            menuSites.all { it == expected } &&
                (reviews + previousAndNext).all { Aff.workOf(it.absUrl("href")) == expected } &&
                sameChapter(menus, address)
        }
    }

    private fun sameChapter(menus: List<Element>, address: String): Boolean {
        val selected = menus.map { it.select("option[selected]").singleOrNull()?.attr("value")?.trim() }
        val chapter = selected.firstOrNull() ?: Aff.FIRST_PART
        return chapter.toIntOrNull()?.let { it > 0 } == true &&
            selected.all { it == chapter } &&
            CHAPTER.findAll(address).all { it.groupValues[1] == chapter }
    }
}
