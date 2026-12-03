package io.github.vlsergey.recommend4me.background

import io.github.vlsergey.recommend4me.BaseTest
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

/**
 * THE ROUNDS THE APPLICATION DOES AGAIN AND AGAIN AS IT RUNS, EACH ONCE: the files of the databases compacted when
 * mostly unused, the requests stalled told in the log — as they go round in the application, here when the test says.
 */
class RoundsTest : BaseTest() {
    @Test
    fun `every round of the application goes round once`() =
        assertEquals(setOf("compaction", "requestStalls"), background.goRound())
}
