package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.likeness.Likenesses
import io.github.vlsergey.recommend4me.likeness.TypeLikeness
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * THE SCORE OF EVERY ITEM BY THE CURRENT MODELS — of 0..10 by the model of the grades, the chance of interest by the
 * model of interest — of a work, written to every item of it; and the input of one work as the model reads it now.
 */
@Component
class Scoring(
    private val stores: Stores,
    private val reader: CatalogueReader,
    private val works: Works,
    private val likenesses: Likenesses,
    private val kept: KeptModels,
    private val indexes: ListIndexes,
    private val tasks: Tasks,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WRITE) { left, reason ->
            val typeId = left.work.type ?: return@resumes
            // A work of one work, as the writing was planned before (2026-11-30): its work a key of the one writing
            left.work.item?.let { tasks.keys.want(writing(typeId), listOf(ItemKey(left.work.source!!, it).toString())) }
            planWrite(typeId, reason)
        }
    }

    /**
     * The works of the [catalogue] — a portion of every work ([EveryWork.portions]) — scored by the [model] and the
     * model of [interest], each work's prediction written to every item of it in the index of the list where it changed
     * as the index keeps it ([ListPredictions.write]), not committed: their vectors read a chunk at a time and let go
     * after it. Answers how many items were scored, and of how many the prediction changed.
     */
    fun score(catalogue: Catalogue, model: TrainedModel, interest: TrainedInterest?): PortionScored {
        val predicted = scored(catalogue, model, interest)
        val written = ListPredictions.write(indexes.of(catalogue.type.id), catalogue.type, predicted)
        return PortionScored(predicted.size, written.size)
    }

    /** The prediction of every item of the works of the [catalogue], a chunk of them at a time side by side. */
    private fun scored(
        catalogue: Catalogue,
        model: TrainedModel,
        interest: TrainedInterest?,
    ): List<Pair<ItemKey, Predicted>> {
        val previousForCurrent =
            CatalogueReader.previousGradesOfCurrentVersions(catalogue.ratings, catalogue::versionOf)
        return catalogue.items
            .chunked(SCORE_CHUNK)
            .parallelStream()
            .flatMap { chunk ->
                val vectors = catalogue.vectorsOfMany(chunk.map { it.key })
                val inputs = chunk.map {
                    CatalogueReader.inputOf(it, vectors.getValue(it.key), previousForCurrent[it.key])
                }
                val raw = model.scores(model.layout.matrix(inputs))
                val chances = interest?.chances(inputs)
                // Of a work, every item of it: each shows the work's
                chunk.indices
                    .flatMap { i ->
                        val prediction = Predicted(model.scale.score(raw[i].toDouble()), chances?.get(i))
                        catalogue.works.members(chunk[i].key).map { it to prediction }
                    }
                    .stream()
            }
            .toList()
    }

    /**
     * The work of one item scored by the models kept, after its data changed outside a training — of a work the user
     * opens, as its page is read ([read]: its items and chances read already): the models untouched; its prediction, of
     * every item of the work — what its screen shows now —, written to the index of the list by the queue after: its
     * key kept with the one work of the writing of its type ([planWrite]), never a work of its own (owner, 2026-11-30:
     * "not a task of a particular work added to the queue" — a work a work opened, they stood in the queue by dozens).
     * A request writes no index. None of no model.
     */
    fun scoreItem(key: ItemKey, read: ReadWork? = null): Map<ItemKey, Predicted> {
        val type = stores.typeOf(key.source)
        val made = modelsOf(type)?.predictionOf(key, read) ?: return emptyMap()
        tasks.keys.want(writing(type.id), listOf(key.toString()))
        planWrite(type.id, "predicted")
        return made
    }

    /** The models kept of the [type], read once for every work scored by them; none of no model of the grades. */
    private fun modelsOf(type: TypeStore): KeptScoring? =
        kept.load(type)?.let { KeptScoring(type, it, kept.loadInterest(type), likenesses.stored(type)) }

    /** The models kept of a type and its likeness to the marks, every work scored by them. */
    private inner class KeptScoring(
        private val type: TypeStore,
        private val grades: TrainedModel,
        private val interest: TrainedInterest?,
        private val likeness: TypeLikeness,
    ) {
        /** The work of [key] scored: of every item of it, its prediction; none of a work not read. */
        fun predictionOf(key: ItemKey, read: ReadWork?): Map<ItemKey, Predicted>? {
            val input = inputOf(type, key, likeness, read) ?: return null
            val prediction = Predicted(grades.score(input), interest?.chances(listOf(input))?.single())
            val members = read?.members ?: works.ofKeys(type, listOf(key)).members(key)
            return members.associateWith { prediction }
        }
    }

    /**
     * The one work of the writing of the predictions of the [typeId] made of the works opened: their keys kept with it.
     */
    private fun writing(typeId: String) = Task(WRITE, type = typeId)

    /**
     * The predictions of the works whose keys the writing of the [typeId] keeps made again and written to the index of
     * the list, in the queue, for the [reason]: the keys taken as it begins, done once written — a work opened
     * meanwhile waits for the next turn.
     */
    private fun planWrite(typeId: String, reason: String) {
        val work = writing(typeId)
        tasks.plan(work, Instant.now(), reason) {
            val keys = tasks.keys.wanted(work)
            val type = stores.type(typeId)
            if (keys.isEmpty() || type == null) return@plan
            val models = modelsOf(type)
            val made = keys.flatMap { models?.predictionOf(ItemKey.parse(it), null)?.toList().orEmpty() }
            if (made.isNotEmpty()) {
                val index = indexes.of(typeId)
                ListPredictions.write(index, type, made)
                index.commit()
            }
            tasks.keys.done(work, keys)
        }
    }

    /** The input of the work of one item as the model reads it now; [stored]: the type's likeness to the marks. */
    fun inputOf(
        type: TypeStore,
        key: ItemKey,
        stored: TypeLikeness,
        /** The work read already: its items and their chances, not read again. */
        read: ReadWork? = null,
    ): ItemInput? {
        val item = reader.work(type, key, read) ?: return null
        val ratings =
            type.source(key.source)!!.ratings.ofItem(key.id).map {
                TypedRating(item.key, it.version, it.grade, it.ratedAt)
            }
        val previous = CatalogueReader.previousGradesOfCurrentVersions(ratings) { item.version }[item.key]
        val members = read?.members ?: works.ofKeys(type, listOf(key)).members(key)
        val likeness = members.map { likenesses.of(type, it, stored) }.filter { it.isNotEmpty() }
        return CatalogueReader.inputOf(
            item,
            reader.vectors(type, key, members) + WorkFeatures.vectors(likeness),
            previous,
        )
    }

    private companion object {
        const val SCORE_CHUNK = 1024

        /** The task of the queue writing the prediction of a work the user opened. */
        val WRITE = KeyedKind.WRITE_WORK_VALUES
    }
}

/** Of a portion scored ([Scoring.score]): how many items, of how many the prediction changed. */
class PortionScored(val items: Int, val changed: Int)
