package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.api.AuthorsApi
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorEntryRequest
import io.github.vlsergey.recommend4me.api.model.AuthorKind
import io.github.vlsergey.recommend4me.api.model.AuthorOfferPage
import io.github.vlsergey.recommend4me.api.model.AuthorPage
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.api.model.AuthorSide
import io.github.vlsergey.recommend4me.api.model.FoundAuthorEntry
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.duplicate.PairComparisons
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.duplicate.toApi
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthorsController(
    private val authors: Authors,
    private val offers: AuthorOffers,
    private val duplicates: AuthorSearch,
    private val stores: Stores,
    private val models: PairModels,
    private val comparisons: PairComparisons,
) : AuthorsApi {

    override fun listAuthors(
        type: String,
        kind: AuthorKind,
        search: String?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<AuthorPage> =
        authors.list(type, kind, search, offset, limit)?.let { ResponseEntity.ok(it) }
            ?: ResponseEntity.notFound().build()

    override fun getAuthor(type: String, id: Long): ResponseEntity<AuthorSide> =
        authors.one(type, id)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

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
            ?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    override fun searchAuthorDuplicates(type: String): ResponseEntity<Unit> {
        val store = stores.type(type) ?: return ResponseEntity.notFound().build()
        duplicates.plan(store, "asked", TaskPriority.ASKED)
        return ResponseEntity.accepted().build()
    }

    override fun chooseAuthorPairMethod(type: String, methodChoice: MethodChoice): ResponseEntity<Unit> {
        val store = stores.type(type)?.takeIf { models.chooseAuthorScorer(type, methodChoice.method) }
        store?.let { duplicates.plan(it, "asked", TaskPriority.ASKED) }
        return if (store != null) ResponseEntity.noContent().build() else ResponseEntity.notFound().build()
    }

    override fun getAuthorPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        stores.type(type)?.let { comparisons.ofAuthors(it) }?.let { ResponseEntity.ok(it.toApi()) }
            ?: ResponseEntity.notFound().build()

    /** The plugins of pairs compared on what the model of the authors' pairs learns of, read as a search reads it. */
    override fun startAuthorPairComparison(type: String): ResponseEntity<ApiPairComparison> {
        val store = stores.type(type) ?: return ResponseEntity.notFound().build()
        val started =
            comparisons.startOfAuthors(store) { reads ->
                duplicates.learning(reads, store)
            }
        return ResponseEntity.ok(started.toApi())
    }

    override fun answerAuthors(authorAnswer: AuthorAnswer): ResponseEntity<Unit> {
        val first = SiteAuthorRef(authorAnswer.first.source, authorAnswer.first.author)
        val second = SiteAuthorRef(authorAnswer.second.source, authorAnswer.second.author)
        return if (authors.answer(first, second, authorAnswer.verdict)) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
    }

    override fun findAuthorEntries(type: String, query: String): ResponseEntity<List<FoundAuthorEntry>> =
        authors.findEntries(type, query)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    override fun bindAuthorEntry(id: Long, authorEntryRequest: AuthorEntryRequest): ResponseEntity<Unit> {
        val r = authorEntryRequest
        return if (authors.bindEntry(id, r.catalogue, r.entry, r.bound)) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
    }

    override fun takeOutSiteAuthor(id: Long, source: String, author: String): ResponseEntity<Unit> =
        if (authors.takeOut(id, source, author)) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
}
