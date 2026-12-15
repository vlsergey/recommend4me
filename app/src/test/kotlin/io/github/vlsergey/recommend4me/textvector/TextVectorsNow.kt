package io.github.vlsergey.recommend4me.textvector

/**
 * Every text of the [typeId] to be encoded encoded now, on the caller's thread, turn after turn: what the tests read.
 */
fun TextVectors.encodeNow(typeId: String) {
    do {
        val more = turn(typeId)
    } while (more)
}
