package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.Application
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.flow.CodeRead
import io.github.vlsergey.recommend4me.flow.Step
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.source.Source
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

/**
 * Every kind of work of the queue is of one input, in its type ([QueueKind]); what reads a whole table ([WholeReads])
 * is given by the queue alone, to the body of a work reading everything, for the body's time.
 */
class TaskInputsTest {
    /** The folder of the queue's own database. */
    @TempDir lateinit var folder: Path

    @Test
    fun `every kind of work is of one input`() =
        assertEquals(
            emptyList(),
            TaskKind.entries.filter { k -> QueueKind.every.count { it.what == k } != 1 },
        )

    @Test
    fun `what reads whole is a whole work's alone, for its time`() {
        val tasks = Tasks(HeldBackground(), QueuedTasks(AppDatabase(DataFolder(folder.toString())), emptyList()))
        var kept: WholeReads? = null
        tasks.run(Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "t")) { whole ->
            whole.check("every item")
            kept = whole
            // A work by keys inside it: what the work around it was given reads nothing whole there
            tasks.run(Task(KeyedKind.PREDICT_WORKS, type = "t")) {
                assertFailsWith<IllegalStateException> { whole.check("every item") }
            }
            whole.check("every item")
        }
        assertFailsWith<IllegalStateException> { kept!!.check("every item") }
    }

    @Test
    fun `the queue alone gives what reads whole`() {
        fun of(c: Class<*>) = Path.of(c.protectionDomain.codeSource.location.toURI())
        val code = CodeRead.of(of(Application::class.java), of(Source::class.java))
        val giving =
            code.classes.values
                .flatMap { c -> c.methods.values }
                .filter { m ->
                    m.steps.any { s ->
                        s is Step.Call &&
                            s.target.owner == READS &&
                            (s.target.name.startsWith("given") || s.target.name.startsWith("withheld"))
                    }
                }
                // The queue's class or its companion
                .map { it.key.owner.substringBefore('$') }
                .filter { it != "${PACKAGE}database/WholeReads" }
                .toSet()
        assertEquals(setOf("${PACKAGE}task/Tasks"), giving)
    }

    @Test
    fun `the requests the owner let read whole are those granted`() {
        fun of(c: Class<*>) = Path.of(c.protectionDomain.codeSource.location.toURI())
        val code = CodeRead.of(of(Application::class.java), of(Source::class.java))
        val granting =
            code.classes.values
                .flatMap { c -> c.methods.values }
                .filter { m ->
                    m.steps.any { s ->
                        s is Step.Call && s.target.owner == READS && s.target.name.startsWith("granted")
                    }
                }
                .map { it.key.owner.substringBefore('$') }
                .toSet()
        // A new one is a value of WholeGrant of the owner's word, and its place named here
        assertEquals(
            setOf(
                "${PACKAGE}search/Search",
                "${PACKAGE}universe/UniverseViews",
                "${PACKAGE}tag/SimilarTags",
                "${PACKAGE}tag/TagFinding",
            ),
            granting,
        )
    }

    private companion object {
        const val PACKAGE = "io/github/vlsergey/recommend4me/"
        const val READS = "${PACKAGE}database/WholeReads\$Companion"
    }
}
