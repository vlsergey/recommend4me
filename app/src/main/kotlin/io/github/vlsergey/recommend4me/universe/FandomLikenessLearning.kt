package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.matrix.CardSource
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import kotlin.math.ceil
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(FandomLikenessLearning::class.java)

/**
 * THE LIKENESS OF THE FANDOMS' NAMES LEARNT OF THE USER'S WORD ON THE UNIVERSES ([FandomLikeness]), in the queue of the
 * computations after the word goes quiet; kept in the model database of the first content type of universes, whose
 * dictionary is every one's. What changes it by no word of the user's — the names of the sites' fandoms encoded, a
 * synonym or a parent a site tells of its fandom — is counted beside it, and learnt again once it comes to [AUTO_SHARE]
 * of the universes it was learnt of (owner, 2026-11-24: a change of a hundredth learns nothing new). How right it is
 * told of the universes held out of it: of [FOLDS] parts of them, each learnt without and its pairs put in order —
 * beside the order of the encoder's own likeness.
 */
@Service
class FandomLikenessLearning(
    private val stores: Stores,
    private val fandoms: FandomRowsReading,
    private val tasks: Tasks,
    private val cards: ObjectProvider<CardSource>,
) {
    /** The kernels of the likeness and the card they were compiled for: compiled once a card. */
    @Volatile private var compiled: FandomLikeness.CardOfLikeness? = null

    /** The card with the kernels of the likeness; none without a card, or of kernels that would not compile. */
    internal fun card(): FandomLikeness.CardOfLikeness? {
        val cublas = cards.getIfAvailable()?.cublas() ?: return null
        return compiled?.takeIf { it.cublas === cublas }
            ?: FandomLikenessOnCard.kernels(cublas)
                ?.let { FandomLikeness.CardOfLikeness(cublas, it) }
                ?.also { compiled = it }
    }

    /**
     * The likeness learnt again of the dictionary as it is, and kept; nothing of no universe with two names. The
     * changes of no word of the user's counted before it let go.
     */
    fun learn(reads: WholeReads) {
        val type = stores.withUniverses().firstOrNull() ?: return
        val counted = type.fandomLikeness.autoChanges() ?: 0
        learn(reads, type)
        type.fandomLikeness.letGo(counted)
    }

    private fun learn(reads: WholeReads, type: TypeStore) {
        val started = System.currentTimeMillis()
        val dictionary = type.universes.dictionary(reads)
        // The names' and the descriptions' vectors read as they are kept, into one block off the heap
        val read = fandoms.read(reads)
        val rows = read.rows
        val card = card()
        val word = Word(reads, type, dictionary, read)
        val byUniverse = word.byUniverse
        val loaded = System.currentTimeMillis()
        val all = word.pairsOf(byUniverse.keys)
        val paired = System.currentTimeMillis()
        val readable = rows.rows > 0 && rows.cols % 2 == 0 && rows.cols <= FandomLikenessOnCard.MAX_DIM
        val likeness = (if (readable) FandomLikeness.fit(all, rows, card) else null) ?: return
        val fitted = System.currentTimeMillis()
        // Of every part of the universes held out, the order of its pairs by the likeness learnt without them
        val heldOut =
            (0 until FOLDS).map { fold ->
                val out = byUniverse.keys.filter { it % FOLDS == fold.toLong() }.toSet()
                word.pairsOf(out) to FandomLikeness.fit(word.pairsOf(byUniverse.keys - out), rows, card)
            }
        val learntHeldOut = System.currentTimeMillis()
        fun share(of: (NamePairs, FandomLikeness?) -> Double) =
            heldOut.sumOf { (pairs, learnt) -> of(pairs, learnt) * pairs.size } /
                heldOut.sumOf { it.first.size }.coerceAtLeast(1)
        val right = share { pairs, learnt -> FandomLikeness.ordered(pairs, rows, learnt, card) }
        val asEncoded = share { pairs, _ -> FandomLikeness.ordered(pairs, rows, null, card) }
        val measured = System.currentTimeMillis()
        val fit = FandomLikenessFit(all.size, byUniverse.size, right, asEncoded)
        type.fandomLikeness.keep(likeness, fit, Instant.now())
        log.info(
            "The likeness of the fandoms' names learnt {} of {} pairs of {} universes with names, {} said " +
                "different: held out, {} of the pairs in the user's order, of the encoder's own likeness {}. " +
                "In {} ms: the names read {}, the pairs {}, learnt of all {}, of the parts held out {}, " +
                "the order of the held out {}",
            if (card != null) "on the card" else "on the processor",
            all.size,
            byUniverse.size,
            word.different.size,
            "%.3f".format(fit.heldOut),
            "%.3f".format(fit.asEncoded),
            measured - started,
            loaded - started,
            paired - loaded,
            fitted - paired,
            learntHeldOut - fitted,
            measured - learntHeldOut,
        )
    }

    /**
     * The user's word on the universes of the [type]'s [dictionary], of the names' rows [read]: every universe's names
     * — a name's description a synonym of it, one more name of the universe —, the universes above and under each, and
     * those said different.
     */
    private class Word(reads: WholeReads, type: TypeStore, dictionary: FandomDictionary, read: FandomRows) {
        val byUniverse =
            dictionary.fandoms.keys
                .associateWith { id -> read.of(dictionary.sitesOf(id)) }
                .filterValues { it.isNotEmpty() }
        private val related = byUniverse.keys.associateWith { dictionary.parentsOf(it) + dictionary.childrenOf(it) }
        val different = HashMap<Long, MutableSet<Long>>()

        init {
            type.universes.fandoms.relations.distinct(reads).forEach { (a, b) ->
                different.getOrPut(a) { HashSet() } += b
                different.getOrPut(b) { HashSet() } += a
            }
        }

        /** The pairs of the universes [anchors]. */
        fun pairsOf(anchors: Set<Long>) =
            NamePairs.of(byUniverse.filterKeys { it in anchors }, related, different, byUniverse)
    }

    // --- In the background ---

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(LEARNING) { _, reason -> schedule(START_DELAY_SECONDS, reason) }
    }

    /** The user's word on the universes learnt after it goes quiet; what a site told of its fandoms counted. */
    @EventListener
    fun related(event: FandomRelationChangeEvent) =
        if (event.bySite) counted(1, "universes") else schedule(QUIET_SECONDS, "universes")

    /** New names or descriptions of the sites' fandoms encoded: counted. */
    @EventListener fun encoded(event: FandomVectorChangeEvent) = counted(event.names, "fandomVectors")

    /**
     * [changes] of no word of the user's counted beside the likeness, and learnt again for the [reason] once they come
     * to [AUTO_SHARE] of the universes it was learnt of — at once of none learnt yet, or of one learnt before the
     * universes were told.
     */
    private fun counted(changes: Int, reason: String) {
        val type = stores.withUniverses().firstOrNull() ?: return
        val count = type.fandomLikeness.count(changes)
        if (count == null || count.changes >= due(count.universes)) schedule(QUIET_SECONDS, reason)
    }

    /** Learnt again at once, of the highest priority: the user asked on the page of the models. */
    fun asked() {
        if (stores.withUniverses().isEmpty()) return
        tasks.plan(Task(LEARNING), null, "asked", priority = TaskPriority.ASKED) { reads -> learn(reads) }
    }

    /** Whether it is being learnt now. */
    fun learning(): Boolean = tasks.running?.work == Task(LEARNING)

    private fun schedule(delaySeconds: Long, reason: String) {
        if (stores.withUniverses().isEmpty()) return
        tasks.plan(Task(LEARNING), Instant.now().plusSeconds(delaySeconds), reason) { reads -> learn(reads) }
    }

    companion object {
        private val LEARNING = WholeKind.FIT_FANDOM_LIKENESS

        /**
         * How many changes of no word of the user's learn it again by themselves, of a likeness learnt of [universes]
         * universes: [AUTO_SHARE] of them; nought of one learnt before the universes were told.
         */
        fun due(universes: Int?): Int = ceil((universes ?: 0) * AUTO_SHARE).toInt()

        private const val START_DELAY_SECONDS = 90L

        /** The quiet after the user's last word on the universes before the likeness is learnt again. */
        private const val QUIET_SECONDS = 30L

        /** The share of the universes learnt of the changes of no word of the user's come to: learnt again then. */
        private const val AUTO_SHARE = 0.01

        /** The parts of the universes held out in turn, to tell how right the likeness learnt is. */
        private const val FOLDS = 3
    }
}
