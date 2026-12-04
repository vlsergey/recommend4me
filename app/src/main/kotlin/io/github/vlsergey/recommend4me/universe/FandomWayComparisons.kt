package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.model.FandomWayComparison as ApiFandomWayComparison
import io.github.vlsergey.recommend4me.api.model.FandomWayFound
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.comparison.KeptComparisons
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FandomWayComparisons::class.java)

/** A comparison of the ways a site's fandom is read: under way until [finishedAt], every way's finding once done. */
class FandomWayComparison(val startedAt: Instant) {
    @Volatile var found: Map<FandomWay, FandomFound?> = emptyMap()
    @Volatile var error: String? = null
    @Volatile var millis: Long? = null
    @Volatile var finishedAt: Instant? = null
}

/**
 * THE WAYS A SITE'S FANDOM IS READ COMPARED, WHEN THE USER ASKS ON THE PAGE OF THE MODELS ([FandomRetrieval]): how well
 * each finds the universes as the user made them, by the encoder's likeness — a minute and more of the card over every
 * fandom, never a part of learning the likeness. The comparison last started is kept as the page shows it, of the type
 * that keeps the universes ([KeptComparisons]) — the way chosen is the user's ([FandomWays]). A comparison under way is
 * not started again.
 */
@Component
class FandomWayComparisons(
    private val stores: Stores,
    private val fandoms: FandomRowsReading,
    private val learning: FandomLikenessLearning,
    private val tasks: Tasks,
    private val kept: KeptComparisons,
) {
    // A comparison the last run of the application left under way: begun anew by the queue at its start
    init {
        tasks.resumption.resumes(WholeKind.COMPARE_FANDOM_WAYS) { _, _ -> start() }
    }

    /** The comparison last started; none before any, or of no type keeping the universes. */
    fun last(): ApiFandomWayComparison? = work()?.let { kept.shown(it, ApiFandomWayComparison::class.java) }

    /** The comparison begun, unless one is under way; none of no type keeping the universes. */
    @Synchronized
    fun start(): ApiFandomWayComparison? {
        val work = work() ?: return null
        return last().takeIf { kept.underWay(work) } ?: begin(work)
    }

    private fun begin(work: Task<WholeKind>): ApiFandomWayComparison {
        val comparison = FandomWayComparison(Instant.now())
        kept.keep(work, comparison.toApi())
        tasks.plan(work, null, "asked", priority = TaskPriority.ASKED) { reads -> run(work, reads, comparison) }
        return comparison.toApi()
    }

    /** The comparison as a work of the queue: of the type that keeps the universes. */
    private fun work() = stores.withUniverses().firstOrNull()?.let { Task(WholeKind.COMPARE_FANDOM_WAYS, type = it.id) }

    private fun run(work: Task<WholeKind>, reads: WholeReads, comparison: FandomWayComparison) {
        val started = System.currentTimeMillis()
        // The boundary of the comparison: whatever stops it is told on the page, and the comparison finished all
        // the same — else it would stand under way till the application stops
        @Suppress("TooGenericExceptionCaught")
        try {
            val dictionary = stores.type(work.type!!)?.universes?.dictionary(reads) ?: return
            val read = fandoms.read(reads)
            comparison.found =
                FandomRetrieval.of(
                    dictionary.fandoms.keys.associateWith { dictionary.sitesOf(it) },
                    read,
                    learning.card(),
                )
            log.info(
                "The ways of reading the sites' fandoms compared in {} ms: {}",
                System.currentTimeMillis() - started,
                comparison.found.entries.joinToString("; ") { (way, f) ->
                    "${way.name.lowercase()} " +
                        (f?.let { "first %.3f, 1/rank %.3f".format(it.first, it.reciprocal) } ?: "none asked")
                },
            )
        } catch (e: Exception) {
            log.warn("The ways of reading the sites' fandoms could not be compared", e)
            comparison.error = e.message ?: e.javaClass.simpleName
        } finally {
            comparison.millis = System.currentTimeMillis() - started
            comparison.finishedAt = Instant.now()
            kept.keep(work, comparison.toApi())
        }
    }
}

/** The comparison as the page of the models shows it: how well every way found the universes. */
private fun FandomWayComparison.toApi() =
    ApiFandomWayComparison(
        startedAt = startedAt.atOffset(ZoneOffset.UTC),
        finishedAt = finishedAt?.atOffset(ZoneOffset.UTC),
        millis = millis,
        error = error,
        ways =
            found.map { (way, f) ->
                FandomWayFound(FandomWayFound.Way.valueOf(way.name), first = f?.first, reciprocal = f?.reciprocal)
            },
    )
