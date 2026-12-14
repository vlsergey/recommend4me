package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.api.model.WorkScope

/**
 * Every text of the [typeId] to be encoded encoded now, on the caller's thread, turn after turn: what the tests read.
 */
fun TextVectors.encodeNow(typeId: String) =
    WorkScope.entries.forEach { scope ->
        do {
            val more = turn(typeId, scope)
        } while (more)
    }
