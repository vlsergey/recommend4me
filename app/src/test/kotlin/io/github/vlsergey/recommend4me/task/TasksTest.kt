package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.folder.DataFolder
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

/** What the queue of the computations tells of the works done, running and planned. */
class TasksTest {
    @TempDir lateinit var folder: Path

    private val opened = ArrayList<AppDatabase>()

    /** The records of the queue made last. */
    private lateinit var records: QueuedTasks

    /** The background of the queue made last: nothing planned runs till the test runs it ([HeldBackground.run]). */
    private lateinit var background: HeldBackground

    /** A queue kept in a database of its own, of the test's folder, its planned works held. */
    private fun tasks(): Tasks {
        val app = AppDatabase(DataFolder(folder.resolve("run${opened.size}").toString())).also { opened += it }
        records = QueuedTasks(app, emptyList())
        background = HeldBackground()
        return Tasks(background, records)
    }

    /** What is held run on a thread of its own, as the background would: for a test whose thread holds the turn. */
    private fun runHeld(): Thread = thread { background.run() }

    @AfterEach fun close() = opened.forEach { it.destroy() }

    @Test
    fun `a continuation keeps an arbitrary anchor across a restart and clears it on completion`() {
        val tasks = tasks()
        val kind = KeyedKind.PREDICT_WORKS_BY_GRADE
        val work = Task(kind, type = "books")
        val cursor = "строка / 夏: { \"position\": 0 }"
        tasks.plan(work, null, "trained", anchor = "start") {
            tasks.paused = true
            tasks.again("sweep", anchor = cursor)
        }
        background.run()
        assertEquals("start", records.lastRun(work)?.anchor)
        assertEquals(cursor, records.rows().single().nextAnchor)
        val reopened = QueuedTasks(opened.single(), emptyList())
        val next = Tasks(background, reopened)
        val seen = mutableListOf<String?>()
        next.resumption.resumes(kind) { left, reason ->
            next.plan(work, null, reason, anchor = left.anchor) { seen += next.running!!.anchor }
        }
        next.resumption.resumeLeft()
        assertTrue(next.paused)
        assertEquals(cursor, next.planned.single().anchor)
        next.paused = false
        background.run()
        assertEquals(listOf<String?>(cursor), seen)
        assertEquals(cursor, reopened.lastRun(work)?.anchor)
        assertNull(reopened.rows().single().nextAnchor)
    }

    @Test
    fun `startup clears only the anchors nobody resumed and keeps them until a replacement plan is saved`() {
        val tasks = tasks()
        val grade = Task(KeyedKind.PREDICT_WORKS_BY_GRADE, type = "books")
        val interest = Task(KeyedKind.PREDICT_WORKS_BY_INTEREST, type = "books")
        val now = Instant.now()
        fun previous(work: Task<*>, anchor: String) =
            records.planned(0, PlannedTask(work, now, now, mapOf("sweep" to 1), TaskPriority.BACKGROUND, anchor))
        previous(grade, "8.5")
        previous(interest, "0.7")
        // Reading a plan must leave its anchor recoverable if the application stops again during startup.
        assertEquals("8.5", records.left(grade.what).single().anchor)
        tasks.resumption.resumes(grade.kind) { left, reason ->
            tasks.plan(grade, null, reason, anchor = left.anchor) {}
        }
        tasks.resumption.resumeLeft()
        records.forget()
        val kept = records.rows().associateBy { it.work }
        assertEquals("8.5", kept.getValue(grade).nextAnchor)
        assertEquals("8.5", tasks.planned.single().anchor)
        assertNull(kept.getValue(interest).nextAnchor)
        assertNull(kept.getValue(interest).plannedSince)
        assertTrue(records.left(interest.what).isEmpty())
    }

    @Test
    fun `an older continuation cannot overwrite the restart for a new model`() {
        val tasks = tasks()
        val work = Task(KeyedKind.PREDICT_WORKS_BY_INTEREST, type = "books")
        val seen = mutableListOf<String?>()
        tasks.plan(work, null, "sweep", anchor = "0.75") {
            seen += tasks.running!!.anchor
            tasks.plan(work, null, "trained") { seen += tasks.running!!.anchor }
            tasks.again("sweep", anchor = "0.5")
        }
        background.run()
        assertEquals(listOf("0.75", null), seen)
        assertEquals(mapOf("trained" to 1), records.lastRun(work)?.reasons)
    }

