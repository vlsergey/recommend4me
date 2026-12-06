package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.api.AuthorsApi
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorEntryRequest
import io.github.vlsergey.recommend4me.api.model.AuthorKind
import io.github.vlsergey.recommend4me.api.model.AuthorPage
import io.github.vlsergey.recommend4me.api.model.AuthorSide
import io.github.vlsergey.recommend4me.api.model.FoundAuthorEntry
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthorsController(
    private val authors: Authors,
    private val duplicates: AuthorSearch,
    private val stores: Stores,
    private val models: PairModels,
    private val comparisons: AuthorPairComparisons,
) : AuthorsApi {

    override fun listAuthors(
        type: String,
        kind: AuthorKind,
        search: String?,
        offset: Int,
        limit: Int,
    ): ResponseEntity<AuthorPage> =
        authors.list(type, kind, search, offset, limit)?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")

    override fun getAuthor(type: String, id: Long): ResponseEntity<AuthorSide> =
        authors.one(type, id)?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_AUTHOR.notFound("No author $id of $type")

    override fun searchAuthorDuplicates(type: String): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        duplicates.plan(store, "asked", TaskPriority.ASKED)
        return ResponseEntity.accepted().build()
    }

    override fun chooseAuthorPairMethod(type: String, methodChoice: MethodChoice): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        if (!models.chooseAuthorScorer(type, methodChoice.method)) {
            throw Refusal.NO_SCORER.refuse(
                HttpStatus.NOT_FOUND,
                "No scorer ${methodChoice.method}",
                "scorer" to methodChoice.method,
            )
        }
        duplicates.plan(store, "asked", TaskPriority.ASKED)
        return ResponseEntity.noContent().build()
    }

    override fun getAuthorPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        comparisons.of(stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type"))?.let {
            ResponseEntity.ok(it)
        } ?: ResponseEntity.noContent().build()

    override fun startAuthorPairComparison(type: String): ResponseEntity<ApiPairComparison> =
        ResponseEntity.ok(comparisons.start(stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")))

    override fun answerAuthors(authorAnswer: AuthorAnswer): ResponseEntity<Unit> {
        val first = SiteAuthorRef(authorAnswer.first.source, authorAnswer.first.author)
        val second = SiteAuthorRef(authorAnswer.second.source, authorAnswer.second.author)
        return if (authors.answer(first, second, authorAnswer.verdict, authorAnswer.saidBy)) {
            ResponseEntity.noContent().build()
        } else Refusal.NO_SUCH_AUTHOR.notFound("No author $first or $second")
    }

    override fun findAuthorEntries(type: String, query: String): ResponseEntity<List<FoundAuthorEntry>> =
        authors.findEntries(type, query)?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")

    override fun bindAuthorEntry(id: Long, authorEntryRequest: AuthorEntryRequest): ResponseEntity<Unit> {
        val r = authorEntryRequest
        authors.bindEntry(id, r.catalogue, r.entry, r.bound)
        return ResponseEntity.noContent().build()
    }

    override fun takeOutSiteAuthor(id: Long, source: String, author: String): ResponseEntity<Unit> =
        if (authors.takeOut(id, source, author)) ResponseEntity.noContent().build()
        else Refusal.NO_SUCH_AUTHOR.notFound("No author $author of $source in $id")
}
