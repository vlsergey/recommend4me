package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.Works
import org.springframework.stereotype.Component

/**
 * THE VECTORS THE DOCUMENTS OF THE LIST HOLD BROUGHT IN STEP WITH THOSE THE SOURCES KEEP ([ListTexts]), as the stage of
 * the vectors goes over its works ([io.github.vlsergey.recommend4me.textvector.TextVectors]): of every work of its turn
 * whose document holds other vectors of its texts than its source keeps — made by the turn, or as the user opened the
 * work — the document written anew with them, everything else of it as written: its stages and the dates of what they
 * made. Told by the dates alone (owner, 2026-12-07: "compare the dates the data changed with the dates the vector
 * changed"): the date the source's vectors of an item last changed ([RowVectors.at]) against the one its document was
 * written with — the vectors themselves read of the index, a seek of the hard disk a vector, took two thirds of a turn
 * of 50 s. A document of a change the index has not written yet — of its item or of its work — is left to that writing,
 * which reads the vectors with the rest: written here, the change would come into the index past the stages that take
 * the works by it ([StageSweeps.written]). Nothing planned, nothing told: the stage dates the vectors it made as the
 * other stages date what they make ([StageSweeps.made]).
 */
@Component
class ListVectors(private val works: Works, private val indexes: ListIndexes, private val plugins: Plugins) {

    /** The documents of the items [keys] of the [type] holding other vectors than kept written anew: how many. */
    fun bring(type: TypeStore, keys: Collection<ItemKey>): Int {
        val encoder = plugins.textEncoder()?.id ?: return 0
        val index = indexes.of(type.id)
        // Which items are one work, of these items' works alone
        val clusters = lazy { works.ofKeys(type, keys) }
        return keys.groupBy({ it.source }, { it.id }).entries.sumOf { (sourceId, ids) ->
            type.source(sourceId)?.let { bring(it, ids, encoder, index, clusters) } ?: 0
        }
    }

    private fun bring(
        s: SourceStore,
        ids: List<Long>,
        encoder: String,
        index: ListIndex,
        clusters: Lazy<WorkClusters>,
    ): Int {
        val kept = s.textVectors.changedOf(ids)
        val held = index.written { ListKeptRows.vectorsAt(it, s.id, ids) }
        val other = ids.filter { id -> kept[id] != held[id] }
        if (other.isEmpty()) return 0
        val (predicted, written) =
            index.written { ListPredictions.of(it, s.id, other) to ListKeptRows.of(it, s.id, other) }
        val rows =
            ListRows.read(
                    s,
                    other,
                    clusters.value,
                    index.written { ListModelValues.of(it, s.id, other) },
                    predicted,
                    encoder,
                )
                .mapNotNull { r -> written[r.key.id]?.takeIf { !r.datedOtherThan(it) }?.let { r.over(it) } }
        index.replace(rows)
        return rows.size
    }
}