    @Test
    fun `a planned work begins with the reasons it was planned for, and is planned no longer`() {
        val tasks = tasks()
        val train = Task(WholeKind.FIT_GRADE_MODELS, type = "books")
        val runs = AtomicInteger()
        tasks.plan(train, Instant.now().plusSeconds(60), "grade") { runs.incrementAndGet() }
        tasks.plan(train, null, "grade") { runs.incrementAndGet() }
        tasks.plan(train, null, "answer") { runs.incrementAndGet() }
        assertEquals(1, tasks.planned.size)
        tasks.run(train) {
            assertEquals(mapOf("grade" to 2, "answer" to 1), tasks.running!!.reasons)
        }
        assertTrue(tasks.planned.isEmpty())
        assertNull(tasks.running)
        assertEquals(mapOf("grade" to 2, "answer" to 1), records.lastRun(train)!!.reasons)
        // Run by its caller, the plan is not run again
        background.run()
        assertEquals(0, runs.get())
    }

    @Test
    fun `a work planned again and again before it is due runs once, the newer body, then what it told`() {
        val tasks = tasks()
        val sizes = Task(WholeKind.MEASURE_WORK_SIZES, type = "books")
        val ran = java.util.Collections.synchronizedList(ArrayList<String>())
        repeat(3) { i ->
            tasks.plan(sizes, Instant.now().plusMillis(100), "items", after = { what: String -> ran += "told $what" }) {
                ran += "body $i"
                "body $i"
            }
        }
        background.run()
        assertEquals(listOf("body 2", "told body 2"), ran)
        assertEquals(mapOf("items" to 3), records.lastRun(sizes)!!.reasons)
    }

    @Test
    fun `a work planned while one alike waits its turn is that one, not run twice`() {
        val tasks = tasks()
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val blocker = thread {
            tasks.run(Task(WholeKind.FIT_GRADE_MODELS, type = "t"), emptyMap()) {
                started.countDown()
                release.await()
            }
        }
        started.await()
        val vectors = Task(KeyedKind.ENCODE_TAG_NAMES)
        val runs = AtomicInteger()
        tasks.plan(vectors, null, "start", anchor = "old") { runs.incrementAndGet() }
        // Begun by the background, it waits its turn
        val runner = runHeld()
        tasks.turns.waiting { it.isNotEmpty() }
        assertEquals("old", tasks.waiting.single().anchor)
        tasks.plan(vectors, null, "tags") { runs.incrementAndGet() }
        assertNull(tasks.waiting.single().anchor)
        assertNull(records.rows().single { it.work == vectors }.nextAnchor)
        assertTrue(tasks.planned.isEmpty())
        assertEquals(mapOf("start" to 1, "tags" to 1), tasks.waiting.single().reasons)
        release.countDown()
        blocker.join()
        runner.join()
        assertFalse(tasks.due(vectors))
        assertEquals(1, runs.get())
    }

    @Test
    fun `a failure of a planned work is told, the next planned runs all the same`() {
        val tasks = tasks()
        val done = AtomicInteger()
        val manners = Task(KeyedKind.MAKE_WORK_MANNERS, type = "t")
        val sizes = Task(WholeKind.MEASURE_WORK_SIZES, type = "t")
        tasks.plan(manners, null, "start") { error("no") }
        tasks.plan(sizes, Instant.now().plusMillis(50), "start") { done.incrementAndGet() }
        background.run()
        assertEquals(1, done.get())
        assertEquals(listOf(true, false), listOf(manners, sizes).map { records.lastRun(it)!!.failed })
    }

