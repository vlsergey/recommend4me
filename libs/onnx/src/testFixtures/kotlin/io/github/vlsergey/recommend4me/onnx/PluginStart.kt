package io.github.vlsergey.recommend4me.onnx

import java.nio.file.Path
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.context.annotation.ImportCandidates
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.core.env.MapPropertySource

/**
 * A PLUGIN STARTED AS THE APPLICATION STARTS IT: a context of Spring of every auto-configuration of recommend4me its
 * jars declare (`META-INF/spring/…AutoConfiguration.imports`) — the plugin's own and the ONNX runtime's —, its models
 * read of [models], the small ones the test wrote there ([TinyModels]), on the processor. The beans are the plugin's as
 * the application is given them; the test closes the context.
 */
object PluginStart {
    fun of(models: Path): ConfigurableApplicationContext {
        val loader = PluginStart::class.java.classLoader
        val context = AnnotationConfigApplicationContext()
        context.environment.propertySources.addFirst(
            MapPropertySource(
                "models",
                mapOf("recommend4me.data-dir" to models.toString(), "recommend4me.models-dir" to models.toString()),
            )
        )
        ImportCandidates.load(AutoConfiguration::class.java, loader)
            .filter { it.startsWith(OWN) }
            .forEach { context.register(Class.forName(it, true, loader)) }
        context.refresh()
        return context
    }

    private const val OWN = "io.github.vlsergey.recommend4me."
}
