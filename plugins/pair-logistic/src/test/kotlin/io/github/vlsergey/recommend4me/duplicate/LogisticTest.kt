package io.github.vlsergey.recommend4me.duplicate

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the logistic model of pairs learns of the user's answers, and how a search scores a pair by it. */
class LogisticTest {

    /** A pair of the cosine of the titles' trigrams [title] and of the descriptions' [description]. */
    private fun pair(
        title: Float,
        description: Float?,
        size: Float? = null,
        facets: Map<String, Float> = emptyMap(),
        sameAuthor: Boolean = false,
        site: String = SITE,
        otherSite: String = OTHER_SITE,
    ) =
        PairLayers(
            title,
            size,
            facets,
            sameAuthor,
            site,
            otherSite,
            letters = description?.let { mapOf(LetteredText.DESCRIPTION to it) }.orEmpty(),
        )

    /** The layers a search compares the other way of a pair of the cosine of the descriptions' trigrams [d]. */
    private fun described(d: Float) =
        OtherLayers().also {
            it.letters[LetteredText.DESCRIPTION.ordinal] = d
            it.lettered[LetteredText.DESCRIPTION.ordinal] = true
        }

    private fun FittedPairModel.chance(title: Float, description: Float?, facets: Map<String, Float> = emptyMap()) =
        chance(pair(title, description, facets = facets))

    /** The model of [yes] said of the kind, [no] said not, [rest] not answered. */
    private fun fitted(yes: List<PairLayers>, rest: List<PairLayers>, no: List<PairLayers> = emptyList()): Logistic =
        Logistic.fit(yes + no + rest, yes.map { true } + no.map { false } + rest.map { null })!!

    @Test
    fun `one author by the dictionary lifts a pair`() {
        val one = (0 until 30).map { pair(0.6f, null, sameAuthor = true) }
        val two = (0 until 30).map { pair(0.6f, null) }
        val model = Logistic.fit(one + two, one.map { true } + two.map { null })!!
        assertTrue(model.chance(pair(0.6f, null, sameAuthor = true)) > model.chance(pair(0.6f, null)))
    }

    @Test
    fun `without an answer that a pair is of the kind the mean of the layers stands for the chance`() {
        val pairs = listOf(pair(0.9f, 0.5f), pair(0.4f, null, facets = mapOf("tags" to 0.1f, "status" to 0.3f)))
        assertNull(Logistic.fit(pairs, listOf(null, false)))
        val prior = LogisticPairModel().prior()
        assertEquals(0.7, prior.chance(pairs[0]), 1e-6)
        // The facets' mean one layer of them
        assertEquals(0.3, prior.chance(pairs[1]), 1e-6)
    }

    @Test
    fun `the answers teach which layer tells a pair is of the kind`() {
        // The pairs said of the kind have alike descriptions, whatever their titles; the many others not
        val yes = (0 until 20).map { pair(0.3f + (it % 5) * 0.1f, 0.95f) }
        val rest = (100 until 2100).map { pair(0.3f + (it % 5) * 0.1f, 0.2f + (it % 7) * 0.05f) }
        val model = fitted(yes, rest)
        assertTrue(model.chance(0.4f, 0.95f) > model.chance(0.9f, 0.3f))
        val w = model.weights!!
        assertTrue(
            w.getValue(Logistic.letters(LetteredText.DESCRIPTION)) > w.getValue(Logistic.TITLE),
            "the description weighs more than the title: $w",
        )
    }

    @Test
    fun `every facet is weighed apart by the answers`() {
        // The pairs said of the kind share their characters; the status every pair shares alike
        val yes = (0 until 20).map { pair(0.5f, null, facets = mapOf("characters" to 0.9f, "status" to 1f)) }
        val rest =
            (100 until 2100).map { pair(0.5f, null, facets = mapOf("characters" to (it % 10) * 0.03f, "status" to 1f)) }
        val model = fitted(yes, rest)
        val w = model.weights!!
        assertTrue(
            w.getValue(Logistic.facet("characters")) > w.getValue(Logistic.facet("status")),
            "the characters tell more than the status: $w",
        )
    }

