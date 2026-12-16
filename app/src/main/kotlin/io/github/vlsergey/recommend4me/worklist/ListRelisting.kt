package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Duration
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * THE ITEMS ASKED TO BE WRITTEN TO THE INDEX OF THE LIST ANEW OF WHAT IS NOT THEIR OWN DATA (owner, 2026-12-15: "if we
 * need to do something apart of the sources and of the normalized works, it may be split into two tasks"), two works of
 * the queue, each by the dates of its own rows: of a content type, the normalized works the user's word changed after
 * their items were last asked — an answer, a grade, a mark of interest, two works merged or taken apart —, the one
 * waiting longest first; of every type, the changes of the dictionaries the works are drafted by not applied yet, of
 * the journal ([io.github.vlsergey.recommend4me.draft.DictionaryChanges]), the one waiting longest first, the documents
 * holding their values found in every index ([ListDictionary]), the changes applied 7 days before gone. The items asked
 * wait to be written as never written ([io.github.vlsergey.recommend4me.item.ItemChanges.relist]), the writing of their
 * sources planned ([ListIndexing]); a work or a change is dated done of what it was as it was read, once its items are
 * asked — a change meanwhile makes it wait again, a stop between the two asks them again.
 */
@Component
class ListRelisting(
    private val stores: Stores,
    private val tasks: Tasks,
    private val indexes: ListIndexes,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of them: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WORKS) { left, reason -> left.work.type?.let { planWorks(it, reason) } }
        tasks.resumption.resumes(DICTIONARIES) { _, reason -> planDictionaries(reason) }
    }

    /**
     * The [datum] of the works of the [items] of the content type [type] changed by the user's word: dated
     * ([io.github.vlsergey.recommend4me.work.WorkChanges]), the asking of their items planned for the [reason].
     */
    fun worksChanged(type: TypeStore, items: Collection<ItemKey>, datum: WorkDatum, reason: String) {
        type.works.changed(items, datum, Instant.now())
        planWorks(type.id, reason)
    }

    /**
     * The asking of the items of the works of the content type [typeId] the user's word changed planned, for the
     * [reason]: of the user's own action, ahead of the background's works.
     */
    fun planWorks(typeId: String, reason: String) =
        tasks.plan(
            Task(WORKS, type = typeId),
            Instant.now().plusSeconds(QUIET_SECONDS),
            reason,
            priority = TaskPriority.USER.takeIf { reason in USERS },
        ) {
            if (relistWorks(typeId)) tasks.again(MORE)
        }

    /** The applying of the changes of the dictionaries planned, for the [reason]. */
    fun planDictionaries(reason: String) =
        tasks.plan(Task(DICTIONARIES), Instant.now().plusSeconds(QUIET_SECONDS), reason) {
            if (applyDictionaries()) tasks.again(MORE)
        }

    /** Whether a work of the [type] waits for its items to be asked. */
    fun worksWait(type: TypeStore): Boolean = type.works.waiting(1).isNotEmpty()

    /** Whether a change of the dictionaries waits to be applied. */
    fun dictionariesWait(): Boolean = stores.dictionaryChanges.anyWaiting()

    /** The items of the next portion of the works of the type [typeId] waiting asked: whether more wait. */
    private fun relistWorks(typeId: String): Boolean {
        val type = stores.type(typeId) ?: return false
        val at = Instant.now()
        val waiting = type.works.waiting(PORTION)
        tasks.running?.result(TaskResultKey.WORKS, waiting.size.toLong())
        relisted(type.works.itemsOf(waiting).values.flatten())
        type.works.listed(waiting, at)
        return waiting.size >= PORTION
    }

    /**
     * The next portion of the changes of the dictionaries waiting applied — the items holding their values in every
     * index asked —, those applied 7 days before gone: whether more wait.
     */
    private fun applyDictionaries(): Boolean {
        val journal = stores.dictionaryChanges
        val at = Instant.now()
        val changes = journal.waiting(CHANGES)
        if (changes.isNotEmpty()) {
            tasks.running?.result(TaskResultKey.CHANGES, changes.size.toLong())
            stores.types.forEach { type -> relisted(ListDictionary.reached(type, indexes.of(type.id), changes.values)) }
            journal.applied(changes.keys, at)
        }
        journal.cleaned(at.minus(KEPT))
        return changes.size >= CHANGES
    }

    /** The values of the works of the [items] changed: their documents to be written anew, told so of every source. */
    fun relisted(items: Collection<ItemKey>) {
        val at = Instant.now()
        items
            .also { tasks.running?.result(TaskResultKey.ASKED, it.size.toLong()) }
            .groupBy({ it.source }, { it.id })
            .forEach { (sourceId, ids) ->
                stores.source(sourceId)?.let { s ->
                    s.changes.relist(ids, at)
                    events.publishEvent(SiteItemValueChangeEvent(sourceId))
                }
            }
    }

    private companion object {
        /** The work asking the items of the works the user's word changed. */
        private val WORKS = KeyedKind.RELIST_CHANGED_WORKS

        /** The work applying the changes of the dictionaries. */
        private val DICTIONARIES = KeyedKind.APPLY_DICTIONARY_CHANGES

        /** The works a turn asks the items of: the memory of a turn of many, not a meaning. */
        private const val PORTION = 10_000

        /** The changes of the dictionaries a turn applies: each may reach many items. */
        private const val CHANGES = 1_000

        /** How long a change applied is kept in the journal (owner, 2026-12-15: "say, 7 days"). */
        private val KEPT = Duration.ofDays(7)

        /** The quiet after a change before it is applied: the changes of a moment applied at once. */
        private const val QUIET_SECONDS = 1L

        /** The reason a turn with more left after its portion plans the next. */
        private const val MORE = "sweep"

        /** The reasons that are the user's own actions: their asking goes ahead of the background's works. */
        private val USERS = setOf("answer", "grade", "interest")
    }
}
