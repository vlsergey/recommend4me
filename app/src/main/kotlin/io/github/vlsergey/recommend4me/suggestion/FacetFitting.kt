package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(FacetFitting::class.java)

/**
 * What a pass over a facet came to: its model [CURRENT] — nothing it reads changed since its inputs were held, nothing
 * read —, made again the [SAME] as it was, or [CHANGED] — fitted again, its values or its cutoff other: what the facets
 * after it in the chain read of it other.
 */
internal enum class FacetFit {
    CURRENT,
    SAME,
    CHANGED,
}

/**
 * ONE FACET'S MODEL FITTED AGAIN when what it learns from changed, and every work's chances of it made and their values
 * kept — the context of the facets after it in the chain. Nothing is read of a facet whose model is current by its
 * dates ([FacetInputDates]; #22): of its source's facets the one answered on, and those after a facet changed, are
 * walked, not every one. Every walk of it over the works a portion at a time ([FacetPass]): the works' values, of which
 * its value side is made ([ValueSide]); the fitting's own, as many as it needs ([FacetPortions]); the chances made
 * ([FacetScoring]). One fitting of a facet at a time; a fitting of one facet does not wait for a long fitting of
 * another.
 */
internal class FacetFitting(
    private val reading: FacetReading,
    private val scoring: FacetScoring,
    /**
     * The folder every task of a whole facet is kept in as it is fitted, a portion a file ([SuggestionTaskFile]) — what
     * the benches of a suggester fit again by hand (`recommend4me.suggestion.tasks-folder`); null, none is.
     */
    private val tasksFolder: Path?,
) {
    /** One lock a facet, by "source/facet". */
    private val locks = ConcurrentHashMap<String, ReentrantLock>()

    /**
     * The model of the [k]-th of the [facets] fitted again when what it learns from changed — every setting tried anew
     * when [anew], the user asked for it ([FacetRefits.searchAnew]) — and of a calibrated one its cutoff made of every
     * work's chances ([FacetScoring]); the values it gives the works filled after ([FieldModelFitEvent]). [stop] is
     * asked between the portions and the stages, and by the fitting between its steps: the application stops, and the
     * work is given up with a [CancellationException] before anything half made is kept. [once]: what the pass over the
     * source's facets read once — the dictionary's characters, the user's word on the works —, as the inputs were
     * [inputsAt], the date the model is kept holding them by. Nothing read of a model current by its dates unless
     * [anew] or a facet [before] it in the chain changed in the pass.
     */
    fun fit(
        store: SourceStore,
        facets: List<FacetDef>,
        k: Int,
        suggester: FacetSuggester?,
        encoder: TextEncoder,
        once: SourcePassRead,
        inputsAt: Instant,
        stop: () -> Boolean,
        anew: Boolean = false,
        before: Boolean = false,
    ): FacetFit {
        val facet = facets[k]
        val current = !anew && !before && suggester?.let { store.facetDates.of(facet.key)?.current(it.id) } == true
        return when {
            // Of no suggester, the drafts and the models of their own alone: nothing to fit
            suggester == null -> FacetFit.SAME
            current -> FacetFit.CURRENT
            else ->
                locks
                    .computeIfAbsent("${store.id}/${facet.key}") { ReentrantLock() }
                    .withLock {
                        walked(
                            FacetPass(store, facet, k, encoder, once, reading, checkpoint(store, facet, stop)),
                            suggester,
                            inputsAt,
                            stop,
                            anew,
                        )
                    }
        }
    }

    /** What is asked between the portions and the stages: throws once the application stops. */
    private fun checkpoint(store: SourceStore, facet: FacetDef, stop: () -> Boolean): () -> Unit = {
        if (stop()) throw CancellationException("${store.id}: ${facet.key} given up: the application stops")
    }

    /**
     * The facet of the [pass] walked: its model kept or fitted again by the [suggester], its cutoff made anew, its
     * inputs held as of [inputsAt]; whether it came out other than it was.
     */
    private fun walked(
        pass: FacetPass,
        suggester: FacetSuggester,
        inputsAt: Instant,
        stop: () -> Boolean,
        anew: Boolean,
    ): FacetFit {
        val modelled = modelled(pass, suggester, stop, anew, checkpoint(pass.store, pass.facet, stop))
        val moved = modelled?.let { scoring.walk(pass, it.model, it.fitted) } ?: false
        pass.store.facetDates.held(pass.facet.key, inputsAt)
        return if (modelled?.changed == true || moved) FacetFit.CHANGED else FacetFit.SAME
    }

    /**
     * A facet's model as a pass made it ([model]), whether it is other than kept before ([changed]), and the tasks of
     * the portions of the works it learnt of ([fitted]), made at the first walk that needed them.
     */
    private class Modelled(val model: PassModel, val changed: Boolean, val fitted: Lazy<List<FittingPortion>>)

    /**
     * The facet's model of the [pass] by the [suggester]: its value side read of a walk over the works' values, the
     * model kept or fitted again ([modelOf]); null when the facet has no value to choose from or the suggester fits
     * none.
     */
    private fun modelled(
        pass: FacetPass,
        suggester: FacetSuggester,
        stop: () -> Boolean,
        anew: Boolean,
        checkpoint: () -> Unit,
    ): Modelled? {
        val store = pass.store
        val facet = pass.facet
        val started = System.currentTimeMillis()
        val works = pass.said.answered(facet.key)
        // The values a model learns of are what the works it learns of have and were answered of, and of a facet of a
        // dictionary of no universes its values: no walk over every work to count them (owner, 2026-11-19). A value no
        // work it learnt of had — a pairing of a work's own characters — is scored by its features as the works
        // are read ([KeptValues])
        val counted = pass.counted(works)
        val side = pass.side(counted.count, pass.said.answers.all)
        val read = System.currentTimeMillis() - started
        val portionCount = counted.portions.size
        val countedWorks = counted.count.works
        checkpoint()
        // The task of every portion made once, at the first walk that needs them, and handed to every walk after
        // (owner, 2026-12-12): of a model kept as it was and no calibration, none
        val fitted = lazy { pass.prepared(counted, side) }
        val portions = FacetPortions(pass, side, works, fitted)
        // The task kept in files when asked for, a portion a file: its fitting made again and measured apart
        tasksFolder?.let { dir -> keepTasks(store, facet, portions, dir) }
        // Of no work answered on, nothing to learn of: the works' values are the site's and the drafts' alone
        val model =
            if (side.values.isEmpty() || works.isEmpty()) null
            else modelOf(store, facet, suggester, portions, side, stop, anew)
        checkpoint()
        log.info(
            "{}: {} of {} works, {} of them answered on, and {} values read in {} ms, its model {} in {} ms; the " +
                "{} portions counted",
            store.id,
            facet.key,
            countedWorks,
            works.size,
            side.values.size,
            read,
            when {
                model == null -> "none"
                model.changed -> "made anew"
                else -> "as it was"
            },
            System.currentTimeMillis() - started - read,
            portionCount,
        )
        // The calibration kept with the model as it is now
        return model?.let {
            Modelled(
                PassModel(suggester, it.bytes, side, store.suggestions.scoring(facet.key)?.calibration),
                it.changed,
                fitted,
            )
        }
    }

    /** Every portion of the facet's task kept in a file of the folder [dir] ([SuggestionTaskFile]). */
    private fun keepTasks(store: SourceStore, facet: FacetDef, portions: FacetPortions, dir: Path) {
        var n = 0
        portions.forEach { SuggestionTaskFile.write(it, dir.resolve("${store.id}-${facet.key}-${n++}.task.gz")) }
    }

    /**
     * The facet's model of the value [side]: the one kept when it was fitted on the same and its calibration is read,
     * else fitted again on the [portions] — from the state fitted last unless [anew]. Null when the suggester fits
     * none.
     */
    private fun modelOf(
        store: SourceStore,
        facet: FacetDef,
        suggester: FacetSuggester,
        portions: FacetPortions,
        side: ValueSide,
        stop: () -> Boolean,
        anew: Boolean,
    ): MadeModel? {
        val stored = store.suggestions.suggester(facet.key)?.takeIf { it.suggester == suggester.id }
        val before = store.suggestions.scoring(facet.key)?.takeIf { it.suggester == suggester.id }
        val kept = stored?.let { suggester.unpack(it.content, portions.values) }
        val current = !anew && kept != null && stored.basis == side.basis
        return if (current) keepValues(store, facet, suggester, side, stored, before, kept)
        else refit(store, facet, suggester, portions, side, if (anew) null else kept, stop)?.let { MadeModel(it, true) }
    }

    /** A facet's scoring as [modelOf] made it ([bytes]), and whether it is other than kept before ([changed]). */
    private class MadeModel(val bytes: ByteArray, val changed: Boolean)

    /**
     * Of a model kept current: its model as it is kept ([before]); or, fitted before the values it chooses from or its
     * model as it is now were kept — the model of another suggester's making, the values' weights not in it — made of
     * the state kept and kept now, not fitted again.
     */
    private fun keepValues(
        store: SourceStore,
        facet: FacetDef,
        suggester: FacetSuggester,
        side: ValueSide,
        stored: StoredSuggester,
        before: KeptScoring?,
        kept: FittedSuggester,
    ): MadeModel {
        if (stored.values == side.values && before != null && suggester.weights(before.bytes) != null) {
            return MadeModel(before.bytes, false)
        }
        return MadeModel(
            kept.model(side.task()).also { store.suggestions.keepValues(facet.key, side.values, it) },
            true,
        )
    }

    /**
     * The model fitted again on the [portions] and kept, from the state fitted last when there is one ([previous]): the
     * data moved a little since. Null when the suggester fits none.
     */
    private fun refit(
        store: SourceStore,
        facet: FacetDef,
        suggester: FacetSuggester,
        portions: FacetPortions,
        side: ValueSide,
        previous: FittedSuggester?,
        stop: () -> Boolean,
    ): ByteArray? {
        val started = System.currentTimeMillis()
        val fresh = suggester.fit(portions, previous, stop) ?: return null
        if (stop()) throw CancellationException("${store.id}: ${facet.key} given up: the application stops")
        val millis = System.currentTimeMillis() - started
        val fit = SuggesterFit(fresh.report, millis, portions.items, side.values.size)
        val model = fresh.model(side.task())
        // Of what its folds said of the values the user answered on; of a fitting that held none out, the one kept of
        // the same suggester alone, another's made of the scale of its own scores: of the tests' counting, which holds
        // nothing out, chosen after bilinear-2, the tag "w" the user said no to six times was 0.515 by bilinear-2's
        // calibration of some runs (facet-suggesters.feature)
        val kept = store.suggestions.scoring(facet.key)?.takeIf { it.suggester == suggester.id }?.calibration
        val calibration =
            fresh.heldOut?.let { held ->
                val answered = portions.answered(held)
                // The cutoff of the last pass over every work kept till the next works it out anew
                kept?.threshold?.let { Calibration.fit(answered, it) } ?: Calibration.fit(answered)
            } ?: kept
        val packing = System.currentTimeMillis()
        val packed = fresh.pack()
        val packedAt = System.currentTimeMillis()
        store.suggestions.saveSuggester(
            facet.key,
            suggester.id,
            Instant.now(),
            side.basis,
            packed,
            side.values,
            model,
            fit,
            calibration,
        )
        log.info(
            "{}: the suggester of {} fitted on {} items, {} values in {} ms; calibrated of {} answers, " +
                "likely from {}, state packed in {} ms, saved in {} ms",
            store.id,
            facet.key,
            portions.items,
            side.values.size,
            millis,
            calibration?.answers ?: 0,
            calibration?.threshold?.let { "%.3f".format(it) },
            packedAt - packing,
            System.currentTimeMillis() - packedAt,
        )
        return model
    }
}