    @Test
    fun `the two sites of a pair are a word of a dictionary, each two weighed apart`() {
        // Of the pairs alike as much, those of two sites said one work, those of one site not
        val two = (0 until 20).map { pair(0.7f, 0.7f) }
        val one = (0 until 20).map { pair(0.7f, 0.7f, otherSite = SITE) }
        val rest =
            (100 until 1100).map {
                pair(0.3f + (it % 5) * 0.1f, 0.3f, otherSite = if (it % 2 == 0) SITE else OTHER_SITE)
            }
        val model = fitted(two, rest, one)
        assertTrue(model.chance(pair(0.7f, 0.7f)) > model.chance(pair(0.7f, 0.7f, otherSite = SITE)))
        // Whichever site is the first, the same word
        assertEquals(
            model.chance(pair(0.7f, 0.7f)),
            model.chance(pair(0.7f, 0.7f, site = OTHER_SITE, otherSite = SITE)),
            1e-12,
        )
        val w = model.weights!!
        assertTrue(w.getValue(Logistic.sites(SITE, OTHER_SITE)) > w.getValue(Logistic.sites(SITE, SITE)), "$w")
        // The search scores two sites' pairs by their weight in its constant, as the chance does
        val laid = model.laid(emptyList())
        val z =
            laid
                .between(OTHER_SITE, SITE)
                .score(Lexical(0.7f, 0f, 0f), null, 0f, false, 0L, { 0f }, false, described(0.7f))
        assertEquals(model.chance(pair(0.7f, 0.7f)), model.calibration.chance(z), 1e-9)
    }

    @Test
    fun `a pair said not of the kind lowers the chance of its like`() {
        val yes = (0 until 10).map { pair(0.9f, 0.9f) }
        val no = (10 until 20).map { pair(0.9f, 0.3f) }
        val rest = (100 until 600).map { pair(0.5f, 0.5f) }
        val model = fitted(yes, rest, no)
        assertTrue(model.chance(0.9f, 0.9f) > model.chance(0.5f, 0.5f))
        assertTrue(model.chance(0.9f, 0.3f) < model.chance(0.9f, 0.9f))
    }

    @Test
    fun `the score of the search orders the pairs as the chance does, and the state packed reads the same`() {
        val yes = (0 until 20).map { pair(0.5f, 0.9f, facets = mapOf("characters" to 0.8f)) }
        val rest = (100 until 600).map { pair(0.5f, 0.3f, facets = mapOf("characters" to 0.1f)) }
        val model = fitted(yes, rest)
        val laid = model.laid(listOf("characters", "status"))
        val valued = arrayOf(floatArrayOf(0.8f, 0.1f), floatArrayOf(0f, 0f))
        val between = laid.between(SITE, OTHER_SITE)
        val near =
            between.score(Lexical(0.5f, 0f, 0f), null, 0f, false, 1L, { f -> valued[f][0] }, false, described(0.9f))
        val far =
            between.score(Lexical(0.5f, 0f, 0f), null, 0f, false, 1L, { f -> valued[f][1] }, false, described(0.3f))
        assertTrue(near > far)
        assertEquals(model.chance(0.5f, 0.9f, mapOf("characters" to 0.8f)), model.calibration.chance(near), 1e-9)
        val read = LogisticPairModel().unpack(model.pack())!!
        assertEquals(
            model.chance(0.5f, 0.9f, mapOf("characters" to 0.8f)),
            read.chance(pair(0.5f, 0.9f, facets = mapOf("characters" to 0.8f))),
            1e-12,
        )
        // A model kept before its calibration was: the chance its own sigmoid of the score
        val old = Logistic.read("constant=-1.0\ntitle=2.0".toByteArray())!!
        assertEquals(Logistic.sigmoid(0.0), old.chance(pair(0.5f, null)), 1e-12)
    }

