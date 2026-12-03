import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    id("recommend4me.addon")
    alias(libs.plugins.openapi.generator)
    // Wikidata's answers saved, of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    compileOnly(libs.jackson.kotlin)
    // Wikidata asked by the client of the sites the application gives (SiteClient): the application carries Spring's
    // web
    compileOnly(libs.spring.web)
    testImplementation(libs.spring.web)
    testImplementation(libs.jackson.kotlin)
    testImplementation(testFixtures(project(":plugin-api")))
}

// --- OpenAPI: what of Wikidata the plugin asks is described in api/wikidata.yaml, its client generated ---

val wikidataSpec = layout.projectDirectory.file("api/wikidata.yaml")
val generatedClientDir = layout.buildDirectory.dir("generated/wikidata")

val generateWikidataClient =
    tasks.register<GenerateTask>("generateWikidataClient") {
        // Spring's own interfaces of HTTP (@HttpExchange), made into a client of the application's RestClient: every
        // value of a query is encoded whole, a "+" of a searched text among them
        generatorName = "kotlin-spring"
        library = "spring-declarative-http-interface"
        remoteInputSpec = wikidataSpec.asFile.toURI().toString()
        inputs.file(wikidataSpec)
        // The generator's interface with the type of the body of the description added (contentType): Spring sends the
        // parameters of a form in the body only when the interface says it is a form's
        templateDir = layout.projectDirectory.dir("api/templates")
        inputs.dir(layout.projectDirectory.dir("api/templates"))
        outputDir = generatedClientDir
        apiPackage = "io.github.vlsergey.recommend4me.api.wikidata"
        modelPackage = "io.github.vlsergey.recommend4me.api.wikidata.model"
        cleanupOutput = true
        globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "false")
        configOptions =
            mapOf(
                "useSpringBoot3" to "true",
                "useTags" to "true",
                "documentationProvider" to "none",
                "annotationLibrary" to "none",
                "useBeanValidation" to "false",
                "useResponseEntity" to "false",
                "requestMappingMode" to "none",
                "serializationLibrary" to "jackson",
            )
    }

sourceSets { main { kotlin.srcDir(generatedClientDir.map { it.dir("src/main/kotlin") }) } }

tasks.named("compileKotlin") { dependsOn(generateWikidataClient) }
