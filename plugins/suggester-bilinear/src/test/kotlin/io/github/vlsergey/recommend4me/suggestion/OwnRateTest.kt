package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Matrix
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A VALUE'S OWN RATE, LEARNT APART FROM THE WEIGHTS THE VALUES SHARE ([Penalty]): of works whose texts tell nothing of
 * their tags — every text its own, which the weights of the items' features learn by heart, a strong penalty on them
 * holding out best —, a tag the user said no to six times and yes never is offered below even odds, not at the share of
 * yes among every answer (owner, 2026-12-03, of ficbook's tag "W" offered at 0.66, six of its 4371 answers).
 */
// More than a few seconds: in CI alone — the local build's tests take a minute at most together (user, 2026-11-18)
@Tag("ci")
class OwnRateTest {
    @Test
    fun `a value said no to six times and yes never is offered below even odds`() {
        val task = task()
        val portions =
            object : TaskPortions {
                override val values = task.valueSide()
                override val items = task.itemCount

                override fun forEach(action: (SuggestionTask) -> Unit) = action(task)
            }
        val suggester = BilinearSuggester()
        val fitted = assertNotNull(suggester.fit(portions))
        val scores = assertNotNull(suggester.scoring(fitted.model(task.valueSide()), task))
        val chance = scores.of(intArrayOf(ASKED))[0][NO_ONLY]
        assertTrue(chance < EVEN, "offered at $chance, chosen ${fitted.report?.chosen}")
    }

    /**
     * As the user's answers on a site's tags are: of [ITEMS] works, each given [EACH] tags of [POOL] by the site — a
     * few tags on many works, most on one or two, the likelier the fewer before it — and every one answered alike on
     * every work, yes of two in three; the tag [NO_ONLY] said no to on the works [SAID_NO] and given to none. Every
     * work's text its own, of [TEXT] numbers drawn at random.
     */
    private fun task(): SuggestionTask {
        val random = Random(SEED)
        val m = POOL + 1
        val weights = DoubleArray(POOL) { 1.0 / (it + 1) }
        val total = weights.sum()
        fun drawn(): Int {
            var left = random.nextDouble() * total
            return weights.indices.first { k ->
                left -= weights[k]
                left <= 0
            }
        }
        val tags = List(ITEMS) { generateSequence { drawn() }.distinct().take(EACH).toList() }
        val yes = tags.map { t -> t.filter { it % THIRDS != 0 }.sorted().toIntArray() }
        val no = tags.mapIndexed { i, t ->
            (t.filter { it % THIRDS == 0 } + if (i in SAID_NO) listOf(NO_ONLY) else emptyList()).sorted().toIntArray()
        }
        val texts = Matrix(ITEMS, TEXT)
        for (i in 0 until ITEMS) texts.held.put(
            FloatArray(TEXT) { random.nextGaussian().toFloat() },
            0,
            texts.row(i),
            TEXT,
        )
        val names = Matrix(m, NAME)
        for (v in 0 until m) names.held.put(FloatArray(NAME) { random.nextGaussian().toFloat() }, 0, names.row(v), NAME)
        return SuggestionTask(
            itemIds = LongArray(ITEMS) { it.toLong() },
            inputs = listOf(InputBlock.of("text:annotation", texts, BooleanArray(ITEMS) { true })),
            values = names,
            valueKeys = List(m) { "t$it" },
            assigned = yes,
            confirmed = yes,
            rejected = no,
            context = List(ITEMS) { IntArray(0) },
            contextKeys = emptyList(),
            // The application's: a value the user said nothing of is no word
            lackWeight = 0.0,
            examples = tags.map { it.sorted().toIntArray() },
        )
    }

    private companion object {
        const val ITEMS = 120
        const val POOL = 1500
        const val EACH = 25
        const val THIRDS = 3

        /** The tag said no to only, the last of the dictionary, on these works; the work asked of it. */
        const val NO_ONLY = POOL
        val SAID_NO = 0..5
        const val ASKED = 8

        /** The numbers of a work's text and of a tag's name. */
        const val TEXT = 256
        const val NAME = 16

        const val EVEN = 0.5f
        const val SEED = 20261203L
    }
}
