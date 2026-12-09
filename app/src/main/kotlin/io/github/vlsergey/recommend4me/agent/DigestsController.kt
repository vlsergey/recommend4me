package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.DigestsApi
import io.github.vlsergey.recommend4me.api.model.NewWorkDigest
import io.github.vlsergey.recommend4me.api.model.WorkDigest
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** THE DIGESTS OF THE PORTIONS OF THE WORKS' ITEMS (docs/tagging.md, section 5): written, read, deleted. */
@RestController
class DigestsController(private val stores: Stores, private val noting: WorkNoting) : DigestsApi {
    private val digests
        get() = stores.agents.digests

    override fun listWorkDigests(source: String, item: Long): ResponseEntity<List<WorkDigest>> =
        ResponseEntity.ok(shown(noting.workOf(source, item).work))

    override fun addWorkDigests(
        source: String,
        item: Long,
        newWorkDigest: List<NewWorkDigest>,
    ): ResponseEntity<List<WorkDigest>> {
        val w = noting.workOf(source, item)
        val written = newWorkDigest.map { NewDigest(it.firstPart, it.lastPart, it.text, it.reader) }
        val ids = digests.add(w.work, w.item, written, Instant.now())
        val byId = shown(w.work).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun deleteWorkDigest(source: String, item: Long, id: Long): ResponseEntity<List<WorkDigest>> {
        val w = noting.workOf(source, item)
        if (!digests.delete(w.work, id)) Refusal.NO_SUCH_NOTE.notFound("No digest $id of the work ${w.work}")
        return ResponseEntity.ok(shown(w.work))
    }

    private fun shown(work: Long): List<WorkDigest> =
        digests.ofWork(work).map {
            WorkDigest(
                it.id,
                it.item.source,
                it.item.id,
                it.firstPart,
                it.lastPart,
                it.text,
                it.reader,
                it.saidAt.atOffset(ZoneOffset.UTC),
            )
        }
}
