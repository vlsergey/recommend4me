package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.api.AuthorOffersApi
import io.github.vlsergey.recommend4me.api.model.AuthorOffer
import io.github.vlsergey.recommend4me.api.model.AuthorOfferPage
import io.github.vlsergey.recommend4me.api.model.AuthorPairRefs
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.refusal.Refusal
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * The offers of two authors who may be one ([AuthorOffers]): a page of them as the store of the search keeps them, and
 * the cards of the pairs the interface asks for after it.
 */
@RestController
class AuthorOffersController(private val offers: AuthorOffers) : AuthorOffersApi {

    override fun getAuthorOffers(
        type: String,
        said: AuthorSaid,
        author: Long?,
        onSite: List<String>?,
        offSite: List<String>?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<AuthorOfferPage> =
        offers
            .offers(type, said, OfferFilter(author, onSite.orEmpty().toSet(), offSite.orEmpty().toSet()), offset, limit)
            ?.let { ResponseEntity.ok(it) } ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")

    override fun readAuthorOfferCards(type: String, authorPairRefs: AuthorPairRefs): ResponseEntity<List<AuthorOffer>> =
        offers.cards(type, authorPairRefs.pairs.map { it.first to it.second })?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
}
