package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.fulltext.FullTextVectors
import io.github.vlsergey.recommend4me.fulltext.TextWindow
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import org.springframework.stereotype.Component

/**
 * What the texts searched by meaning of a type are made of beside their vectors: their full-text vector by the centre
 * [centre]; none of none learnt.
 */
class TextEncoding(val centre: FullTextCentre?) {
    companion object {
        /** What the texts searched by meaning of the [type] are made of now. */
        fun of(type: TypeStore, centres: FullTextCentres) = TextEncoding(centres.of(type))
    }
}

/**
 * THE TEXTS SEARCHED BY MEANING, what the search finds them by beside their vectors: of every text read whole — no
 * windows (owner, 2026-11-27: a description is one vector) — its full-text vector, of that vector, over the whole text
 * ([io.github.vlsergey.recommend4me.part.FullTextVectorRepository]).
 */
@Component
class SearchedTexts(private val plugins: Plugins) {

    /** Of the [texts] whose [vectors] were just kept, the full-text vectors of those searched. */
    fun keep(store: SourceStore, texts: List<TextToEncode>, vectors: List<FloatArray?>, with: TextEncoding) =
        texts.forEachIndexed { i, t ->
            val vector = vectors[i]
            if (t.meaningful && vector != null) keepMeaning(store, t, vector, with)
        }

    /** Of the [texts] whose vectors are kept, their full-text vectors, of the vectors kept: no model run. */
    fun keepMade(store: SourceStore, texts: List<TextToEncode>, with: TextEncoding) {
        val encoder = plugins.textEncoder() ?: return
        val ids = texts.map { it.itemId }.distinct()
        val kept = if (ids.isEmpty()) emptyMap() else store.textVectors.ofMany(ids, encoder.id, texts.map { it.key })
        texts.forEach { t -> kept[t.itemId]?.get(t.key)?.let { keepMeaning(store, t, it, with) } }
    }

    /** Of the text [t] searched by meaning, the full-text vector of its [vector], over the whole text. */
    private fun keepMeaning(store: SourceStore, t: TextToEncode, vector: FloatArray, with: TextEncoding) {
        val centre = with.centre ?: return
        val packed = FullTextVectors.pack(listOf(TextWindow(0, t.text.length, vector)), centre)
        store.parts.fullText.saveText(t.itemId, t.key, centre.key, packed)
    }
}
