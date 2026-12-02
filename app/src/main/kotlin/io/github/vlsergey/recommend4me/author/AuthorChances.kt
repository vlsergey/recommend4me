package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.duplicate.Letters
import io.github.vlsergey.recommend4me.duplicate.PairFeatures
import io.github.vlsergey.recommend4me.duplicate.PairLearning
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.duplicate.ScoredPairs
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.manner.MannerPairs
import io.github.vlsergey.recommend4me.manner.SideManner
import io.github.vlsergey.recommend4me.manner.TextPairs
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.TypeStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(AuthorChances::class.java)

/**
 * THE CHANCE TWO AUTHORS ARE ONE PERSON, by a model of pairs (owner, 2026-11-30: as the works' duplicates are, by the
 * same models, the authors giving their own features — [AuthorPairs]): the model the type's authors' pairs are compared
 * by — a scorer, as the grades and interest are learnt by ([PairModels.authorScorer], [ScoredPairs]) — fitted on the
 * user's words ([read]) and every pair of the search scored by it; of too few words for its folds, how alike the two
 * are as a whole ([io.github.vlsergey.recommend4me.duplicate.PairFeatures.alike]).
 */
@Component
class AuthorChances(private val models: PairModels) {
    private companion object {
        /** The pairs whose authors' tops are read at once: a bound on the queries, not a meaning. */
        const val PORTION = 5000
    }

    /**
     * The chances of the [pairs] of the type's authors — of the works of the [library], the pairs of their works
     * counted in [tallies] —, the model fitted on them and on the [merged]. None of no plugin of pairs.
     */
    internal fun of(
        type: TypeStore,
        library: AuthorLibrary,
        pairs: List<AuthorCandidate>,
        tallies: Map<Pair<Long, Long>, Tally>,
        merged: MergedSides,
    ): AuthorModelFit? {
        val scorer = models.authorScorer(type.id) ?: return null
        val started = System.currentTimeMillis()
        val read = read(type, library, pairs, tallies, merged)
        val learning = read.learning
        val told = ScoredPairs.fit(scorer, learning)
        val chances = told?.chances(learning.layout, read.features)?.toList() ?: read.features.map { it.alike }
        return AuthorModelFit(
            scorer.id,
            chances,
            told,
            learning.said.count { it == true },
            learning.said.count { it == false },
            System.currentTimeMillis() - started,
            read.manners,
        )
    }

    /**
     * The features of the [pairs] in their order, and what the model of the authors' pairs learns of: the authors the
     * user merged one person, between what each merge brought and the rest ([merged]); the pairs told apart not; the
     * pairs only offered not answered; those said partly one left out — a part of one is neither one nor two.
     */
    internal fun read(
        type: TypeStore,
        library: AuthorLibrary,
        pairs: List<AuthorCandidate>,
        tallies: Map<Pair<Long, Long>, Tally>,
        merged: MergedSides,
    ): AuthorPairsRead {
        // The manners by the tops of the languages as they are now: the model is fitted and scores in this one search
        val sides = Sides(type, library, LanguageSnapshot.current(type))
        val ids = type.sources.map { it.id }
        val laid = AuthorPairs(ids.flatMap { a -> ids.map { b -> AuthorPairs.sites(a, b) } }.toSet())
        // The letters of the names of every pair of authors compared: of a library of many authors, minutes
        val progress = LoggedProgress(log, "${type.id}: the pairs of authors compared", pairs.size.toLong())
        val features = ArrayList<PairFeatures>(pairs.size)
        val manners = ArrayList<Double?>(pairs.size)
        val texts = ArrayList<FloatArray>(pairs.size)
        pairs.chunked(PORTION).forEach { portion ->
            // The tops of the authors of a portion read at once, by their ids
            sides.topsOf(portion.flatMap { listOf(it.first, it.second) })
            portion.forEach {
                val (a, b) = sides.of(it.first) to sides.of(it.second)
                features += laid.features(a, b, tallies[it.pair])
                manners += MannerPairs.divergence(a.manner, b.manner)
                texts += TextPairs.features(a.manner?.text, b.manner?.text)
                progress.advance()
            }
        }
        progress.endedIfLong()
        val mergedPairs = merged.pairs()
        val sameSides = mergedPairs.map { sides.of(it.brought, it.author) to sides.of(it.rest, it.author) }
        val same = mergedPairs.zip(sameSides) { m, (a, b) -> laid.features(a, b, m.tally) }
        val learnt = pairs.indices.filter { pairs[it].partly != true }
        return AuthorPairsRead(
            features,
            PairLearning(
                laid.layout,
                learnt.map { features[it] } + same,
                learnt.map { if (pairs[it].partly == false) false else null } + same.map { true },
            ),
            manners,
            learnt.map { texts[it] } + sameSides.map { (a, b) -> TextPairs.features(a.manner?.text, b.manner?.text) },
        )
    }

