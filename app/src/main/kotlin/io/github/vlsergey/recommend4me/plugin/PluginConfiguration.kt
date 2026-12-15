package io.github.vlsergey.recommend4me.plugin

import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.io.DefaultResourceLoader
import org.springframework.core.io.support.PathMatchingResourcePatternResolver

/**
 * THE CONFIGURATION EVERY PLUGIN CARRIES: the files `recommend4me/<name>.yaml` among its resources — of a site the
 * centres of its full-text vectors (`fulltext.FullTextCentreSettings`), a constant of the site computed by a tool —
 * read of every plugin at once as the application's configuration is, bound by its `@ConfigurationProperties` as
 * `application.yaml` is, below it: what the application's own or the user's personal configuration sets of the same
 * name stands. Of the class loader the application is given, the plugins' (`launcher.Launcher`).
 */
class PluginConfiguration : EnvironmentPostProcessor {
    override fun postProcessEnvironment(environment: ConfigurableEnvironment, application: SpringApplication) {
        val resources = PathMatchingResourcePatternResolver(application.resourceLoader ?: DefaultResourceLoader())
        val yaml = YamlPropertySourceLoader()
        resources
            .getResources(FILES)
            .sortedBy { it.url.toString() }
            .forEach { file ->
                yaml.load("plugin ${file.url}", file).forEach { environment.propertySources.addLast(it) }
            }
    }

    private companion object {
        /** The configuration files of every plugin. */
        const val FILES = "classpath*:recommend4me/*.yaml"
    }
}
