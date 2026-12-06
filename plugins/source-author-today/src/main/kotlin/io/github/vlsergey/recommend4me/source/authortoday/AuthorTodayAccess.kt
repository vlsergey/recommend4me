package io.github.vlsergey.recommend4me.source.authortoday

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.BOUGHT
import io.github.vlsergey.recommend4me.source.authortoday.AuthorToday.Companion.PAID
import org.jsoup.nodes.Element

/**
 * THE ACCESS TO A WORK'S TEXT ON AUTHOR.TODAY (owner, 2026-12-05): whether its full text is paid for ([Books.PAID]) — a
 * card's line of access, "Подписка" or "Цена" with the price, "Свободный доступ" or "Бесплатно"; the button of buying
 * on the work's page, its status "Sales", "Subscription" or "Free" — and, to the user logged in, whether the user
 * bought it ([Books.BOUGHT]): the button's "isPurchased", a card on the shelf of the bought. A line or a status of
 * another word says nothing, and nor does a page of a guest of the buying.
 */
internal class AuthorTodayAccess(private val items: ItemStore) {

    /** What the card [card] of the work [id] says of its access; of the user [loggedIn], whether it is bought. */
    fun card(id: Long, card: Element, loggedIn: Boolean) {
        card.select(".text-success").firstNotNullOfOrNull { LINES[it.text().trim()] }?.let { paid(id, it) }
        // The card tells a work bought by its shelf alone: of any other, nothing
        val shelf = card.selectFirst("library-button")?.attr("params")?.let { SHELF.find(it)?.groupValues?.get(1) }
        if (loggedIn && shelf == BOUGHT_SHELF) bought(id, true)
    }

    /** What the button of buying of the work [id]'s page says of its access; of the user [loggedIn], whether bought. */
    fun page(id: Long, button: Element?, loggedIn: Boolean) {
        val params = button?.attr("params") ?: return
        STATUS.find(params)?.groupValues?.get(1)?.let(STATUSES::get)?.let { paid(id, it) }
        if (loggedIn) PURCHASED.find(params)?.groupValues?.get(1)?.let { bought(id, it == "true") }
    }

    private fun paid(id: Long, paid: Boolean) = items.setFacet(id, PAID, flag(paid))

    private fun bought(id: Long, bought: Boolean) = items.setFacet(id, BOUGHT, flag(bought))

    /** A flag of the site as it is kept: "yes" or "no", the site's word either way. */
    private fun flag(set: Boolean) = (if (set) Books.YES else Books.NO).let { listOf(FacetValue(it.key, it.modelName)) }

    private companion object {
        /** The lines of access of a card, to whether the full text is paid for. */
        private val LINES = mapOf("Подписка" to true, "Цена" to true, "Свободный доступ" to false, "Бесплатно" to false)

        /** The statuses of the button of buying, to whether the full text is paid for. */
        private val STATUSES = mapOf("Sales" to true, "Subscription" to true, "Free" to false)

        private val STATUS = Regex("\"workStatus\":\"([A-Za-z]+)\"")
        private val PURCHASED = Regex("\"isPurchased\":(true|false)")
        private val SHELF = Regex("state:\\s*'([A-Za-z]+)'")

        /** The shelf of the user's library of the works bought. */
        private const val BOUGHT_SHELF = "Purchased"
    }
}
