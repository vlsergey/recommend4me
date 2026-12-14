package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.likeness.Likenesses
import io.github.vlsergey.recommend4me.likeness.TypeLikeness
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import org.springframework.stereotype.Component

/**
 * THE SCORE OF EVERY ITEM BY THE CURRENT MODELS — of 0..10 by the model of the grades, the interest of 0..1 by the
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
) {
    /**
     * The works of the [catalogue] — a portion of every work ([EveryWork.portions]) — scored by the [model] and the
     * model of [interest], each work's prediction written to every item of it in the index of the list where it changed
     * as the index keeps it ([ListPredictions.write]), not committed: their vectors read a chunk at a time and let go
     * after it. Answers how many items were scored, and of how many the prediction changed.
     */
    fun score(catalogue: Catalogue, model: TrainedModel, interest: TrainedInterest?): PortionScored {
        val predicted = scored(catalogue, model, interest)
        val written =
            ListPredictions.write(indexes.of(catalogue.type.id), catalogue.type, predicted, interest?.meta?.neutral())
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
                val interests = interest?.interests(inputs)
                // Of a work, every item of it: each shows the work's
                chunk.indices
                    .flatMap { i ->
                        val prediction = Predicted(model.scale.score(raw[i].toDouble()), interests?.get(i))
                        catalogue.works.members(chunk[i].key).map { it to prediction }
                    }
                    .stream()
            }
            .toList()
    }

    /**
     * The work of one item scored by the models kept — of the card of a work the user opens, as its page is read
     * ([read]: its items and chances read already): the models untouched; its prediction and chance of interest, of
     * every item of the work, what its card shows now. NOTHING WRITTEN (owner, 2026-11-30: the card of a work is
     * prepared "without a write to the database at all — let the standard work of scoring write it"): the prediction of
     * the list is the stage's of the works ([io.github.vlsergey.recommend4me.worklist.WorkStage.WORK_PREDICTING]),
     * which scores a work again as any datum of it changes. None of no model.
     */
    fun scoreItem(key: ItemKey, read: ReadWork?): Map<ItemKey, Predicted> {
        val type = stores.typeOf(key.source)
        val model = kept.load(type)
        val input =
            model?.let { inputOf(type, key, likenesses.stored(type), it.meta.languages(), read) } ?: return emptyMap()
        val prediction = Predicted(model.score(input), kept.loadInterest(type)?.interests(listOf(input))?.single())
        val members = read?.members ?: works.ofKeys(type, listOf(key)).members(key)
        return members.associateWith { prediction }
    }

    /** The input of the work of one item as the model reads it now; [stored]: the type's likeness to the marks. */
    fun inputOf(
        type: TypeStore,
        key: ItemKey,
        stored: TypeLikeness,
        /** The tops of the languages the manners are read by: of the model that reads the input. */
        languages: LanguageSnapshot,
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
            reader.vectors(type, key, languages, members) + WorkFeatures.vectors(likeness),
            previous,
        )
    }

    private companion object {
        const val SCORE_CHUNK = 1024
    }
}

/** Of a portion scored ([Scoring.score]): how many items, of how many the prediction changed. */
class PortionScored(val items: Int, val changed: Int)
