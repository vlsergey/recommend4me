package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.BaseTest
import io.github.vlsergey.recommend4me.SiteTest
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE WORKS A STOP LEFT, PLANNED AGAIN AT THE START BY THEIR OWNERS ([Resumption]): a work of every kind an owner
 * resumes, kept in the queue by a run before this one, is taken by its owner as the start takes them and planned again
 * of its reason — of the type, the site, the facet and the works the queue kept with it — and done as the background
 * runs.
 */
class ResumptionTest : BaseTest() {
    @Autowired lateinit var records: QueuedTasks

    @Test
    fun `a work of every kind a stop left is taken by its owner at the start, planned again and done`() {
        val kinds = tasks.resumption.kinds
        assertTrue(kinds.isNotEmpty())
        val now = Instant.now()
        kinds.forEach { what ->
            val left = Task(QueueKind.of(what), "books", SiteTest.SITE, "tags", null, WorkScope.MARKED)
            // Of a run before this one: of a number of plan below this run's first
            records.planned(left, 0, now, now, mapOf("start" to 1), TaskPriority.BACKGROUND, null)
        }
        inBackground { tasks.resumption.resumeLeft() }
        // Every one taken by its owner: none left of a run before
        assertEquals(emptyList(), kinds.filter { records.left(it).isNotEmpty() })
        background.run()
    }
}
