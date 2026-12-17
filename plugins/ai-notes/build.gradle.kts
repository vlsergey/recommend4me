import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

/*
 * THE NOTES AND THE DECISIONS OF THE AI AGENTS (docs/tagging.md): an optional feature, not every user's — a plugin with
 * a database of its own, its own API and a tab of the screen of a work.
 */
plugins {
    id("recommend4me.addon")
    alias(libs.plugins.jooq.codegen)
    alias(libs.plugins.openapi.generator)
}

dependencies {
    // Its API served by the application's Spring MVC, its JSON read and written by the application's Jackson
    compileOnly(libs.spring.boot.starter.webmvc)
    compileOnly(libs.jackson.kotlin)

    jooqCodegen(platform(libs.spring.boot.bom))
    jooqCodegen(libs.h2)

    testImplementation(testFixtures(project(":plugin-api")))
}

// --- jOOQ: the classes of the tables of its database, generated from its migrations ---

val migrations = layout.projectDirectory.dir("src/main/resources/db/agents")

/** H2 itself reads the schema: an empty database in memory running every migration in order as it opens. */
val h2 =
    migrations.asFile
        .listFiles { f -> f.name.matches(Regex("V\\d+__.*\\.sql")) }!!
        .sortedBy { it.name.substringAfter('V').substringBefore("__").toInt() }
        .joinToString("\\;") { "RUNSCRIPT FROM '${it.absolutePath.replace('\\', '/')}' CHARSET 'UTF-8'" }
        .let { "jdbc:h2:mem:jooq_agents;INIT=$it" }

jooq {
    configuration {
        jdbc {
            driver = "org.h2.Driver"
            url = h2
        }
        generator {
            name = "org.jooq.codegen.KotlinGenerator"
            database {
                name = "org.jooq.meta.h2.H2Database"
                inputSchema = "PUBLIC"
                excludes = "flyway_schema_history"
                forcedTypes {
                    forcedType {
                        name = "INSTANT"
                        // The pattern is read with COMMENTS on: a plain space is no space
                        includeTypes = "(?i:TIMESTAMP(\\(\\d\\))?\\ WITH\\ TIME\\ ZONE)"
                    }
                }
            }
            generate {
                isRecords = true
                isPojos = false
                isDaos = false
                isJavaTimeTypes = true
                isKotlinNotNullRecordAttributes = false
            }
            target {
                packageName = "io.github.vlsergey.recommend4me.database.agents"
                directory = layout.buildDirectory.dir("generated/jooq").get().asFile.absolutePath
            }
        }
    }
}

tasks.matching { it.name.startsWith("jooqCodegen") }.configureEach { inputs.dir(migrations) }

// --- OpenAPI: its API described in api/openapi.yaml, the interfaces of its controllers generated ---

val openApiSpec = layout.projectDirectory.file("api/openapi.yaml")
val generatedApiDir = layout.buildDirectory.dir("generated/openapi")

val generateApi =
    tasks.register<GenerateTask>("generateApi") {
        generatorName = "kotlin-spring"
        remoteInputSpec = openApiSpec.asFile.toURI().toString()
        inputs.file(openApiSpec)
        outputDir = generatedApiDir
        apiPackage = "io.github.vlsergey.recommend4me.api.ainotes"
        modelPackage = "io.github.vlsergey.recommend4me.api.ainotes.model"
        cleanupOutput = true
        globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "false")
        configOptions =
            mapOf(
                "interfaceOnly" to "true",
                "skipDefaultInterface" to "true",
                "useSpringBoot3" to "true",
                "useTags" to "true",
                "documentationProvider" to "none",
                "annotationLibrary" to "none",
                "useBeanValidation" to "false",
                "enumPropertyNaming" to "UPPERCASE",
                "serializationLibrary" to "jackson",
                // A property not required is left out when it has no value, as the application's own API writes it
                "additionalModelTypeAnnotations" to
                    "@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)",
            )
    }

sourceSets {
    main {
        kotlin.srcDir(generatedApiDir.map { it.dir("src/main/kotlin") })
        kotlin.srcDir(layout.buildDirectory.dir("generated/jooq"))
    }
}

tasks.named("compileKotlin") { dependsOn(generateApi, "jooqCodegen") }
