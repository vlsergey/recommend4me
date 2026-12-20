package io.github.vlsergey.recommend4me.linkage

import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import javax.tools.ToolProvider
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

/** Build a plugin once, then replace its runtime contract without recompiling the plugin. */
class PluginValidationTest {
    @TempDir lateinit var dir: Path
    private val data
        get() = dir.resolve("data")

    private val history
        get() = data.resolve("plugin-checks.sha256")

    @Test
    fun unchangedPluginsAreSkippedAndRebuiltJarsAreCheckedByContent() {
        val api = contract()
        val first = plugin("First", api)
        val second = plugin("Second", api)
        assertEquals(2, check(api, first, second))
        assertEquals(0, check(api, first, second))
        plugin("First", api, "return 7;")
        assertEquals(1, check(api, first, second))
        contract("default int optional() { return 3; }")
        assertEquals(2, check(api, first, second))
        assertEquals(0, check(api, first, second))
        Files.writeString(history, "damaged")
        assertEquals(2, check(api, first, second))
        assertEquals(0, check(api, first, second))
    }

    @Test
    fun staleCallFailsBeforeExecutionAndIsNeverRemembered() {
        val api = contract()
        val jar = plugin("Caller", api)
        assertEquals(1, check(api, jar))
        val previous = Files.readString(history)
        contract(parameter = "long")
        repeat(2) {
            val error = assertFailsWith<IllegalStateException> { check(api, jar) }
            assertContains(error.message.orEmpty(), "recommend4me-Caller")
            assertContains(error.message.orEmpty(), "Contract.call(I)I")
            assertEquals(previous, Files.readString(history))
        }
    }

    @Test
    fun methodReferencesAreCheckedEvenWithoutAnOrdinaryCall() {
        val api = contract()
        val jar =
            plugin("Callback", api, "java.util.function.IntUnaryOperator f = Contract::call; return f.applyAsInt(1);")
        contract(parameter = "long")
        val error = assertFailsWith<IllegalStateException> { check(api, jar) }
        assertContains(error.message.orEmpty(), "Contract.call(I)I")
    }

    @Test
    fun newRequiredMethodRejectsAnOldImplementation() {
        val api = contract()
        val jar = plugin("Source", api)
        contract("int extra();")
        val error = assertFailsWith<IllegalStateException> { check(api, jar) }
        assertContains(error.message.orEmpty(), "Contract.extra()")
        assertEquals(false, Files.exists(history))
    }

    @Test
    fun removedFieldAndTypeInDescriptorAreBothDetected() {
        val api = contract()
        val jar = plugin("Reader", api)
        compile("Contract", "public interface Contract { int value(); static int call(int n) { return n; } }")
        val field = assertFailsWith<IllegalStateException> { check(api, jar) }
        assertContains(field.message.orEmpty(), "Contract.FIELD")
        val other = compile("Record", "public class Record { private Contract[] records; }", api)
        val replacement = compile("Replacement", "public interface Replacement {}")
        val type = assertFailsWith<IllegalStateException> { check(replacement, other) }
        assertContains(type.message.orEmpty(), "Contract")
    }

    private fun check(api: Path, vararg plugins: Path): Int {
        val urls = (listOf(api) + plugins).map { it.toUri().toURL() }.toTypedArray()
        return URLClassLoader(urls, ClassLoader.getPlatformClassLoader()).use {
            PluginValidation.check(data, listOf(api), plugins.toList(), it)
        }
    }

    private fun contract(extra: String = "", parameter: String = "int") =
        compile(
            "Contract",
            """public interface Contract {
            int value();
            StringBuilder FIELD = new StringBuilder();
            static int call($parameter n) { return (int)n; }
            $extra
        }""",
        )

    private fun plugin(name: String, api: Path, body: String = "return Contract.FIELD.length() + Contract.call(1);") =
        compile(
            name,
            """public class $name implements Contract {
                static { if (System.nanoTime() != 0) throw new AssertionError("plugin initialized"); }
                public int value() { $body }
            }""",
            api,
        )

    private fun compile(name: String, body: String, dependency: Path? = null): Path {
        val pkg = "io.github.vlsergey.recommend4me.fixture"
        val out = Files.createTempDirectory(dir, "classes")
        val source = Files.writeString(out.resolve("$name.java"), "package $pkg; $body")
        val compiler = ToolProvider.getSystemJavaCompiler()
        val result =
            compiler.run(
                null,
                null,
                null,
                "-proc:none",
                "-g:none",
                "-classpath",
                (dependency ?: out).toString(),
                "-d",
                out.toString(),
                source.toString(),
            )
        assertEquals(0, result)
        val jar = Files.createDirectories(dir.resolve(name)).resolve("recommend4me-$name-0.1.jar")
        val entry = "${pkg.replace('.', '/')}/$name.class"
        JarOutputStream(Files.newOutputStream(jar)).use {
            it.putNextEntry(JarEntry(entry).apply { time = 0 })
            Files.copy(out.resolve(entry), it)
        }
        return jar
    }
}
