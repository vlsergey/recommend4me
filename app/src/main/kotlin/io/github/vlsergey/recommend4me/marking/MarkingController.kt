package io.github.vlsergey.recommend4me.marking

import io.github.vlsergey.recommend4me.api.MarkingApi
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkedWork
import io.github.vlsergey.recommend4me.api.model.MarkedWorks
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingOrder
import io.github.vlsergey.recommend4me.refusal.Refusal
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** The confirming of the application's marking, value by value ([Marking]). */
@RestController
class MarkingController(private val marking: Marking) : MarkingApi {

    override fun getMarkingWorks(
        facet: String,
        value: String,
        answered: Boolean,
        order: MarkingOrder,
        offset: Int,
        limit: Int,
    ): ResponseEntity<MarkedWorks> = ResponseEntity.ok(marking.works(facet, value, answered, order, offset, limit))

    override fun readMarkingCards(markingCardsRequest: MarkingCardsRequest): ResponseEntity<List<MarkedWork>> =
        markingCardsRequest.let {
            ResponseEntity.ok(marking.cards(it.facet, it.value, it.items))
        }

    override fun answerMarking(markAnswer: MarkAnswer): ResponseEntity<Unit> {
        val a = markAnswer
        return if (marking.answer(a.source, a.item, a.facet, a.value, a.verdict)) ResponseEntity.noContent().build()
        else Refusal.NO_SUCH_ITEM.notFound("No item ${a.item} of ${a.source}")
    }

    override fun unanswerMarking(source: String, item: Long, facet: String, value: String): ResponseEntity<Unit> =
        if (marking.unanswer(source, item, facet, value)) ResponseEntity.noContent().build()
        else Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
}
