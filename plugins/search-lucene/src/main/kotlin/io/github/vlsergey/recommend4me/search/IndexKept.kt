package io.github.vlsergey.recommend4me.search

import org.apache.lucene.document.Document
import org.apache.lucene.index.Term
import org.apache.lucene.search.DocIdSetIterator
import org.apache.lucene.search.IndexSearcher

/**
 * WHAT THE INDEX KEEPS OF THE ITEMS' DOCUMENTS, read by their ids: when a document was written ([LuceneIndex.WRITTEN])
 * and the languages its texts were stemmed as ([LuceneIndex.LANGUAGES]) — of the items' documents alone, a passage
 * keeps neither.
 */
internal object IndexKept {

    /** A change of either section invalidates the saved ranking. */
    fun written(searcher: IndexSearcher, ids: List<String>): Map<String, Long> {
        val out = HashMap<String, Long>()
        kept(searcher, ids, setOf(LuceneIndex.WRITTEN)) { id, doc ->
            doc.getField(LuceneIndex.WRITTEN)?.numericValue()?.toLong()?.let { out.merge(id, it, ::maxOf) }
        }
        return out
    }

    /** A snippet must use the same stemmer as its own section, even if the site describes a translation. */
    fun languages(searcher: IndexSearcher, ids: List<String>): Map<String, Map<String, String>> {
        val out = HashMap<String, MutableMap<String, String>>()
        kept(searcher, ids, setOf(LuceneIndex.KIND, LuceneIndex.LANGUAGES)) { id, doc ->
            val language = doc.get(LuceneIndex.LANGUAGES)?.split(',')?.singleOrNull()
            if (!language.isNullOrEmpty()) out.getOrPut(id) { HashMap() }[doc.get(LuceneIndex.KIND)] = language
        }
        return out
    }

    private fun kept(
        searcher: IndexSearcher,
        ids: List<String>,
        fields: Set<String>,
        read: (String, Document) -> Unit,
    ) {
        for (leaf in searcher.indexReader.leaves()) {
            val r = leaf.reader()
            val live = r.liveDocs
            val stored = r.storedFields()
            ids.forEach { id ->
                val docs = r.postings(Term(LuceneIndex.ID, id)) ?: return@forEach
                var doc = docs.nextDoc()
                while (doc != DocIdSetIterator.NO_MORE_DOCS) {
                    if (live == null || live.get(doc)) read(id, stored.document(doc, fields))
                    doc = docs.nextDoc()
                }
            }
        }
    }
}
