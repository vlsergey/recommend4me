package io.github.vlsergey.recommend4me.linkage

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.HexFormat
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.jar.JarFile
import java.util.zip.ZipException
import kotlin.io.path.name

/** Check the launcher-selected plugin files before any plugin configuration or database is opened. */
object PluginValidation {
    private const val IMPORTS = "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports"
    private val log = System.getLogger(PluginValidation::class.java.name)

    internal fun scan(data: Path, api: List<Path>, jars: List<Path>, loader: ClassLoader): List<InspectedJar> {
        val workers = Runtime.getRuntime().availableProcessors()
        return Executors.newFixedThreadPool(workers).use { pool ->
            val plugins =
                pool
                    .each(jars) { path ->
                        if (isPlugin(path)) path to fingerprint(path) else null
                    }
                    .filterNotNull()
                    .toMap()
            val checker = Path.of(PluginValidation::class.java.protectionDomain.codeSource.location.toURI())
            val inputs = pool.each(api + listOf(checker), ::fingerprint)
            // The same project library (e.g. ONNX) can be bundled with several plugins. Only the copy
            // selected by the launcher is on the class path. A change of it invalidates its consumers too.
            val shared = plugins.filterKeys { !it.name.startsWith("recommend4me-${it.parent.name}-") }
            val history = CheckedPlugins(data.resolve("plugin-checks.sha256"), inputs + shared.values)
            val results =
                pool.each(plugins.entries) { (jar, hash) ->
                    val check = !history.contains(hash)
                    val error = if (check) inspect(jar, loader) else null
                    InspectedJar(jar, hash, check, error)
                }
            val passed = results.filter { it.checked && it.error == null }.map { it.hash }
            if (passed.isNotEmpty()) history.remember(passed)
            results
        }
    }

    private fun inspect(jar: Path, loader: ClassLoader): IllegalStateException? =
        try {
            PluginLinkage(loader).check(jar)
            null
        } catch (e: IllegalStateException) {
            e
        } catch (e: IOException) {
            IllegalStateException("Cannot read $jar. ${e.message}", e)
        }

    private fun isPlugin(path: Path): Boolean =
        try {
            path.name.startsWith("recommend4me-") || JarFile(path.toFile(), false).use { it.getEntry(IMPORTS) != null }
        } catch (e: ZipException) {
            // Let the inspection of the folder report a damaged JAR to the user.
            log.log(System.Logger.Level.WARNING, "Invalid plugin archive $path", e)
            true
        }

    private fun <A, B> ExecutorService.each(items: Collection<A>, action: (A) -> B): List<B> =
        invokeAll(items.map { item -> Callable { action(item) } }).map {
            try {
                it.get()
            } catch (e: ExecutionException) {
                throw IllegalStateException(e.cause?.message, e)
            }
        }

    /** Hash bytes on every start, including locally rebuilt artifacts published under the same name. */
    private fun fingerprint(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (Files.isDirectory(path)) {
            // An exploded module during development. Include class names as well as contents.
            Files.walk(path).use { files ->
                files
                    .filter { it.name.endsWith(".class") }
                    .sorted()
                    .forEach {
                        digest.update(path.relativize(it).toString().toByteArray())
                        digest.update(Files.readAllBytes(it))
                    }
            }
        } else {
            Files.newInputStream(path).use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var count = input.read(buffer)
                while (count > 0) {
                    digest.update(buffer, 0, count)
                    count = input.read(buffer)
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest())
    }

    /** Successful pairs only. A missing, corrupt or unwritable history must never disable verification. */
    private class CheckedPlugins(private val path: Path, inputs: List<String>) {
        private val contract =
            HexFormat.of()
                .formatHex(
                    MessageDigest.getInstance("SHA-256")
                        .digest((Runtime.version().feature().toString() + inputs.joinToString("")).toByteArray())
                )
        private val known =
            try {
                if (Files.isRegularFile(path)) Files.readAllLines(path).filterTo(linkedSetOf()) { ROW.matches(it) }
                else linkedSetOf()
            } catch (e: IOException) {
                log.log(System.Logger.Level.WARNING, "Cannot read $path, checking plugins again", e)
                linkedSetOf<String>()
            }

        fun contains(hash: String) = "$contract $hash" in known

        fun remember(hashes: Collection<String>) {
            hashes.forEach { known.add("$contract $it") }
            try {
                Files.createDirectories(path.parent)
                val temp = Files.createTempFile(path.parent, "plugin-checks-", ".tmp")
                try {
                    Files.write(temp, known.toList().takeLast(HISTORY))
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } finally {
                    Files.deleteIfExists(temp)
                }
            } catch (e: IOException) {
                log.log(System.Logger.Level.WARNING, "Cannot save $path, will check plugins again at startup", e)
            }
        }

        private companion object {
            val ROW = Regex("[0-9a-f]{64} [0-9a-f]{64}")
            const val HISTORY = 4096
        }
    }
}

internal class InspectedJar(
    val path: Path,
    val hash: String,
    val checked: Boolean,
    val error: IllegalStateException?,
)
