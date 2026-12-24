package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.manner.WorkMannerFillEvent
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import io.github.vlsergey.recommend4me.worklist.WorkFieldFillEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import io.github.vlsergey.recommend4me.worklist.fieldType
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT THE EXPECTATIONS OF THE WORKS ARE PLANNED BY ([WorkPredictions]): the documents of the list written anew of what
 * they read, and every stage they read done — the fields, the vectors of the texts, the sets, the manners —: the
 * expectations of the works those got past made.
 */
@Component
class PredictionTriggers(private val predictions: WorkPredictions, private val tasks: Tasks) {

    /** The documents of works written anew, of what the expectations are made of changed: their expectations made. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (WorkStage.WORK_PREDICTING in event.stages) predictions.plan(event.type, "items")
    }

    /** The fields the expectations wait for done: the expectations of the works they got past made. */
    @EventListener
    fun fieldsFilled(event: WorkFieldFillEvent) {
        if (event.queueEmpty) predictions.plan(tasks.fieldType(), "fields")
    }

    /** The manners the expectations wait for done: the expectations of the works they got past made. */
    @EventListener fun mannersFilled(event: WorkMannerFillEvent) = predictions.plan(event.type, "manner")
}
