package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import io.github.vlsergey.recommend4me.worklist.TakenPortion
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import io.github.vlsergey.recommend4me.worklist.WorkFieldFillEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import io.github.vlsergey.recommend4me.worklist.fieldType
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

/**
 * The tops of the texts of this many items of the content type [type] were made or taken away: what the tops of its
 * languages are counted of changed.
 */
data class SiteItemMannerChangeEvent(val type: String, private val items: Int)

/**
 * The tops of this many normalized authors of the content type [type] were made again or taken away: what is read of
 * them — what their texts are made of ([TextCounts]) — changed with them.
 */
data class AuthorMannerChangeEvent(val type: String, private val authors: Int)

/**
 * Every change of the manners of the works of the [type] made ([WorkStage.WORK_MANNER_MAKING]): the stages reading
 * them, or waiting for them, look again.
 */
data class WorkMannerFillEvent(val type: String)

/**
 * THE MANNERS OF THE TEXTS — THE STAGE [WorkStage.WORK_MANNER_MAKING] OF THE TASKS OVER THE WORKS ([StagePortions]): of
 * the works whose chapters, data, items or language changed since it did them, the top of the words of every item's
 * text made where its text or language changed ([WorkManners]), the counts of its language with it, and the tops of
 * their authors and series made anew of their works' ([MannerGroups]) —; one background task of a type over every work,
 * a [PORTION] of them a turn, those it did longest ago first; every work marked done, those whose tops changed dated
 * so, of every item of their works: the expectations read them. The tops of the languages made of their counts by a
 * task of their own after a quiet ([planLanguages]). No word fitted on every text of the type: every work's top is its
 * own (owner, 2026-12-01).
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

    /**
     * The fields of the works filled — the language of a work among them —: the manners of the works the fields got
     * past made.
     */
    @EventListener
    fun fieldsFilled(event: WorkFieldFillEvent) {
        if (event.queueEmpty) plan(tasks.fieldType(), "fields")
    }

    /** The documents of works written anew, of what their manners are made of changed: their manners made. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages) plan(event.type, "items")
    }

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

    /** The tops of the items' texts made: the tops of the languages made anew of them, after a quiet. */
    @EventListener fun itemMannersChanged(event: SiteItemMannerChangeEvent) = planLanguages(event.type, "manner")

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
        if (taken.works.isNotEmpty()) {
            made(type, taken)
            portions.done(STAGE, typeId, taken, taken.keys)
            lists.of(typeId).commit()
            if (!taken.more) events.publishEvent(WorkMannerFillEvent(typeId))
        }
        return taken.more
    }

    /**
     * The tops of the works of the items [taken] made, and those changed dated with their authors' and series' works.
     */
    private fun made(type: TypeStore, taken: TakenPortion) {
        val started = System.currentTimeMillis()
        val index = lists.of(type.id)
        val items = WorkManners.made(type, index, taken.works)
        portions.made(STAGE, type.id, items, taken.at)
        if (items.isEmpty()) return
        // The authors and the series of the works whose tops changed: theirs made anew, their works dated so
        val groups = MannerGroups.refresh(type, MannerGroups.ofItems(type, items))
        val dated = groups.dated - items
        if (dated.isNotEmpty()) type.works.changed(dated, WorkDatum.WORK_AUTHORS_AND_SERIES, Instant.now())
        if (groups.authors > 0) events.publishEvent(AuthorMannerChangeEvent(type.id, groups.authors))
        // Of the works the models of the grades learn of alone: the manners of the others train them nothing
        val learnt = trainingAmong(type, items + dated)
        if (learnt.isNotEmpty()) events.publishEvent(WorkMannerChangeEvent(type.id, learnt.size))
        events.publishEvent(SiteItemMannerChangeEvent(type.id, items.size))
        log.info(
            "{}: of {} works the tops of {} items and of {} authors and series made or taken away, in {} ms",
            type.id,
            taken.works.size,
            items.size,
            groups.groups,
            System.currentTimeMillis() - started,
        )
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
