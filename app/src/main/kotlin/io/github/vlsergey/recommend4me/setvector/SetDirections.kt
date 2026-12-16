package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.picture.SiteItemPictureAnalysisEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(SetDirections::class.java)

/** The directions of a kind of sets of the content type [type] fitted anew: every item's set is to be made by them. */
data class SetDirectionsFitEvent(val type: String)

/**
 * THE DIRECTIONS OF A KIND OF SETS, FITTED per content type on a sample of its catalogue and kept — A WORK OF ITS OWN
 * (owner, 2026-12-16: a work plans no other; it tells what it did, and the others plan themselves): fitted again, they
 * would make every stored vector a vector of another space. They are fitted again only when the encoder of the members
 * changes or the catalogue grew, and told so ([SetDirectionsFitEvent]): the making of the sets' vectors makes every
 * item's set again by them ([SetVectorMaking]); the vectors carry the id of the directions they are of.
 */
@Component
class SetDirections(
    private val stores: Stores,
    private val members: SetMembers,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.type?.let { plan(it, reason) } }
    }

    /** What a site says of its items written — their reviews, members of their sets, among it. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(stores.typeOf(event.source).id, "items")

    /** The pictures of items analysed: the screenshots, members of their sets. */
    @EventListener
    fun picturesAnalysed(event: SiteItemPictureAnalysisEvent) = plan(stores.typeOf(event.source).id, "pictures")

    /**
     * Of a type opened whose sets' directions were fitted by another encoder than the one in use — a model of the
     * pictures or the texts chosen since — the directions fitted anew: what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        val other =
            SetKind.entries.any { kind ->
                val encoder = members.encoderOf(kind)
                val kept = type.embeddings.find(kind)?.encoder
                encoder != null && kept != null && kept != encoder
            }
        if (other) plan(type.id, "start")
    }

    /** The directions of the sets of the [type] planned, for the [reason]: before the sets made by them. */
    private fun plan(type: String, reason: String) =
        tasks.plan(Task(KIND, type = type), null, reason, priority = TaskPriority.BACKGROUND) { fit(type) }

    /** Of every kind of sets of the [type], the directions fitted anew where they are due; told so of any. */
    private fun fit(typeId: String) {
        val type = stores.type(typeId) ?: return
        val fitted = SetKind.entries.filter { kind -> members.encoderOf(kind)?.let { fitted(type, kind, it) } == true }
        if (fitted.isNotEmpty()) events.publishEvent(SetDirectionsFitEvent(type.id))
    }

    /** Whether new directions of [kind] by the [encoder] were fitted and kept: when those kept are not current. */
    private fun fitted(type: TypeStore, kind: SetKind, encoder: String): Boolean {
        val (sample, count) = drawn(type, kind, encoder) ?: return false
        val embedding = SetEmbedding.fit(sample, minOf(SetEmbedding.DIRECTIONS, sample.size - 1))
        val id = Vectors.keyOf("${type.id}:${kind.name}:$encoder:${System.nanoTime()}")
        type.embeddings.save(kind, id, encoder, embedding, count, Instant.now())
        log.info(
            "{}: {} directions of {} fitted on {} members",
            type.id,
            embedding.directions.size,
            kind.key,
            sample.size,
        )
        return true
    }

    /**
     * The sample new directions of [kind] by the [encoder] are to be fitted on, with how many members of the catalogue
     * it is drawn of: on every member while it has no more than [SAMPLE], else on that many drawn at random. Due
     * whenever that number changes — the catalogue grew — or none is kept of the encoder; none while the catalogue has
     * fewer than two members: one has no spread to find a direction in.
     */
    private fun drawn(type: TypeStore, kind: SetKind, encoder: String): Pair<List<FloatArray>, Int>? {
        val have = type.sources.associateWith { members.total(it, kind, encoder) }
        val total = have.values.sum().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val count = minOf(total, SAMPLE)
        val stored = type.embeddings.find(kind)?.takeIf { it.encoder == encoder }
        // Directions fitted before the number was kept were fitted on a full sample: still so while the catalogue fills
        // one
        val fittedOn = stored?.members ?: if (stored != null && total >= SAMPLE) SAMPLE else null
        val current = stored != null && fittedOn == count
        // Every source gives its share of the sample, all it has while the catalogue is within it
        val sample =
            if (current || count < 2) emptyList()
            else
                have
                    .filterValues { it > 0 }
                    .flatMap { (s, n) ->
                        members.sample(
                            s,
                            kind,
                            encoder,
                            if (total <= SAMPLE) n.toInt() else (SAMPLE.toLong() * n / total).toInt(),
                        )
                    }
        return if (sample.size < 2) null else sample to count
    }

    companion object {
        /** The members of the catalogue held at once to fit directions on: memory, not meaning. */
        private const val SAMPLE = 20_000

        /** The work of the queue fitting the directions. */
        private val KIND = WholeKind.FIT_SET_DIRECTIONS
    }
}
