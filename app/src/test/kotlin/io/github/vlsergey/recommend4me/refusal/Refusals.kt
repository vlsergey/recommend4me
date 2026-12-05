package io.github.vlsergey.recommend4me.refusal

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.springframework.http.HttpStatus

/**
 * The [call] refused as of what it names not being there — 404 — with the words of [refusal] (#65: never an empty 404).
 */
fun assertNotFound(refusal: Refusal, call: () -> Any?) {
    val refused = assertFailsWith<Refused> { call() }
    assertEquals(HttpStatus.NOT_FOUND to refusal, refused.status to refused.refusal, refused.message)
}