    @Test
    fun `a request of the browser never waits for a computation, nor runs one, as a background thread does`() {
        val tasks = tasks()
        val ran = AtomicInteger()
        RequestContextHolder.setRequestAttributes(
            ServletRequestAttributes(MockHttpServletRequest("GET", "/api/items/s/1/held-out"))
        )
        try {
            val refused =
                assertFailsWith<IllegalStateException> {
                    tasks.run(Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "t"), emptyMap()) {
                        ran.incrementAndGet()
                    }
                }
            // The refusal names the work by its kind as the API words it
            assertTrue(TaskKind.FIT_SEARCH_WEIGHTS.value in refused.message.orEmpty(), refused.message)
            assertEquals(0, ran.get())
            assertTrue(tasks.waiting.isEmpty())
            // The request's attributes are not passed to a thread it starts: the background runs it
            inBackground {
                tasks.run(Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "t"), emptyMap()) {
                    ran.incrementAndGet()
                }
            }
            assertEquals(1, ran.get())
        } finally {
            RequestContextHolder.resetRequestAttributes()
        }
        tasks.run(Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "t"), emptyMap()) { ran.incrementAndGet() }
        assertEquals(2, ran.get())
    }

    @Test
    fun `the last run of every work is kept with its row, a failed one marked`() {
        val tasks = tasks()
        val works = listOf("t0", "t1", "bad").map { Task(KeyedKind.PREDICT_WORKS, type = it) }
        works.take(2).forEach { tasks.run(it, emptyMap()) {} }
        assertFailsWith<IllegalStateException> { tasks.run(works.last(), emptyMap()) { error("no") } }
        assertEquals(listOf(false, false, true), works.map { records.lastRun(it)!!.failed })
    }

    @Test
    fun `a work given up for newer data is no failure, and leaves how long its runs took as it was`() {
        val tasks = tasks()
        val suggester = Task(WholeKind.FIT_FIELD_MODELS, type = "t")
        tasks.run(suggester, emptyMap()) { Thread.sleep(30) }
        val took = durations(suggester)
        assertFailsWith<CancellationException> {
            tasks.run(suggester, emptyMap()) { throw CancellationException("newer changes") }
        }
        val last = records.lastRun(suggester)!!
        assertEquals(false to true, last.failed to last.givenUp)
        assertEquals(took, durations(suggester))
    }

    @Test
    fun `the row of a work keeps how long its last five runs took, the last first, and what its last run made`() {
        val tasks = tasks()
        val work = Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "t")
        // Durations need not grow with the run number, and two runs can take the same time.
        listOf(1L, 25L, 23L, 42L, 42L, 62L).forEachIndexed { i, millis ->
            val start = Instant.EPOCH.plusSeconds(i.toLong())
            records.ran(
                FinishedTask(
                    work,
                    start,
                    start,
                    start.plusMillis(millis),
                    emptyMap(),
                    emptyMap(),
                    failed = false,
                    givenUp = false,
                    wentOn = false,
                )
            )
        }
        assertEquals(listOf(62L, 42L, 42L, 23L, 25L), durations(work))
        tasks.run(work, emptyMap()) {
            tasks.running!!.result(TaskResultKey.WORKS, 5)
            tasks.running!!.result(TaskResultKey.WORKS, 1)
        }
        assertEquals(listOf(62L, 42L, 42L, 23L), durations(work).drop(1))
        assertEquals(mapOf(TaskResultKey.WORKS.value to 6L), records.lastRun(work)!!.results)
        assertEquals(emptyList(), durations(Task(WholeKind.FIT_SEARCH_WEIGHTS, type = "other")))
    }

    /** How long the last runs of the [work] took, as its row keeps them; none of a work never run. */
    private fun durations(work: Task<*>): List<Long> =
        records.rows().firstOrNull { it.work == work }?.durations.orEmpty()

    @Test
    fun `works alike asked while one waits are that one, its reasons summed`() {
        val tasks = tasks()
        val held = Task(KeyedKind.ENCODE_TAG_NAMES)
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val blocker = thread {
            tasks.run(Task(WholeKind.FIT_GRADE_MODELS, type = "t"), emptyMap()) {
                started.countDown()
                release.await()
            }
        }
        started.await()
        val runs = AtomicInteger()
        // A thread of its own for every caller: of the common pool, a runner of two cores has one, and the
        // callers after the first, which waits there, never began — the test waited for them for ever
        val callers = Executors.newFixedThreadPool(4)
        try {
            val answers =
                (1..3).map {
                    CompletableFuture.supplyAsync(
                        {
                            tasks.run(held, mapOf("page" to 1)) {
                                runs.incrementAndGet()
                                "answer"
                            }
                        },
                        callers,
                    )
                }
            tasks.turns.waiting { it.singleOrNull()?.reasons?.get("page") == 3 }
            // A batch of its own is not joined
            val own =
                CompletableFuture.supplyAsync(
                    {
                        tasks.run(held, mapOf("items" to 1), joinAlike = false) {
                            runs.incrementAndGet()
                            "own"
                        }
                    },
                    callers,
                )
            tasks.turns.waiting { it.size >= 2 }
            release.countDown()
            blocker.join()
            assertEquals(listOf("answer", "answer", "answer"), answers.map { it.get(5, TimeUnit.SECONDS) })
            assertEquals("own", own.get(5, TimeUnit.SECONDS))
            assertEquals(2, runs.get())
        } finally {
            callers.shutdownNow()
        }
    }

    @Test
    fun `the user's work waits ahead of the background, the running one not stopped, each kind in the order asked`() {
        val tasks = tasks()
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val order = java.util.Collections.synchronizedList(ArrayList<String>())
        val blocker = thread {
            tasks.run(Task(WholeKind.FIT_GRADE_MODELS, type = "t"), emptyMap()) {
                started.countDown()
                release.await()
                order += "fitGradeModels"
            }
        }
        started.await()
        val callers = Executors.newFixedThreadPool(4)
        try {
            fun ask(what: QueueKind, asked: Boolean, waiting: Int): CompletableFuture<Unit> =
                CompletableFuture.supplyAsync(
                        {
                            val priority = TaskPriority.ASKED.takeIf { asked }
                            val done = { order += what.what.value }
                            when (what) {
                                is KeyedKind ->
                                    tasks.run(Task(what, type = "t"), emptyMap(), priority = priority) { done() }
                                is WholeKind ->
                                    tasks.run(Task(what, type = "t"), emptyMap(), priority = priority) { done() }
                            }
                        },
                        callers,
                    )
                    .also { tasks.turns.waiting { it.size >= waiting } }
            val background =
                listOf(ask(KeyedKind.MAKE_WORK_MANNERS, false, 1), ask(WholeKind.MEASURE_WORK_SIZES, false, 2))
            // Works of the background waiting: the one running is not asked to give way
            assertFalse(tasks.outranked)
            val all =
                background + listOf(ask(KeyedKind.PREDICT_WORKS, true, 3), ask(WholeKind.FIT_SEARCH_WEIGHTS, true, 4))
            // A work the user asked for waiting: the one running, of the background, is asked to give way — and gives
            // it only if it can stop (owner, 2026-11-20)
            assertTrue(tasks.outranked)
            // The page of the queue tells the order they will run in, the asked ones marked
            assertEquals(
                listOf("predictWorks", "fitSearchWeights", "makeWorkManners", "measureWorkSizes"),
                tasks.waiting.map { it.work.what.value },
            )
            assertEquals(listOf(true, true, false, false), tasks.waiting.map { it.priority == TaskPriority.ASKED })
            assertTrue(
                tasks.running!!.work.what == TaskKind.FIT_GRADE_MODELS &&
                    tasks.running!!.priority == TaskPriority.BACKGROUND
            )
            release.countDown()
            all.forEach { it.get(5, TimeUnit.SECONDS) }
            blocker.join()
            assertEquals(
                listOf("fitGradeModels", "predictWorks", "fitSearchWeights", "makeWorkManners", "measureWorkSizes"),
                order,
            )
        } finally {
            callers.shutdownNow()
        }
    }

    @Test
    fun `a work alike the user asks for while it waits is put ahead with it`() {
        val tasks = tasks()
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val order = java.util.Collections.synchronizedList(ArrayList<String>())
        val blocker = thread {
            tasks.run(Task(WholeKind.FIT_GRADE_MODELS, type = "t"), emptyMap()) {
                started.countDown()
                release.await()
            }
        }
        started.await()
        val callers = Executors.newFixedThreadPool(4)
        try {
            val first =
                CompletableFuture.supplyAsync(
                    {
                        tasks.run(Task(KeyedKind.MAKE_WORK_MANNERS, type = "t"), emptyMap()) {
                            order += "other"
                        }
                    },
                    callers,
                )
            tasks.turns.waiting { it.isNotEmpty() }
            val duplicates = Task(WholeKind.SEARCH_DUPLICATES, type = "t")
            val background =
                CompletableFuture.supplyAsync(
                    { tasks.run(duplicates, mapOf("start" to 1)) { order += "searchDuplicates" } },
                    callers,
                )
            tasks.turns.waiting { it.size >= 2 }
            val pressed =
                CompletableFuture.supplyAsync(
                    {
                        tasks.run(duplicates, mapOf("asked" to 1), priority = TaskPriority.ASKED) {
                            order += "searchDuplicates"
                        }
                    },
                    callers,
                )
            tasks.turns.waiting { it.firstOrNull()?.work == duplicates }
            release.countDown()
            listOf(first, background, pressed).forEach { it.get(5, TimeUnit.SECONDS) }
            blocker.join()
            assertEquals(listOf("searchDuplicates", "other"), order)
        } finally {
            callers.shutdownNow()
        }
    }

    @Test
    fun `urgent work comes first and batches and automatic updates share one background order`() {
        assertEquals(listOf("asked", "background"), TaskPriority.entries.map { it.value })
        val now = Instant.now()
        fun waiter(what: QueueKind, waited: Long, priority: TaskPriority) =
            Waiter(
                if (what.scope == TaskScope.COMMON) Task(what) else Task(what, type = "t"),
                now.minusSeconds(waited),
                emptyMap(),
                true,
                priority,
                null,
            )
        val works = waiter(KeyedKind.PREDICT_WORKS, HOUR, TaskPriority.BACKGROUND)
        val background = waiter(KeyedKind.ENCODE_TAG_NAMES, 3, TaskPriority.BACKGROUND)
        val edit = waiter(KeyedKind.RELIST_CHANGED_WORKS, 2, TaskPriority.BACKGROUND)
        val asked = waiter(WholeKind.FIT_GRADE_MODELS, 1, TaskPriority.ASKED)
        assertEquals(
            listOf(asked, works, background, edit),
            listOf(edit, background, works, asked).sortedWith(Turns.ORDER),
        )
    }

    @Test
    fun `a task planned by a running one is of its priority, unless it names one, any other of the background`() {
        val tasks = tasks()
        val later = Instant.now().plusSeconds(60)
        tasks.plan(Task(WholeKind.MEASURE_WORK_SIZES, type = "t"), null, "start", priority = TaskPriority.ASKED) {
            tasks.plan(Task(KeyedKind.MAKE_WORK_MANNERS, type = "t"), later, "items") {}
            tasks.plan(Task(KeyedKind.ENCODE_TAG_NAMES), later, "tags", priority = TaskPriority.BACKGROUND) {}
        }
        // The first alone run: the ones it planned held, to be read as planned
        background.runFirst()
        tasks.plan(Task(WholeKind.NAME_TAGS), later, "tags") {}
        assertEquals(
            mapOf(
                TaskKind.MAKE_WORK_MANNERS to TaskPriority.ASKED,
                TaskKind.ENCODE_TAG_NAMES to TaskPriority.BACKGROUND,
                TaskKind.NAME_TAGS to TaskPriority.BACKGROUND,
            ),
            tasks.planned.associate { it.work.what to it.priority },
        )
    }

    @Test
    fun `a task over the works that left a tail goes on, of its priority`() {
        val tasks = tasks()
        val scores = Task(KeyedKind.PREDICT_WORKS, type = "books")
        val seen = java.util.Collections.synchronizedList(ArrayList<TaskPriority>())
        tasks.plan(scores, null, "sweep", priority = TaskPriority.BACKGROUND) {
            seen += tasks.running!!.priority
            if (seen.size == 1) tasks.again("sweep")
        }
        background.run()
        assertEquals(listOf(TaskPriority.BACKGROUND, TaskPriority.BACKGROUND), seen)
    }

    @Test
    fun `of the kinds admitted alone the planned works begin, the others stay planned till they are admitted`() {
        val tasks = tasks()
        val sizes = Task(WholeKind.MEASURE_WORK_SIZES, type = "books")
        val train = Task(WholeKind.FIT_GRADE_MODELS, type = "books")
        val ran = java.util.Collections.synchronizedList(ArrayList<String>())
        tasks.admitted = setOf(WholeKind.MEASURE_WORK_SIZES)
        tasks.plan(train, null, "grade") { ran += "train" }
        tasks.plan(sizes, null, "grade") { ran += "sizes" }
        background.run()
        assertEquals(listOf("sizes"), ran)
        assertTrue(tasks.due(train))
        tasks.admitted = null
        background.run()
        assertEquals(listOf("sizes", "train"), ran)
        assertNull(tasks.admitted)
    }

    @Test
    fun `a work inside another goes on and is not told apart`() {
        val tasks = tasks()
        val inner = Task(KeyedKind.PREDICT_WORKS, type = "books")
        tasks.run(Task(WholeKind.FIT_GRADE_MODELS, type = "books"), emptyMap()) { tasks.run(inner, emptyMap()) {} }
        assertNull(records.lastRun(inner))
    }

    private companion object {
        /** A wait of an hour, in seconds: longer than any a task of a higher priority makes. */
        const val HOUR = 3600L
    }
}
