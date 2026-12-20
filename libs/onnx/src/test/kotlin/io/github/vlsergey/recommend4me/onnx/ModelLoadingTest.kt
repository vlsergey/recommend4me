package io.github.vlsergey.recommend4me.onnx

import io.github.vlsergey.recommend4me.matrix.CardHealth
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Hold a real session open in its graph builder. The tiny graphs stand for different file sizes. */
class ModelLoadingTest {
    @TempDir lateinit var dir: Path

    @Test
    fun `only new large graphs wait for a large load`() {
        val card = CardHealth()
        val onnx = Onnx(dir, card = card)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val attempts = AtomicInteger()
        val first =
            graph(onnx, "first", LIMIT + 1) {
                attempts.incrementAndGet()
                entered.countDown()
                check(release.await(TIMEOUT, TimeUnit.SECONDS))
            }
        val warm = graph(onnx, "warm", LIMIT + 1)
        val other = graph(onnx, "other", LIMIT + 1)
        val small = graph(onnx, "small", LIMIT)
        run(onnx, warm)
        Executors.newVirtualThreadPerTaskExecutor().use { pool ->
            val loading = pool.submit { run(onnx, first) }
            val started = CountDownLatch(2)
            try {
                assertTrue(entered.await(TIMEOUT, TimeUnit.SECONDS))
                val duplicate = pool.submit {
                    started.countDown()
                    run(onnx, first)
                }
                val large = pool.submit {
                    started.countDown()
                    run(onnx, other)
                }
                assertTrue(started.await(TIMEOUT, TimeUnit.SECONDS))
                pool
                    .submit {
                        run(onnx, small)
                        run(onnx, warm)
                    }
                    .get(TIMEOUT, TimeUnit.SECONDS)
                assertFalse(large.isDone)
                assertFalse(duplicate.isDone)
                release.countDown()
                listOf(loading, duplicate, large).forEach { it.get(TIMEOUT, TimeUnit.SECONDS) }
                assertEquals(1, attempts.get())
            } finally {
                release.countDown()
            }
        }
        card.setAside(true)
    }

    @Test
    fun `a failed load can be retried and a change of device retires even a session still opening`() {
        val card = CardHealth()
        val onnx = Onnx(dir, card = card, unlockedModelBytes = 0)
        val attempts = AtomicInteger()
        val model =
            graph(onnx, "retry", 1) {
                when (attempts.incrementAndGet()) {
                    1 -> error("load failed")
                    2 -> card.setAside(true)
                }
            }
        assertFailsWith<IllegalStateException> { run(onnx, model) }
        run(onnx, model)
        run(onnx, model)
        assertEquals(3, attempts.get())
        card.setAside(false)
    }

    private fun graph(onnx: Onnx, name: String, bytes: Long, opening: () -> Unit = {}): OnnxModel {
        val file = "$name.onnx"
        Files.write(
            dir.resolve(file),
            OnnxGraph(name)
                .input("x", OnnxGraph.FLOAT, 1)
                .output("y", OnnxGraph.FLOAT, 1)
                .node("Identity", listOf("x"), listOf("y"))
                .bytes(OPSET),
        )
        onnx.madeOf(name, file) {
            opening()
            it
        }
        return OnnxModel(name, bytes)
    }

    private fun run(onnx: Onnx, model: OnnxModel) {
        onnx.inBatches(model, listOf(0), { 1 }, Batching(1, 1, 1, RunMemory(0, 0, 0)), threads = 1) { _, graph ->
            assertEquals(setOf("x"), graph.inputNames)
        }
    }

    private companion object {
        const val LIMIT = 16L shl 20
        const val TIMEOUT = 10L
        const val OPSET = 18
    }
}
