package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.encoder.TextKind
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

private val log = LoggerFactory.getLogger(SearchLearning::class.java)

/**
 * A line the user judged snippets of, as searched now: what was found, with every work's features, and of the works
 * found the user's word on the snippet each is shown with now ([SearchSnippet.judgedShown]) — a work shown with another
 * than the one judged is not judged.
 */
class SearchedLine(private val found: SearchResult, private val judged: Map<ItemKey, SearchFit>) {
    /** The works judged that were found, with their features: what the order is learnt of. */
    fun judgedLine(): JudgedLine =
        JudgedLine(
            found.line,
            found.keys.mapNotNull { key -> judged[key]?.let { found.features[key].orEmpty() to it } },
        )
}

/** The judgments of the lines: of every line judged, by its work, the word on every snippet judged for it. */
typealias LinesJudged = Map<String, Map<ItemKey, Map<SearchSnippet, SearchFit>>>

/**
 * WHAT A SEARCH LEARNS OF THE USER'S JUDGMENTS LEARNT ANEW whenever the user judges a snippet shown
 * ([SearchJudgmentEvent]) — shortly after the judgments go quiet —, as the user asks ([asked]), in the queue of the
 * computations: the correction of the closeness by meaning ([QueryShift]) of the lines' vectors and the snippets
 * judged; then every line judged searched again with it and the reranker, and the weights of the features of its works
 * ([SearchWeights]) learnt of the works shown with a snippet judged; then how well it finds what the user judged, every
 * line by what is learnt of the others ([SearchQuality]) — as every other model is fitted, its quality told (owner,
 * 2026-11-29). All kept ([SearchFitRepository]); a search reads them, it never waits for them, and the window of the
 * search's quality and the page of the models read what was kept.
 */
@Component
class SearchLearning(
    private val stores: Stores,
    private val search: Search,
    private val tasks: Tasks,
    private val plugins: Plugins,
    private val textVectors: TextVectors,
    private val quality: SearchQuality,
    private val json: JsonMapper,
    /** The user's languages: the lines judged are searched again as the first. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
) {
    @EventListener fun judged(event: SearchJudgmentEvent) = plan(event.type, "searchJudged")

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WholeKind.FIT_SEARCH_WEIGHTS) { left, reason ->
            left.work.type?.let { plan(it, reason) }
        }
    }

    /** The search of the [type] learnt again as the user asked, ahead of the background. */
    fun asked(type: String) = plan(type, "asked", TaskPriority.ASKED, quiet = false)

    /** Whether the search of the [type] is being learnt or is to be. */
    fun learning(type: String): Boolean = tasks.due(work(type))

    private fun work(type: String) = Task(WholeKind.FIT_SEARCH_WEIGHTS, type = type)

    /** The weights of the [type] learnt shortly after the last of a quick series of judgments. */
    private fun plan(type: String, reason: String, priority: TaskPriority? = null, quiet: Boolean = true) =
        tasks.plan(work(type), Instant.now().plusMillis(if (quiet) QUIET_MS else 0), reason, priority = priority) {
            reads ->
            stores.type(type)?.let { learnt(reads, it) }
        }

    /**
     * The correction of the closeness by meaning and the weights of the order of the [type] learnt of every line judged
     * — read whole by what [reads] — and kept, and the search's quality measured of them and kept; none kept of lines
     * with no pair.
     */
    private fun learnt(reads: WholeReads, type: TypeStore) {
        val started = System.currentTimeMillis()
        val judgments = type.searchJudgments.all(reads).toSortedMap()
        val encoder = plugins.textEncoder()
        val meaning = snippetLines(judgments)
        val shift = QueryShift.fit(meaning.values.toList())
        val now = Instant.now()
        encoder?.let { type.searchShift.keep(shift, it.id, now) }
        val lines = lines(type, judgments, shift).map { it.judgedLine() }
        val weights = SearchWeights.fit(lines)
        type.searchWeights.keep(weights, now)
        val learnt = System.currentTimeMillis()
        val measured =
            quality.measure(type, judgments, meaning, lines.associateBy { it.line }, weights, now, shift != null)
        type.searchFit.keep(
            SearchFitKept(
                now,
                System.currentTimeMillis() - started,
                lines.size,
                measured.learnt.meanNdcg,
                measured.reranked.meanNdcg,
                json.writeValueAsString(measured),
            )
        )
        log.info(
            "{}: the search learnt of {} lines, {} works shown judged, in {} ms, measured in {} ms: the closeness by " +
                "meaning {}; order {}",
            type.id,
            lines.size,
            lines.sumOf { it.works.size },
            learnt - started,
            System.currentTimeMillis() - learnt,
            shift?.let { "corrected, |a| %.3f, |b| %.3f".format(length(it.a), length(it.b)) } ?: "as the encoder's",
            weights?.features?.entries?.joinToString { (name, f) -> "$name %.3f".format(f.weight) } ?: "as found",
        )
    }

    /**
     * Every line of the [type] the user judged snippets of ([judgments]), searched now as the first of the user's
     * languages with the closeness by meaning corrected by [shift], if any, and the reranker, in the order of what it
     * said — not of the weights learnt: what they are learnt of.
     */
    private fun lines(type: TypeStore, judgments: LinesJudged, shift: QueryShift?): List<SearchedLine> =
        judgments.mapNotNull { (query, judged) ->
            search.search(type.id, query, languages.first(), with = SearchLearnt(shift, null))?.let { found ->
                SearchedLine(found, search.judgedShown(type.id, found, judged))
            }
        }

    /**
     * Every line of the [judgments], by the line: its vector, and of every snippet judged its vector, of unit length —
     * what the correction of the closeness by meaning is learnt of. The snippets encoded as passages, every one of
     * every line in one go; none without a text encoder.
     */
    private fun snippetLines(judgments: LinesJudged): Map<String, SnippetLine> {
        val encoder = plugins.textEncoder() ?: return emptyMap()
        val texts = judgments.values.flatMap { works -> works.values.flatMap { it.keys } }.map { it.text }.distinct()
        val vectors =
            if (texts.isEmpty()) emptyMap()
            else
                texts
                    .zip(encoder.encode(texts, TextKind.PASSAGE))
                    .mapNotNull { (t, v) -> v?.let { t to Vectors.unit(it) } }
                    .toMap()
        return judgments
            .mapNotNull { (query, works) ->
                textVectors.query(query)?.let { q ->
                    val snippets =
                        works.values
                            .flatMap { it.entries }
                            .mapNotNull { (s, fit) -> vectors[s.text]?.let { it to fit } }
                    query to SnippetLine(Vectors.unit(q), snippets)
                }
            }
            .toMap()
    }

    private fun length(v: FloatArray) = kotlin.math.sqrt(v.sumOf { it.toDouble() * it })

    private companion object {
        /** The quiet after the last judgment before the order is learnt again: the user judges a page in a row. */
        const val QUIET_MS = 5000L
    }
}
