package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.DuplicatesApi
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer as ApiDuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.DuplicatePage
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.DuplicateSort
import io.github.vlsergey.recommend4me.api.model.DuplicateVerdict
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkPairJournalPage
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.series.SeriesDifferences
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.work.SaidBy
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class DuplicatesController(
    private val stores: Stores,
    private val duplicates: Duplicates,
    private val pages: DuplicatePages,
    private val journal: DuplicateJournal,
    private val fitting: PairFitting,
) : DuplicatesApi {

    override fun getDuplicates(
        type: String,
        open: Boolean,
        offset: Int,
        limit: Int,
        sort: DuplicateSort,
        answers: List<DuplicateVerdict>?,
        sameAuthors: Boolean,
        sameTitle: Boolean,
    ): ResponseEntity<DuplicatePage> {
        val said = answers.orEmpty().map { DuplicateAnswer.valueOf(it.name) }.toSet()
        val choice = PairChoice(open, said, sort, sameAuthors, sameTitle)
        val page = pages.page(type, choice, offset, limit) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        // A search or a fitting planned or running: what there is, the page asks again
        return ResponseEntity.status(if (page.pending) HttpStatus.ACCEPTED else HttpStatus.OK).body(page)
    }

    override fun getItemDuplicates(source: String, item: Long): ResponseEntity<List<DuplicatePair>> {
        if (stores.source(source)?.items?.exists(item) != true)
            Refusal.NO_SUCH_ITEM.notFound("No item $item of $source")
        return ResponseEntity.ok(pages.ofItem(ItemKey(source, item)))
    }

    override fun searchDuplicates(type: String): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        duplicates.plan(store, "asked", TaskPriority.ASKED)
        return ResponseEntity.accepted().build()
    }

    override fun choosePairMethod(type: String, methodChoice: MethodChoice): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        if (!duplicates.chooseScorer(store, methodChoice.method)) {
            throw Refusal.NO_SCORER.refuse(
                HttpStatus.NOT_FOUND,
                "No scorer ${methodChoice.method}",
                "scorer" to methodChoice.method,
            )
        }
        return ResponseEntity.noContent().build()
    }

    override fun fitPairModels(type: String): ResponseEntity<Unit> {
        val store = stores.type(type) ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")
        fitting.now(store)
        return ResponseEntity.noContent().build()
    }

    override fun answerDuplicate(type: String, duplicateAnswer: ApiDuplicateAnswer): ResponseEntity<Unit> {
        val a = duplicateAnswer.first.let { ItemKey(it.source, it.item) }
        val b = duplicateAnswer.second.let { ItemKey(it.source, it.item) }
        val store = stores.type(type)
        if (
            store != null &&
                duplicateAnswer.verdict == ApiDuplicateAnswer.Verdict.DIFFERENT &&
                SeriesDifferences.heldBySites(store, listOf(a to b)).isNotEmpty()
        )
            throw Refusal.SERIES_HOLDS.refuse(HttpStatus.CONFLICT, "The sites hold $a and $b in one series")
        // A word said by a model the user had mark the pairs is in the journal so; of none, the user's own
        val by = duplicateAnswer.saidBy?.let { SaidBy.Model(it) } ?: SaidBy.User
        if (!duplicates.answer(type, a, b, DuplicateAnswer.valueOf(duplicateAnswer.verdict.name), by)) {
            throw Refusal.NO_SUCH_WORK.refuse(HttpStatus.BAD_REQUEST, "No such pair of works of $type: $a, $b")
        }
        return ResponseEntity.noContent().build()
    }

    override fun getDuplicatePair(
        type: String,
        source: String,
        item: Long,
        otherSource: String,
        otherItem: Long,
    ): ResponseEntity<DuplicatePair> {
        if (stores.type(type) == null) Refusal.NO_SUCH_TYPE.notFound("No type $type")
        return pages.pair(type, ItemKey(source, item), ItemKey(otherSource, otherItem))?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_ITEM.notFound("No item $item of $source or $otherItem of $otherSource")
    }

    override fun unanswerDuplicate(
        type: String,
        source: String,
        item: Long,
        otherSource: String,
        otherItem: Long,
    ): ResponseEntity<Unit> {
        duplicates.unanswer(type, ItemKey(source, item), ItemKey(otherSource, otherItem))
        return ResponseEntity.noContent().build()
    }

    override fun getDuplicateJournal(type: String, offset: Int, limit: Int): ResponseEntity<WorkPairJournalPage> =
        journal.journal(type, offset, limit)?.let { ResponseEntity.ok(it) }
            ?: Refusal.NO_SUCH_TYPE.notFound("No type $type")

    override fun undoDuplicateWord(type: String, id: Long): ResponseEntity<Unit> {
        if (!journal.undo(type, id))
            throw Refusal.NOT_UNDOABLE.refuse(
                HttpStatus.CONFLICT,
                "Word $id of $type is no word of it, or no longer what its pair has",
            )
        return ResponseEntity.noContent().build()
    }
}
