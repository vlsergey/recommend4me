package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskKeys
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(FacetRefits::class.java)

/**
 * THE MODELS OF A SOURCE'S FACETS FITTED AGAIN, in the background, in the queue of the computations, down the chain
 * ([FacetChain]): the fitting and the reading follow the same chain, a facet is judged on what it was fitted on.
 *
 * They are fitted again whenever anything they learn from changed ([FacetRefitEvents]; the fingerprint of the whole
 * facet); a fitting under way is given up for a newer change and made again after it. And from scratch when the user
 * asks for it ([searchAnew]). Of a source's facets those whose models are not current by their dates are fitted
 * ([FacetInputDates]; #22): an answer dates its facet, what is of no facet alone makes every one of the source to be
 * fitted again ([everyFacetChanged]). Of the data nothing is kept between operations; only the work waiting: the
 * sources with changes, how many changes each had.
 */
@Service
internal class FacetRefits(
    private val stores: Stores,
    private val plugins: Plugins,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
    private val chain: FacetChain,
    private val vocabularies: FacetVocabularies,
    private val passes: WorkPasses,
    private val settings: Settings,
    /** The folder the tasks of the facets are kept in as they are fitted, for a suggester's bench; blank, none. */
    @Value("\${recommend4me.suggestion.tasks-folder:}") tasksFolder: String,
) {
    private val fitting =
        FacetFitting(
            FacetReading(passes, chain, vocabularies),
            FacetScoring(),
            tasksFolder.ifBlank { null }?.let(Path::of),
        )

    /**
     * Something the source's models learn from changed — the [reason], a key the interface words, told in the queue of
     * the works till the refresh begins: the source is refreshed [DELAY_SECONDS] after the first change of a series,
     * not put off by the next ones. A refresh under way is not given up: it goes on to its end, and the one planned
     * then works on all that came meanwhile (user, 2026-11-18: of the fitting given up a tenth of a second after its
     * start at every page a re-read of ficbook's kept pages brought, never ending while it lasted).
     */
    fun changed(source: String, reason: String) {
        val store = stores.source(source) ?: return
        if (chain.facetsOf(store).isEmpty()) return
        val work = refreshing(store.type)
        // The source kept waiting in the queue: of every source of the type one work, of the sources changed
        tasks.keys.want(work, listOf(store.id))
        val due = if (tasks.planned.any { it.work == work }) null else Instant.now().plusSeconds(DELAY_SECONDS)
        planRefresh(store.type, due, reason)
    }

    /**
     * Something every facet of the source learns from changed, of no facet alone — a dictionary, the user's word on its
     * items, the site's data of the works the models learn of —, for the [reason]: every facet's model to be fitted
     * again, whatever its dates ([FacetInputDates.forget]), and the source refreshed ([changed]).
     */
    fun everyFacetChanged(source: String, reason: String) {
        val store = stores.source(source) ?: return
        store.facetDates.forget(chain.facetsOf(store).map { it.key })
        changed(source, reason)
    }

    /**
     * [changes] of no word of the user's of what the source's models learn from — the works the user answered on or
     * rated —, for the [reason]: counted beside the models, fitted again once they come to a hundredth of the works the
     * models learnt of ([ModelAutoChanges]).
     */
    fun counted(source: String, reason: String, changes: Int) {
        if (changes == 0) return
        if (stores.typeOf(source).autoChanges.count(ModelAutoChanges.fields(source), changes)) {
            everyFacetChanged(source, reason)
        }
    }

    /**
     * The refresh of the facets of every source of the [type] the queue keeps waiting ([TaskKeys.wanted]), planned for
     * [due] for the [reason] — ONE WORK OF THE TYPE, the models of every field of its works (owner, 2026-11-19: not a
     * work a source), whole in the queue of the computations, the works read with it, a portion at a time.
     */
    private fun planRefresh(type: String, due: Instant?, reason: String) =
        tasks.plan(refreshing(type), due, reason) { reads ->
            val work = refreshing(type)
            val taken = tasks.keys.wanted(work)
            val of = stores.type(type)
            val sources = of?.sources.orEmpty().filter { it.id in taken }
            // The type's dictionaries read once for every source of it
            val once = of?.let { TypePassRead.of(reads, it, vocabularies) }
            sources.forEachIndexed { i, s -> refreshed(reads, s, once!!, i, sources.size) }
            tasks.keys.done(work, taken)
        }

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        // Of a work a source of before, that source
        tasks.resumption.resumes(WholeKind.FIT_FIELD_MODELS) { left, reason ->
            left.work.source?.let { changed(it, reason) } ?: left.work.type?.let { planRefresh(it, null, reason) }
        }
    }

    /**
     * On the start: what was worked out of facets a source no longer has the model work on forgotten — only when its
     * facets are others than the last start kept ([FACETS]): a pass over every value of every work, never "just in
     * case" (user, 2026-11-18). And the models of a source fitted again of a facet whose calibration is kept in a
     * format this version does not read ([SuggestionRepository.unreadCalibrations]): till then its chances are the
     * suggester's own, uncalibrated, and nothing else would fit it again before an answer on the facet (2026-12-04,
     * ficbook's universes and characters after a calibration of a new format went live).
     */
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        stores.sources.forEach { s ->
            val suggested = chain.facetsOf(s).map { it.key }
            val inferred = s.schema.facets.filter { it.infer }.map { it.key }
            val facets = (suggested.map { "s:$it" } + inferred.map { "i:$it" }).sorted().joinToString(",")
            val name = "$FACETS${s.id}"
            if (settings.get(name) != facets) {
                s.suggestions.keepOnly(suggested)
                settings.set(name, facets)
            }
            val unread = s.suggestions.unreadCalibrations()
            if (unread.isNotEmpty()) {
                s.facetDates.forget(unread)
                changed(s.id, "calibrationFormat")
            }
        }
    }

    /**
     * Fits the model of every facet of the source again when what it learns from changed, down the chain. For a caller
     * that waits for it: carried through whatever changes meanwhile; those are refreshed after their quiet. A work of
     * its own, never joined to the background's alike.
     */
    fun refresh(store: SourceStore) =
        tasks.run(refreshing(store.type), mapOf("asked" to 1), joinAlike = false) { reads ->
            refreshed(reads, store, TypePassRead.of(reads, stores.typeOf(store.id), vocabularies), 0, 1)
        }

    /**
     * The model of every facet of the [store] fitted again, down the chain; given up only as the application stops
     * ([Tasks.stopping]), with a [CancellationException]. How long each step took told to the log.
     *
     * ONE WORK OF THE QUEUE, THE WORKS READ A PORTION AT A TIME ([WorkPasses.forEachPortion]): no pass holds more than
     * [TaskPortions.MOST] works (user, 2026-11-17). A facet after another, each walking the works as often as its value
     * side, its fitting and its cutoff need ([FacetFitting]), the facets before it in the chain made now by their
     * models just fitted ([FacetChain.before]). Only the models are made: the values they give the works are filled
     * into the index of the list after them, last of the queue ([FieldModelFitEvent]; user, 2026-11-18: "split every
     * such work in two: making new models and filling the works with the new computed data").
     */
    private fun refreshed(reads: WholeReads, store: SourceStore, type: TypePassRead, of: Int, sources: Int) {
        val encoder = plugins.textEncoder() ?: return
        val stop = { tasks.stopping }
        val facets = chain.facetsOf(store)
        val started = System.currentTimeMillis()
        // The changes of no word of the user's counted till now: those this fitting reads, let go after it
        val changes = stores.typeOf(store.id).autoChanges
        val counted = changes.of(ModelAutoChanges.fields(store.id))?.changes ?: 0
        // What is done, told to the queue: every facet a step (user, 2026-11-18: "a progress indicator is needed")
        val steps = facets.size.coerceAtLeast(1).toDouble()
        tasks.progress(of.toDouble() / sources, TaskStep.READ_CHARACTERS)
        // The inputs as they are now: what changes while they are read is dated after, fitted at the next pass
        val inputsAt = Instant.now()
        val once = SourcePassRead(type, UserWord.of(reads, store))
        val read = System.currentTimeMillis()
        val progress = LoggedProgress(log, "${store.id}: the models of the facets fitted", facets.size.toLong())
        // A facet whose model came out other than it was: those after it in the chain read it, fitted whatever their
        // dates
        var changed = false
        val took =
            facets.indices.map { k ->
                tasks.progress(
                    (of + k / steps) / sources,
                    TaskStep.FIT_FACET,
                    I18nKeys.facetLabel(store.id, facets[k]),
                )
                val began = System.currentTimeMillis()
                val suggester = plugins.suggester(store.id, facets[k].key)
                val fit = fitting.fit(store, facets, k, suggester, encoder, once, inputsAt, stop, before = changed)
                changed = changed || fit == FacetFit.CHANGED
                progress.advance()
                "${facets[k].key} ${if (fit == FacetFit.CURRENT) "current" else System.currentTimeMillis() - began}"
            }
        log.info(
            "{}: the models of every facet fitted in {} ms: the user's word read {}, the facets {}",
            store.id,
            System.currentTimeMillis() - started,
            read - started,
            took,
        )
        changes.learnt(
            ModelAutoChanges.fields(store.id),
            store.suggestions.suggesters().mapNotNull { it.fit?.items }.maxOrNull(),
        )
        changes.letGo(ModelAutoChanges.fields(store.id), counted)
        // The values the models give every work filled anew only of a model other than it was
        if (changed) events.publishEvent(FieldModelFitEvent(store.id))
    }

    /**
     * The facet's suggester fitted again FROM SCRATCH — every setting tried anew, not a short walk on from the state
     * fitted last: the user asked for it on the page of the models, and it goes ahead of the background's works. Its
     * context, the facets before it in the chain, as the last pass kept them. In the background; false when the source
     * has no such facet.
     */
    fun searchAnew(store: SourceStore, facetKey: String): Boolean {
        val facets = chain.facetsOf(store)
        val k = facets.indexOfFirst { it.key == facetKey }
        val encoder = plugins.textEncoder()
        if (k < 0 || plugins.suggester(store.id, facetKey) == null || encoder == null) return false
        tasks.plan(
            fittingAnew(store, facetKey),
            null,
            "asked",
            priority = TaskPriority.ASKED,
            // The facets after it in the chain read its values: every one of them fitted again, the values filled after
            after = { _: Unit -> changed(store.id, "chances") },
        ) { reads ->
            fittedAnew(reads, store, facets, k, encoder)
        }
        return true
    }

    /** The [k]-th of the [facets] fitted anew ([searchAnew]). */
    private fun fittedAnew(
        reads: WholeReads,
        store: SourceStore,
        facets: List<FacetDef>,
        k: Int,
        encoder: TextEncoder,
    ) {
        // The suggester named when it runs: one chosen meanwhile is the one fitted
        val suggester = plugins.suggester(store.id, facets[k].key) ?: return
        val inputsAt = Instant.now()
        val once =
            SourcePassRead(TypePassRead.of(reads, stores.typeOf(store.id), vocabularies), UserWord.of(reads, store))
        val fit = fitting.fit(store, facets, k, suggester, encoder, once, inputsAt, { tasks.stopping }, anew = true)
        // The facets after it in the chain read its values: every one of them fitted again at the pass planned after,
        // which finds this one current — the values it gives the works filled anew of it here
        store.facetDates.forget(facets.drop(k + 1).map { it.key })
        if (fit == FacetFit.CHANGED) events.publishEvent(FieldModelFitEvent(store.id))
    }

    /** Whether the facet's suggester is to be fitted anew, or being fitted anew ([searchAnew]). */
    fun searching(store: SourceStore, facetKey: String): Boolean = tasks.due(fittingAnew(store, facetKey))

    companion object {
        /** The setting of a source's facets the last start kept, by the source: "s:<suggested>,i:<inferred>,…". */
        private const val FACETS = "suggesters.facets."

        /**
         * The quiet after the last change before a source is refreshed: a page sends itself several times as it grows.
         */
        private const val DELAY_SECONDS = 5L

        /** The refresh of the facets of the type's sources, as the queue of the works tells it planned and running. */
        private fun refreshing(type: String) = Task(WholeKind.FIT_FIELD_MODELS, type = type)

        /** The fitting anew of a facet of the source ([searchAnew]), as the queue of the works tells it. */
        private fun fittingAnew(store: SourceStore, facetKey: String) =
            Task(WholeKind.SEARCH_FIELD_MODEL_ANEW, source = store.id, facet = facetKey)
    }
}
