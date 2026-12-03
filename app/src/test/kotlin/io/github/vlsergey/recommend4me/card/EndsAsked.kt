package io.github.vlsergey.recommend4me.card

import java.util.concurrent.CopyOnWriteArrayList

/**
 * THE END OF THE APPLICATION IN THE TESTS: the one application of the tests ends never — the code it was to end with
 * kept, in order ([codes]), for a scenario to read.
 */
class EndsAsked : ApplicationEnd {
    /** Every code the application was to end with, in order. */
    val codes: MutableList<Int> = CopyOnWriteArrayList()

    override fun endWith(code: Int) {
        codes += code
    }
}
