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
            val results = PluginValidation.scan(data, listOf(api), plugins.toList(), it)
            results.firstNotNullOfOrNull { jar -> jar.error }?.let { failure -> throw failure }
            results.count { jar -> jar.checked }
        }
    }

    @Test
    fun damagedArchiveOffersAChoiceBeforeLoading() {
        val api = contract()
        val bad = Files.writeString(Files.createDirectory(dir.resolve("Damaged")).resolve("unknown.jar"), "broken")
        val picked =
            select(api, bad) {
                assertEquals("Damaged", it.plugin)
                assertContains(it.details, "unknown.jar")
                PluginDecision.SKIP_VERSION
            }
        assertEquals(emptyList(), picked)
    }

    @Test
    fun acceptingAFailureOnlyRecordsTheOtherJarsThatPassed() {
        val api = contract()
        val stale = plugin("Stale", api)
        val valid = compile("Valid", "public class Valid {}")
        contract("int extra();")
        assertEquals(listOf(stale, valid), select(api, stale, valid) { PluginDecision.ONCE })
        assertEquals(1, Files.readAllLines(history).size)
        assertEquals(0, check(api, valid))
        assertEquals(null, select(api, stale, valid) { PluginDecision.EXIT })
    }

    @Test
    fun exitStopsTheLaunchAndContinuingOnceDoesNotSilenceTheNextWarning() {
        val api = contract()
        val first = plugin("First", api)
        contract("int extra();")
        assertEquals(null, select(api, first) { PluginDecision.EXIT })
        assertEquals(listOf(first), select(api, first) { PluginDecision.ONCE })
        assertEquals(false, Files.exists(history))
        val calls = mutableListOf<String>()
        assertEquals(
            listOf(first),
            select(api, first) {
                calls.add(it.plugin)
                PluginDecision.ALWAYS
            },
        )
        assertEquals(listOf("First"), calls)
        contract()
        plugin("First", api, "return 8;")
        contract("int extra();")
        assertEquals(listOf(first), select(api, first) { error("An accepted plugin was offered again") })
        val rules = PluginDecisions(data)
        assertEquals(mapOf("First" to "ALWAYS"), rules.saved())
        rules.forget("First")
        assertEquals(null, select(api, first) { PluginDecision.EXIT })
    }

    @Test
    fun allowAllSurvivesRestartsAndRespectsExplicitExclusions() {
        val api = contract()
        val first = plugin("First", api)
        val second = plugin("Second", api)
        val third = plugin("Third", api)
        contract("int extra();")
        val calls = mutableListOf<String>()
        val selected =
            select(api, first, second, third) {
                calls.add(it.plugin)
                if (it.plugin == "First") PluginDecision.SKIP_VERSION else PluginDecision.ALL
            }
        assertEquals(listOf(second, third), selected)
        assertEquals(listOf("First", "Second"), calls)
        assertEquals(selected, select(api, first, second, third) { error("Unexpected question") })
        PluginDecisions(data).forget("*")
        assertEquals(null, select(api, first, second, third) { PluginDecision.EXIT })
        contract()
        assertEquals(emptyList(), select(api, first) { error("Same version must stay disabled") })
        plugin("First", api, "return 8;")
        assertEquals(listOf(first), select(api, first) { error("Updated version is compatible") })
    }

    @Test
    fun excludedFolderLosesItsLibrariesAndReturnsWhenFixed() {
        val api = contract()
        val first = plugin("First", api)
        contract("int extra();")
        val second = compile("Second", "public class Second {}")
        val a = Files.copy(first, first.parent.resolve("library.jar"))
        val b = Files.copy(second, second.parent.resolve("library.jar"))
        val jars = arrayOf(first, a, second, b)
        assertEquals(listOf(second, b), select(api, *jars) { PluginDecision.UNTIL_FIXED })
        contract()
        plugin("First", api, "return 7;")
        contract("int extra();")
        assertEquals(listOf(second, b), select(api, *jars) { error("Still incompatible") })
        contract()
        assertEquals(listOf(first, a, second), select(api, *jars) { error("Already fixed") })
        assertEquals(emptyMap(), PluginDecisions(data).saved())
    }

    private fun select(api: Path, vararg plugins: Path, action: (Incompatibility) -> PluginDecision): List<Path>? {
        return URLClassLoader(arrayOf(api.toUri().toURL()), ClassLoader.getPlatformClassLoader()).use { parent ->
            PluginSelection(data, listOf(api), parent, emptySet()).select(plugins.toList(), action)?.use { loader ->
                loader.getURLs().map { Path.of(it.toURI()) }
            }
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
