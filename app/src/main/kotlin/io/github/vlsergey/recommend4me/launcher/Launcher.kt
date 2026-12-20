@file:NotForTests

package io.github.vlsergey.recommend4me.launcher

import io.github.vlsergey.recommend4me.Application
import io.github.vlsergey.recommend4me.access.AccessSettings
import io.github.vlsergey.recommend4me.access.Addresses
import io.github.vlsergey.recommend4me.access.Guard
import io.github.vlsergey.recommend4me.access.Network
import io.github.vlsergey.recommend4me.backup.StartupBackup
import io.github.vlsergey.recommend4me.linkage.PluginSelection
import io.github.vlsergey.recommend4me.linkage.StartupWeb
import io.github.vlsergey.recommend4me.matrix.CardHealth
import io.github.vlsergey.recommend4me.optim.Lbfgs
import io.github.vlsergey.recommend4me.source.Source
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import org.slf4j.LoggerFactory
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.context.ApplicationListener
import org.springframework.core.env.SimpleCommandLinePropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.DefaultResourceLoader
import org.springframework.core.io.FileSystemResource

private val log = LoggerFactory.getLogger("io.github.vlsergey.recommend4me.launcher.Launcher")

/**
 * Starts the application with its plugins.
 *
 * A PLUGIN IS A FOLDER OF JARS in a plugins folder: the plugin's own jar and the libraries it needs beyond the
 * application's. Every jar of every plugin goes into ONE class loader above the application's — one, so that two
 * plugins sharing a library with native code (ONNX Runtime) load it once; a jar of a name met before (the same library
 * in two plugins, or one the application has already) is left out. Spring is started with that loader, and finds the
 * plugins' auto-configurations.
 *
 * The plugins folders: `recommend4me.plugin-dirs` (separated as a class path), or `plugins` beside the application's
 * `lib`.
 */
fun main(args: Array<String>) {
    val dataDir = System.getProperty("recommend4me.data-dir") ?: defaultDataDir().toString()
    System.setProperty("recommend4me.data-dir", dataDir)
    // The personal configuration: what this machine is opened to, and anything else
    if (System.getProperty("spring.config.additional-location") == null) {
        System.setProperty(
            "spring.config.additional-location",
            "optional:file:${Path.of(dataDir).resolve("application.yaml")}",
        )
    }

    // The Firefox extension, loaded by the browser from its manifest.json on this disk
    if (System.getProperty("recommend4me.extension-dir") == null) {
        installed("extension")?.let { System.setProperty("recommend4me.extension-dir", it.toString()) }
    }

    val data = Path.of(dataDir)
    val env = StandardEnvironment()
    env.propertySources.addFirst(SimpleCommandLinePropertySource(*args))
    val config = FileSystemResource(data.resolve("application.yaml"))
    if (config.exists()) YamlPropertySourceLoader().load("personal", config).forEach(env.propertySources::addLast)
    val settings = AccessSettings(env)
    val addresses = Addresses(settings.networks.map(::Network))
    val port = env.getProperty("server.port", "8095").toInt()
    StartupWeb(addresses::allowed, Guard(settings)::ours).use { web ->
        val listeners = listOf(InetAddress.getByName("127.0.0.1"), InetAddress.getByName("::1")) + addresses.own()
        listeners.distinct().forEach { web.listen(it, port) }
        log.info("Startup status on http://localhost:{}/", port)
        startup = web
        try {
            launch(args, data, web)
        } finally {
            startup = null
        }
    }
}

@Volatile private var startup: StartupWeb? = null

internal fun openingDatabase(name: String) {
    startup?.stage("database", name)
}

internal fun handOverPort() {
    startup?.close()
    startup = null
}

private fun launch(args: Array<String>, data: Path, web: StartupWeb) {
    val parent = Thread.currentThread().contextClassLoader
    val api =
        listOf(Source::class.java, CardHealth::class.java, Lbfgs::class.java).map {
            Path.of(it.protectionDomain.codeSource.location.toURI())
        }
    val provided = System.getProperty("java.class.path").split(File.pathSeparator).map { Path.of(it).name }.toSet()
    val loader =
        PluginSelection(data, api, parent, provided).select(pluginJars()) {
            log.warn("Waiting for a decision on {} at the startup page. {}", it.plugin, it.details)
            web.ask(it).join()
        } ?: return
    web.stage("context")
    Thread.currentThread().contextClassLoader = loader
    SpringApplication(Application::class.java)
        .apply {
            setResourceLoader(DefaultResourceLoader(loader))
            // Before the databases are opened
            addListeners(
                object : ApplicationListener<ApplicationEnvironmentPreparedEvent> {
                    override fun onApplicationEvent(event: ApplicationEnvironmentPreparedEvent) {
                        web.stage("backup")
                        StartupBackup().onApplicationEvent(event)
                        web.stage("context")
                    }
                }
            )
        }
        .run(*args)
}

/** %LOCALAPPDATA%\recommend4me on Windows, ~/.local/share/recommend4me elsewhere. */
fun defaultDataDir(): Path =
    Path.of(System.getenv("LOCALAPPDATA") ?: (System.getProperty("user.home") + "/.local/share"), "recommend4me")

private fun pluginJars(): List<Path> {
    val dirs =
        System.getProperty("recommend4me.plugin-dirs")
            ?.split(File.pathSeparator)
            ?.filter { it.isNotBlank() }
            ?.map { Path.of(it) } ?: listOfNotNull(installedPlugins())
    val jars = ArrayList<Path>()
    dirs
        .filter { it.isDirectory() }
        .forEach { dir ->
            dir.listDirectoryEntries()
                .filter { it.isDirectory() }
                .sortedBy { it.name }
                .forEach { plugin ->
                    val own = plugin.listDirectoryEntries().filter { it.extension == "jar" }.sortedBy { it.name }
                    log.info("plugin {} from {}: {} jars", plugin.name, dir, own.size)
                    jars.addAll(own)
                }
        }
    return jars
}

/** `plugins` beside the folder of the application's own jar (`lib`); null when run from a build. */
private fun installedPlugins(): Path? = installed("plugins")

/** A folder of the installed application, beside `lib`; null when run from a build or when it is missing. */
private fun installed(name: String): Path? {
    val location = Path.of(Application::class.java.protectionDomain.codeSource.location.toURI())
    if (!Files.isRegularFile(location)) return null
    return location.parent?.parent?.resolve(name)?.takeIf { it.isDirectory() }
}
