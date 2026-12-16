package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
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
    private val background: Background,
    private val settings: Settings,
    /** The folder the tasks of the facets are kept in as they are fitted, for a suggester's bench; blank, none. */
    @Value("\${recommend4me.suggestion.tasks-folder:}") tasksFolder: String,
) {
    private val fitting =
        FacetFitting(
            FacetReading(passes, chain, vocabularies, background),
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
        // The source dated waiting beside its models: of every source of the type one work, of the sources changed
        stores.typeOf(store.id).autoChanges.changed(ModelAutoChanges.fields(store.id), Instant.now())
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
     * The refresh of the facets of every source of the [type] whose models wait ([ModelAutoChanges.waiting]: what they
     * learn of changed after they were fitted), planned for [due] for the [reason] — ONE WORK OF THE TYPE, the models
     * of every field of its works (owner, 2026-11-19: not a work a source), whole in the queue of the computations, the
     * works read with it, a portion at a time.
     */
    private fun planRefresh(type: String, due: Instant?, reason: String) =
        tasks.plan(refreshing(type), due, reason) { reads ->
            val of = stores.type(type) ?: return@plan
            val waiting = of.autoChanges.waiting(of.sources.map { ModelAutoChanges.fields(it.id) })
            val sources = of.sources.filter { ModelAutoChanges.fields(it.id) in waiting }
            if (sources.isEmpty()) return@plan
            // The type's dictionaries read once for every source of it
            val once = TypePassRead.of(reads, of, vocabularies)
            sources.forEachIndexed { i, s -> refreshed(reads, s, once, i, sources.size) }
        }

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        // Of a work a source of before, that source
        tasks.resumption.resumes(WholeKind.FIT_FIELD_MODELS) { left, reason ->
            left.work.source?.let { changed(it, reason) } ?: left.work.type?.let { planRefresh(it, null, reason) }
        }
        // Of the facets asked to be fitted anew, those still waiting by their dates
        tasks.resumption.resumes(WholeKind.SEARCH_FIELD_MODEL_ANEW) { left, _ ->
            left.work.source?.let(stores::source)?.let(::planAnew)
        }
    }

    /**
     * As a site's files are opened: what was worked out of facets a source no longer has the model work on forgotten —
     * only when its facets are others than the last start kept ([FACETS]): a pass over every value of every work, never
     * "just in case" (user, 2026-11-18).
     */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        val suggested = chain.facetsOf(s).map { it.key }
        val inferred = s.schema.facets.filter { it.infer }.map { it.key }
        val facets = (suggested.map { "s:$it" } + inferred.map { "i:$it" }).sorted().joinToString(",")
        val name = "$FACETS${s.id}"
        if (settings.get(name) != facets) {
            s.suggestions.keepOnly(suggested)
            settings.set(name, facets)
        }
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
        changes.fitted(ModelAutoChanges.fields(store.id), inputsAt)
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
        val known =
            facets.any { it.key == facetKey } &&
                plugins.suggester(store.id, facetKey) != null &&
                plugins.textEncoder() != null
        if (known) {
            if (store.facetDates.askedAnew(facetKey, Instant.now())) planAnew(store)
            // A facet of no model kept: fitted at all by the refresh of the source, from scratch, of nothing to walk
            // on from
            else changed(store.id, "asked")
        }
        return known
    }

    /**
     * The facets of the [store] the user asked to be fitted anew ([FacetInputDates.askedAnew]) fitted so, the one asked
     * longest ago first.
     */
    private fun planAnew(store: SourceStore) {
        tasks.plan(
            fittingAnew(store),
            null,
            "asked",
            priority = TaskPriority.ASKED,
        ) { reads ->
            var searched = false
            while (true) {
                val facet = store.facetDates.anewWaiting() ?: break
                val at = Instant.now()
                val facets = chain.facetsOf(store)
                val k = facets.indexOfFirst { it.key == facet }
                val encoder = plugins.textEncoder()
                if (k >= 0 && encoder != null) fittedAnew(reads, store, facets, k, encoder)
                store.facetDates.fittedAnew(facet, at)
                searched = true
            }
            // The facets after it in the chain read its values: told, every one of them fitted again, the values filled
            // after ([FacetRefitEvents.searched])
            if (searched) events.publishEvent(FieldModelSearchEvent(store.id))
        }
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
    fun searching(store: SourceStore, facetKey: String): Boolean = store.facetDates.anewWaits(facetKey)

    companion object {
        /** The setting of a source's facets the last start kept, by the source: "s:<suggested>,i:<inferred>,…". */
        private const val FACETS = "suggesters.facets."

        /**
         * The quiet after the last change before a source is refreshed: a page sends itself several times as it grows.
         */
        private const val DELAY_SECONDS = 5L

        /** The refresh of the facets of the type's sources, as the queue of the works tells it planned and running. */
        private fun refreshing(type: String) = Task(WholeKind.FIT_FIELD_MODELS, type = type)

        /** The fitting anew of the facets of the source ([searchAnew]), as the queue of the works tells it. */
        private fun fittingAnew(store: SourceStore) = Task(WholeKind.SEARCH_FIELD_MODEL_ANEW, source = store.id)
    }
}
