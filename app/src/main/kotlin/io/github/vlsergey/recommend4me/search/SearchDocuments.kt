package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.language.TextLanguage
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.text.TextForm
import org.springframework.stereotype.Component

/** The words published by a site. Indexing, snippets, quotes and reranking all read the same fields. */
@Component
class SearchDocuments {
    /** Only the section being replaced. An empty set of chapters drops any previous chapter text. */
    fun indexed(s: SourceStore, ids: List<Long>, section: SearchSection): List<SearchDocument> =
        when (section) {
            SearchSection.SITE -> site(s, ids)
            SearchSection.CHAPTERS -> {
                val parts = s.parts.contentsOf(ids, TextForm.NORMALIZED)
                ids.map { id ->
                    val texts = parts[id].orEmpty()
                    // A stemmer for the chapters alone, independent of answers, site metadata and the list.
                    val language = TextLanguage.of(texts.asSequence().map { it.third }, allowShort = true)
                    val fields = texts.mapIndexed { n, (partId, title, text) ->
                        chapter(s.schema, partId, title, n, text, language)
                    }
                    SearchDocument(ItemKey(s.id, id), fields, language, section)
                }
            }
        }

    /** A card reads only the chapters it shows. The others are named so a match can be fetched on demand. */
    fun shown(
        type: TypeStore,
        keys: Collection<ItemKey>,
        chapters: Map<ItemKey, Set<String>>,
    ): Map<ItemKey, SearchDocument> =
        keys
            .groupBy { it.source }
            .flatMap { (source, list) ->
                val s = type.source(source) ?: return@flatMap emptyList()
                val ids = list.map { it.id }
                val titles = s.parts.titlesOf(ids)
                site(s, ids).map { doc ->
                    val id = doc.key.id
                    val named = titles[id].orEmpty()
                    val wanted = chapters[doc.key].orEmpty()
                    val texts = s.parts.textsOf(id, named.map { it.first }.filter { it in wanted }, TextForm.NORMALIZED)
                    val fields = named.mapIndexed { n, (partId, title) ->
                        chapter(s.schema, partId, title, n, texts[partId], null)
                    }
                    SearchDocument(doc.key, doc.fields + fields, doc.language)
                }
            }
            .associateBy { it.key }

    /** All the words of one work, for exact quotes of names in its own texts. */
    fun whole(s: SourceStore, id: Long, language: String?): SearchDocument? {
        val ids = listOf(id)
        val doc = site(s, ids).singleOrNull() ?: return null
        val parts = s.parts.contentsOf(ids, TextForm.NORMALIZED)[id].orEmpty()
        val chapters = parts.mapIndexed { n, (partId, title, text) ->
            chapter(s.schema, partId, title, n, text, language)
        }
        return SearchDocument(doc.key, doc.fields + chapters, doc.language)
    }

    /** Resolve the site's keys exclusively in the site's own vocabulary. */
    private fun site(s: SourceStore, ids: List<Long>): List<SearchDocument> {
        val facets = s.items.facetsOf(ids)
        val texts = s.items.textsOf(ids, null, TextForm.NORMALIZED)
        val wanted =
            s.source.schema.facets.associate { def ->
                def.key to facets.values.flatMapTo(LinkedHashSet()) { it[def.key].orEmpty() }
            }
        val names = s.items.facetNames(wanted.filterValues { it.isNotEmpty() })
        return s.items.heads(ids).map { (id, head) ->
            val own = facets[id].orEmpty()
            val language = descriptionLanguage(s.schema, own)
            val fields = ArrayList<SearchField>()
            fields += SearchField(TITLE, TITLE, 1.0f, listOf(head.title), naming = true)
            s.source.schema.facets.forEach { def ->
                val keys = own[def.key].orEmpty().distinct()
                if (keys.isNotEmpty())
                    fields +=
                        SearchField(
                            FACET + def.key,
                            def.key,
                            def.searchWeight,
                            keys.map { names[def.key]?.get(it) ?: it },
                            list = true,
                            naming = def.names,
                            counted = true,
                        )
            }
            s.schema.texts.forEach { def ->
                texts[id]?.get(def.key)?.let {
                    fields +=
                        SearchField(def.key, def.key, def.searchWeight, listOf(it), counted = true, language = language)
                }
            }
            SearchDocument(ItemKey(s.id, id), fields, language)
        }
    }

    private fun chapter(
        schema: SourceSchema,
        partId: String,
        title: String?,
        n: Int,
        text: String?,
        language: String?,
    ) =
        SearchField(
            PART + partId,
            title?.takeIf { it.isNotBlank() } ?: "part ${n + 1}",
            schema.texts.minOfOrNull { it.searchWeight } ?: 0f,
            listOfNotNull(text),
            group = SearchField.CHAPTERS,
            counted = true,
            language = language,
            read = text != null,
        )

    companion object {
        /** The field of the title. */
        const val TITLE = "title"

        /** The fields of the facets: "facet.<facet key>". */
        const val FACET = "facet."

        /** The fields of the chapters: "part:<part id>", searched as one field of the index, [SearchField.CHAPTERS]. */
        const val PART = "part:"

        /**
         * The language a work's description is written in: its own facet of it ([StandardLanguages.DESCRIPTION]); else,
         * of a work of one language — a book — that one; else none known.
         */
        fun descriptionLanguage(schema: SourceSchema, facets: Map<String, List<String>>): String? =
            languageField(schema)?.let { facets[it]?.firstOrNull() }

        /**
         * The field of the language a work's description — and every text of it — is written in, as
         * [descriptionLanguage] reads it: its own facet of it; else, of a work of one language, that one; else none.
         */
        fun languageField(schema: SourceSchema): String? =
            schema.facet(StandardLanguages.DESCRIPTION_KEY)?.key
                ?: schema.facet(StandardLanguages.KEY)?.takeIf { it.single }?.key
    }
}