    @Test
    fun `the chance is what the answers say of pairs scored so, though most pairs are not answered`() {
        // Of the pairs with alike descriptions some are answered, every other one of them said one work; the rest
        // not answered, unlike, taken as not of the kind though the like among them are as often one work
        val like = (0 until 400).map { pair(0.5f, 0.9f) }
        val unlike = (0 until 20_000).map { pair(0.5f, 0.1f + (it % 5) * 0.05f) }
        val said = like.indices.map { if (it < 200) it % 2 == 0 else null } + unlike.map { null }
        val model = Logistic.fit(like + unlike, said)!!
        // The model's own sigmoid of the score: the 200 like ones unanswered taken as not, it is below a half
        val laid = model.laid(emptyList()).between(SITE, OTHER_SITE)
        val z = laid.score(Lexical(0.5f, 0f, 0f), null, 0f, false, 0L, { 0f }, false, described(0.9f))
        assertTrue(Logistic.sigmoid(z) < 0.5, "the model's own sigmoid ${Logistic.sigmoid(z)}")
        // The answers say a half
        assertEquals(0.5, model.chance(0.5f, 0.9f), 0.1)
        assertTrue(model.chance(0.5f, 0.9f) > model.chance(0.5f, 0.1f))
    }

    @Test
    fun `the calibration of scores by the answers`() {
        // Of the score 0 one in ten said yes, of the score 2 nine in ten: answers as many as the user's
        val z = DoubleArray(2000) { if (it < 1000) 0.0 else 2.0 }
        val yes = BooleanArray(2000) { if (it < 1000) it % 10 == 0 else it % 10 != 0 }
        val c = Calibration.fit(z, yes)
        assertEquals(0.1, c.chance(0.0), 0.02)
        assertEquals(0.9, c.chance(2.0), 0.02)
    }

    @Test
    fun `a pair is scored by its layers as the fitting scores it by its features`() {
        // Pairs of every layer there is, some of it or none: of two sites and of one, of facets, texts and authors
        val pairs =
            (0 until 400).map { k ->
                PairLayers(
                    title = (k % 10) / 10f,
                    size = if (k % 4 == 0) null else (k % 5) / 5f,
                    facets =
                        mapOf("tags" to (k % 6) / 6f, "universe" to (k % 2).toFloat()).filterKeys {
                            k % 5 != 0 || it == "tags"
                        },
                    sameAuthor = k % 9 == 0,
                    site = SITE,
                    otherSite = if (k % 2 == 0) SITE else OTHER_SITE,
                    titleWithin = (k % 4) / 4f,
                    titleHolding = (k % 3) / 3f,
                    authors = if (k % 8 == 0) null else Lexical((k % 11) / 11f, 0.5f, 0.25f),
                    letters =
                        listOfNotNull(
                                if (k % 2 == 0) LetteredText.FANDOMS to (k % 3) / 3f else null,
                                if (k % 3 == 0) null else LetteredText.DESCRIPTION to (k % 7) / 7f,
                            )
                            .toMap(),
                    partlySameAuthor = k % 11 == 0,
                    manner = if (k % 5 == 0) null else (k % 9) / 9f,
                )
            }
        val model = Logistic.fit(pairs, pairs.indices.map { if (it % 10 == 0) true else null })!!
        val rows = PairRows.of(pairs)
        val w = DoubleArray(rows.names.size) { model.weights!![rows.names[it]] ?: 0.0 }
        pairs.indices.forEach {
            assertEquals(model.calibration.chance(rows.logit(w, it)), model.chance(pairs[it]), 1e-6, "pair $it")
        }
    }

    private companion object {
        /** The sites of the pairs of a test, unless it says other. */
        const val SITE = "ficbook"
        const val OTHER_SITE = "ao3"
    }
}
