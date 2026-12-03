package io.github.vlsergey.recommend4me.duplicate

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * THE PLAN OF A SEARCH LOSES NO PAIR KEPT: of every model of random weights, every pair of every two sites any model
 * gives the least chance kept or more has a feature the plan takes as it is, or titles at least as alike as the plan
 * asks of the others — and the plan asks it of some, or it plans nothing.
 */
class SearchPlanTest {

    /** A model of random weights, its calibration ordering the scores. */
    private fun model(random: Random, search: PairSearch): Logistic {
        fun w() = random.nextGaussian() * 2
        val weights = HashMap<String, Double>()
        // As a model of the answers is: far below nought of itself, a pair kept by layers alike
        weights[Logistic.CONSTANT] = -12.0 + w()
        listOf(
                Logistic.TITLE,
                Logistic.TITLE_WITHIN,
                Logistic.TITLE_HOLDING,
                Logistic.AUTHORS,
                Logistic.has(Logistic.AUTHORS),
                Logistic.AUTHORS_WITHIN,
                Logistic.AUTHORS_HOLDING,
                Logistic.DESCRIPTION,
                Logistic.has(Logistic.DESCRIPTION),
                Logistic.SIZE,
                Logistic.has(Logistic.SIZE),
                Logistic.SAME_AUTHOR,
            )
            .forEach { weights[it] = w() }
        search.families.forEach {
            weights[Logistic.facet(it)] = w()
            weights[Logistic.has(Logistic.facet(it))] = w()
        }
        for (a in search.sites) for (b in search.sites) weights[Logistic.sites(a.source, b.source)] = w()
        return Logistic(weights, Calibration(w(), 0.5 + random.nextDouble()))
    }

    @Test
    fun `every pair a model keeps has a feature taken or titles as alike as the plan asks`() {
        assertTrue(plansAsked(RandomSearches.AUTHORS).first > 0, "no plan asked anything of the titles")
    }

    /**
     * Of authors of a work or two each, the pairs of one author few: the author taken as it is — its pairs read of the
     * works that have one —, and still no pair a model keeps lost.
     */
    @Test
    fun `an author of few pairs is taken as it is, and no pair a model keeps is lost`() {
        val (asked, taken) = plansAsked(RARE_AUTHORS)
        assertTrue(asked > 0, "no plan asked anything of the titles")
        assertTrue(taken > 0, "no plan took one author as it is")
    }

    /**
     * Of twenty searches of works of [authors] at random, every plan checked to lose no pair kept: how many plans asked
     * something of the titles, and how many took one author as it is.
     */
    private fun plansAsked(authors: Int): Pair<Int, Int> {
        var asked = 0
        var taken = 0
        for (seed in 1..20) {
            val random = Random(seed.toLong())
            val raw = RandomSearches.search(random, authors)
            val search = PairSearch(raw.sites, raw.families, raw.familyOf, raw.sizes, raw.answered, least = 0.2)
            val models = List(2) { model(random, search) }
            val plans = assertNotNull(SearchPlan.of(search, models))
            taken += plans.count { plan -> plan.taken.any { it.family < 0 } }
            plans
                .filter { it.title != null }
                .forEach { plan ->
                    asked++
                    assertKept(search, models, plan, seed)
                }
        }
        return asked to taken
    }

    /** Every pair of the [plan]'s two sites any of the [models] keeps has a feature taken or titles alike enough. */
    private fun assertKept(search: PairSearch, models: List<Logistic>, plan: SitesPlan, seed: Int) {
        val title = plan.title!!
        for (i in 0 until search.sites[plan.a].count) for (j in 0 until search.sites[plan.b].count) {
            val layers = search.layers(plan.a, i, plan.b, j)
            val kept = (plan.a != plan.b || i != j) && models.any { it.chance(layers) >= search.least }
            val taken =
                plan.taken.any { t ->
                    if (t.family < 0) layers.sameAuthor else (layers.facets[search.families[t.family]] ?: 0f) > 0f
                }
            assertTrue(
                !kept || taken || layers.title >= title - TITLE_DIGITS,
                "seed $seed, ${plan.a}×${plan.b}, $i–$j: kept, of no feature taken and titles ${layers.title} " +
                    "below $title",
            )
        }
    }

    @Test
    fun `a model before any answer, or no least chance, plans nothing`() {
        val raw = RandomSearches.search(Random(1))
        assertNull(SearchPlan.of(raw, RandomSearches.models()))
        assertNull(SearchPlan.of(raw, listOf(model(Random(2), raw))))
    }

    private companion object {
        /** The titles' cosine of the halves the works hold: within its last digits. */
        const val TITLE_DIGITS = 2e-3f

        /** The authors of works of a site at random of a search whose pairs of one author are few. */
        const val RARE_AUTHORS = 10_000
    }
}
