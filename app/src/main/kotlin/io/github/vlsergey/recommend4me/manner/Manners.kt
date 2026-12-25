package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import io.github.vlsergey.recommend4me.worklist.TakenPortion
import io.github.vlsergey.recommend4me.worklist.WorkChapterTextChangeEvent
import io.github.vlsergey.recommend4me.worklist.WorkLanguageChangeEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import io.github.vlsergey.recommend4me.worklist.trainingAmong
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Manners::class.java)

/**
 * The manners of this many items the models of the grades learn of were made again: the models may want to learn them.
 */
data class WorkMannerChangeEvent(val type: String, val items: Int)

/** A committed change to the word or character counts of these normalized works. */
data class WorkWordStatisticsChangeEvent(val type: String, val works: Set<Long>, val at: Instant)

/** An item's words changed the totals of one or more languages. */
data class LanguageWordCountsChangeEvent(val type: String)

/**
 * The tops of normalized authors of the content type [type] were made again or taken away: what is read of them — what
 * their texts are made of ([TextCounts]) — changed with them.
 */
data class AuthorMannerChangeEvent(val type: String)

/** A portion of text statistics is ready for predictions. */
data class WorkMannerFillEvent(val type: String)

/**
 * Word statistics of the works themselves. Only changed chapters need to be read. A language change transfers the
 * counts already kept for the work to its new language. The statistics of authors and series are made independently by
 * [GroupMannerChanges].
 */
@Component
class Manners(
    private val stores: Stores,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val portions: StagePortions,
    private val events: ApplicationEventPublisher,
) : StageWork {
    override val stage
        get() = STAGE

    override val kind
        get() = MAKING

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(MAKING) { left, reason ->
            val type = left.work.type ?: return@resumes
            plan(type, reason)
        }
        tasks.resumption.resumes(LANGUAGES) { left, reason -> left.work.type?.let { planLanguages(it, reason) } }
    }

    /** A type opened: of a language counted of no top made, its top. */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        if (type.mannerTops.languages.unmade()) planLanguages(type.id, "start")
    }

    /** Wait for the list to commit the date of the chapters or the effective language. */
    @EventListener fun chaptersChanged(event: WorkChapterTextChangeEvent) = plan(event.type, "parts")

    @EventListener fun languageChanged(event: WorkLanguageChangeEvent) = plan(event.type, "language")

    /** The manners of the works of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, reason: String) =
        tasks.plan(
            Task(MAKING, type = typeId),
            null,
            reason,
            priority = TaskPriority.BACKGROUND,
        ) {
            if (turn(typeId)) tasks.again("sweep")
        }

    /** A language may gain or lose the same words when a work moves between languages. */
    @EventListener fun countsChanged(event: LanguageWordCountsChangeEvent) = planLanguages(event.type, "manner")

    /** The tops of the languages of the [typeId] made anew of their counts, after a quiet, for the [reason]. */
    private fun planLanguages(typeId: String, reason: String) =
        tasks.plan(
            Task(LANGUAGES, type = typeId),
            Instant.now().plusSeconds(QUIET_SECONDS),
            reason,
            priority = TaskPriority.BACKGROUND,
        ) { reads ->
            stores.type(typeId)?.let { type ->
                val started = System.currentTimeMillis()
                val made = type.mannerTops.languages.make(reads, LanguageTops.WORDS)
                log.info(
                    "{}: the tops of the languages made: {}, in {} ms",
                    typeId,
                    made,
                    System.currentTimeMillis() - started,
                )
            }
        }

    /** ONE TURN: the next [portion] works of the [typeId] whose manners are to be made, made; whether more is left. */
    internal fun turn(typeId: String, portion: Int = PORTION): Boolean {
        val type = stores.type(typeId) ?: return false
        val taken = portions.next(STAGE, typeId, type.sources.map { it.id }, portion)
        if (taken.works.isNotEmpty()) made(type, taken)
        return taken.more
    }

    private fun made(type: TypeStore, taken: TakenPortion) {
        val started = System.currentTimeMillis()
        val index = lists.of(type.id)
        val changes = WorkManners.made(type, index, taken.works)
        val items = affectedItems(type, changes.items)
        portions.made(STAGE, type.id, items, taken.at)
        portions.done(STAGE, type.id, taken, taken.keys)
        index.commit()
        if (changes.languageCounts) events.publishEvent(LanguageWordCountsChangeEvent(type.id))
        if (changes.statistics.isNotEmpty()) {
            val works = type.works.worksOf(changes.statistics).values.toSet()
            if (works.isNotEmpty()) events.publishEvent(WorkWordStatisticsChangeEvent(type.id, works, Instant.now()))
        }
        if (items.isNotEmpty()) {
            val learnt = trainingAmong(type, items)
            if (learnt.isNotEmpty()) events.publishEvent(WorkMannerChangeEvent(type.id, learnt.size))
        }
        events.publishEvent(WorkMannerFillEvent(type.id))
        log.info(
            "{}: word statistics of {} works checked, {} counts changed, {} language only, {} items affected, in {} ms",
            type.id,
            taken.works.size,
            changes.statistics.size,
            changes.items.size - changes.statistics.size,
            items.size,
            System.currentTimeMillis() - started,
        )
    }

    /** All editions share the work's features, including the language used for comparison. */
    private fun affectedItems(type: TypeStore, changed: Set<ItemKey>): Set<ItemKey> {
        if (changed.isEmpty()) return emptySet()
        val clusters = WorkClusters.of(type.links.groupsOf(changed))
        return changed.flatMapTo(HashSet()) { clusters.members(it) }
    }

    companion object {
        private val MAKING = KeyedKind.MAKE_WORK_MANNERS

        private val LANGUAGES = WholeKind.MAKE_LANGUAGE_TOPS

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.WORK_MANNER_MAKING

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** The quiet after the last top changed before the tops of the languages are made: the stage goes on. */
        private const val QUIET_SECONDS = 600L
    }
}