    /**
     * The sides of the pairs as the model reads them, of the [library]'s works: of the authors of the sites their
     * works, the trigrams of their names and of the names in Latin letters, read once of every source. A side made once
     * an operation, of an author or of the part of one a merge brought.
     */
    private class Sides(
        private val type: TypeStore,
        private val library: AuthorLibrary,
        private val snapshot: LanguageSnapshot,
    ) {
        private val worksOf = HashMap<SiteAuthorRef, MutableList<ItemKey>>()
        private val accountsOf = HashMap<Long, MutableSet<SiteAuthorRef>>()
        private val names = HashMap<SiteAuthorRef, String>()
        private val made = HashMap<Long, AuthorSideFeatures>()

        /** Of the normalized authors read, the manner of the top kept on each; none of one of no top. */
        private val manners = HashMap<Long, SideManner?>()

        init {
            library.writersOf.forEach { (work, writers) ->
                writers.forEach { (key, id) ->
                    val account = SiteAuthorRef(work.source, key)
                    worksOf.getOrPut(account) { ArrayList() } += work
                    accountsOf.getOrPut(id) { HashSet() } += account
                }
            }
            type.sources.forEach { s ->
                val facet = authorFacetOf(s) ?: return@forEach
                val keys = worksOf.keys.filter { it.source == s.id }.map { it.author }
                s.names(facet, keys).forEach { (key, name) -> names[SiteAuthorRef(s.id, key)] = name }
            }
        }

        /** The tops kept on the normalized authors [ids] not read yet, read by their ids: their manners. */
        fun topsOf(ids: Collection<Long>) {
            val asked = ids.filter { it !in manners }.distinct()
            val tops = type.groupTops.of(MannerGroup.AUTHOR, asked)
            asked.forEach { manners[it] = tops[it]?.let { top -> MannerPairs.side(snapshot, top) } }
        }

        /** The side of the normalized author [id]: all their accounts, the manner of the top kept on them. */
        fun of(id: Long): AuthorSideFeatures =
            made.getOrPut(id) {
                topsOf(listOf(id))
                of(accountsOf[id].orEmpty(), id, manners[id])
            }

        /**
         * The side of the [accounts] of the author [self] — the part of one a merge brought, or the rest —: its manner
         * the sum of its works' tops.
         */
        fun of(accounts: Set<SiteAuthorRef>, self: Long): AuthorSideFeatures {
            val works = accounts.flatMapTo(HashSet()) { worksOf[it].orEmpty() }
            return of(accounts, self, MannerPairs.sideOfWorks(type, snapshot, works))
        }

        /** The side of the [accounts] of the author [self] of the [manner]: its coauthors the others of its works. */
        private fun of(accounts: Set<SiteAuthorRef>, self: Long, manner: SideManner?): AuthorSideFeatures {
            val works = accounts.flatMapTo(HashSet()) { worksOf[it].orEmpty() }
            val site = works.groupingBy { it.source }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            val named = accounts.mapNotNull { names[it] }
            return AuthorSideFeatures(
                named.mapNotNull(Letters::trigrams),
                named.mapNotNull { Letters.trigrams(Latin.of(it)) },
                works,
                accounts.mapTo(HashSet()) { it.source },
                site,
                works.flatMapTo(HashSet()) { library.authorsOf[it].orEmpty() } - self,
                manner,
            )
        }
    }
}

/**
 * The features of the pairs of a search in their order, what the model of the authors' pairs learns of, and how far the
 * manners of the two of every pair are apart ([manners], in their order).
 */
internal class AuthorPairsRead(
    val features: List<PairFeatures>,
    val learning: PairLearning,
    val manners: List<Double?>,
    /**
     * Of every pair the model learns of, in the order of [learning], what the texts of its two are made of
     * ([TextPairs]): what the comparison of the scorers measures them with (owner, 2026-12-02: an experiment).
     */
    val texts: List<FloatArray>,
)

/**
 * The model of the authors' pairs fitted by a search: the scorer's id ([model]), the chances of the pairs in their
 * order, the scorer's model ([told]: none of too few words for its folds), the pairs answered one person ([same]) and
 * not ([different]), and how long it took ([millis]).
 */
internal class AuthorModelFit(
    val model: String,
    val chances: List<Double>,
    val told: ScoredPairs?,
    val same: Int,
    val different: Int,
    val millis: Long,
    /** How far the manners of the two of every pair are apart, in their order. */
    val manners: List<Double?>,
) {
    val learnt: Boolean
        get() = told != null
}
