package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.interest.WorkInterestChangeEvent
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.mark.SiteItemMarkChangeEvent
import io.github.vlsergey.recommend4me.rating.WorkGradeChangeEvent
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.FieldBatch
import io.github.vlsergey.recommend4me.worklist.InterestMarkedWorkFieldFillEvent
import io.github.vlsergey.recommend4me.worklist.RatedWorkFieldFillEvent
import io.github.vlsergey.recommend4me.worklist.fieldType
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(TrainingTriggers::class.java)

/**
 * WHAT MAKES THE MODELS LEARN AGAIN: the changes the application tells of — the user's grades, marks, tags and answers,
 * the background's chances — each a training planned ([Recommendations.scheduleRetrain]); a type with grades and no
 * model readable, on start. The works' pictures, sets and manners are counted ([WorkFeatureCounts]).
 */
@Component
class TrainingTriggers(
    private val recommendations: Recommendations,
    private val tasks: Tasks,
    private val heldOuts: HeldOutModels,
    private val kept: KeptModels,
    private val stores: Stores,
    private val settings: Settings,
) {

    @EventListener
    fun gradesChanged(event: WorkGradeChangeEvent) {
        settings.set(Recommendations.gradesChangedAt(event.type), System.currentTimeMillis().toString())
        event.items.forEach { heldOuts.forget(it.source, it.id) }
        // The user's change, learnt soon, first only of a press (owner, 2026-11-19: first only "the button 'find the
        // duplicates anew' and the choice of the model; the button 'train'; a page of a graded work opened; the buttons
        // of the page of the models; a field's model searched anew")
        recommendations.scheduleRetrain(event.type, if (event.merged) "regrouped" else "grade")
    }

    @EventListener
    fun marksChanged(event: SiteItemMarkChangeEvent) = recommendations.scheduleRetrain(event.type, "mark")

    /** The user's mark of interest, as a grade: the user's change, learnt soon. */
    @EventListener
    fun interestChanged(event: WorkInterestChangeEvent) =
        recommendations.scheduleRetrain(event.type, if (event.merged) "regrouped" else "interest")

    /** Tags merged, or put above and under others: the works' tags, features of the works, changed. */
    @EventListener fun tagsChanged(event: TagChangeEvent) = recommendations.scheduleRetrain(event.type, "tags")

    /** The user said what a work has or has not: its features, the user's word over the model's. */
    @EventListener
    fun answered(event: WorkFieldChangeEvent) {
        event.itemIds.forEach { heldOuts.forget(event.source, it) }
        val source = stores.source(event.source) ?: return
        if (
            source.ratings.ofItems(event.itemIds).any { it.current } ||
                source.interest.ofItems(event.itemIds).isNotEmpty()
        ) {
            recommendations.scheduleRetrain(event.type, "answer")
        }
    }

    /** Only a change to a training example matters. A facet answer alone supplies neither training label. */
    @EventListener fun ratedFieldFilled(event: RatedWorkFieldFillEvent) = trainingField(event.batch)

    @EventListener fun interestFieldFilled(event: InterestMarkedWorkFieldFillEvent) = trainingField(event.batch)

    private fun trainingField(batch: FieldBatch) {
        recommendations.scheduleRetrain(tasks.fieldType(), "chances", fieldsAt = batch.asOf)
    }

    /**
     * A site's item removed: of a graded work, the training's work changed — an item fewer, or the work gone with its
     * last item — learnt again; its grade is the work's, unchanged.
     */
    @EventListener
    fun removed(event: SiteItemRemoveEvent) {
        heldOuts.forget(event.source, event.itemId)
        if (event.graded) recommendations.scheduleRetrain(event.type, "removal")
    }

    /** A model that could not be read, or none, is trained as its type is opened where there are grades. */
    @EventListener
    fun trainIfMissing(event: TypeStoreOpenEvent) {
        val t = stores.type(event.type) ?: return
        if (kept.load(t) == null && t.sources.any { it.ratings.gradeCounts().isNotEmpty() }) {
            recommendations.scheduleRetrain(t.id, "noModel")
        }
    }
}
