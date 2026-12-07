package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import org.springframework.http.HttpStatus

/**
 * THE MODELS OF THE FIELDS OF A SITE OF ITS OWN — of the scenarios of the universes and their originals ([SITE]): every
 * field learnt by a suggester the scenario chooses on the page of the models, the one chosen before chosen back after
 * it.
 */
class OriginalSteps(private val stores: Stores, private val models: ModelsController) {
    /** The suggester every field of a site learnt by before the scenario chose one: what it chooses back. */
    private val before = HashMap<Pair<String, String>, String>()

    /** The models of the fields of the site [source] the page of the models shows. */
    private fun fields(source: String): List<ModelState> =
        models.listModels(stores.typeOf(source).id).body!!.filter {
            it.kind == ModelState.Kind.FACET && it.source == source
        }

    private fun choose(source: String, facet: String, method: String) {
        val chosen = models.chooseFacetMethod(stores.typeOf(source).id, source, facet, MethodChoice(method))
        assertEquals(HttpStatus.NO_CONTENT, chosen.statusCode, "$method chosen for the $facet of $source")
    }

    /** Every field of the site learnt by the [suggester], as the user chooses it on the page of the models. */
    @Given("the fields of the site {string} are learnt by {string}")
    fun learnt(source: String, suggester: String) =
        fields(source).forEach { field ->
            val facet = field.facet!!
            before.putIfAbsent(source to facet, field.method!!)
            choose(source, facet, suggester)
        }

    @After
    fun chosenBack() {
        before.forEach { (field, method) -> choose(field.first, field.second, method) }
        before.clear()
    }

    companion object {
        /** The site of the scenarios of the originals alone: its models of its own works. */
        const val SITE = "originalsite"
    }
}
