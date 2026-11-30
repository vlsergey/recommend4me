// Every module configures itself through the conventions of build-logic. Loaded here once, not applied: every
// module reads the conventions' plugins (Kotlin, detekt, Spotless) of one class loader — a module with plugins of
// its own (the app's jOOQ and OpenAPI) loaded them again in a loader of its own, and their shared services clashed
plugins {
    id("recommend4me.kotlin") apply false
    jacoco
}

/*
 * THE METHODS NO TEST CALLS (owner, 2026-11-30: "a list of every method called while the tests run, checked that there
 * is none uncalled"): what JaCoCo's agent wrote of every module's tests, read as one — the classes of the application's
 * packages but the generated ones (jOOQ's of every kind of database, OpenAPI's) — and every method of them no test
 * reached written to build/uncalled-methods.txt: either a scenario no test makes, or dead. Run after every module's
 * tests, every one of them asked for: `gradlew test uncalledMethods -PallTests --continue` (CI sets CI for -PallTests).
 */
evaluationDependsOnChildren()

val modules = subprojects.filter { it.plugins.hasPlugin("jacoco") }

/** The report of what the tests called, as one: what [uncalledMethods] reads. */
val callsReport = layout.buildDirectory.file("reports/jacoco/testsCalls.xml")

/** The classes of the generated code: none of it is the application's to call. */
val generated = listOf("io/github/vlsergey/recommend4me/database/*/**", "io/github/vlsergey/recommend4me/api/**")

val testsCalls by
    tasks.registering(JacocoReport::class) {
        description = "What every module's tests called, as one report"
        // After every module's tests, whether they passed or not (`gradlew test uncalledMethods --continue`): what
        // they called is what they called
        modules.forEach { m -> mustRunAfter(m.tasks.withType<Test>()) }
        executionData.setFrom(
            modules.map { m -> m.fileTree(m.layout.buildDirectory.dir("jacoco")) { include("*.exec") } }
        )
        classDirectories.setFrom(
            modules.map { m ->
                m.the<SourceSetContainer>()["main"].output.classesDirs.asFileTree.matching { exclude(generated) }
            }
        )
        sourceDirectories.setFrom(modules.map { m -> m.the<SourceSetContainer>()["main"].allSource.srcDirs })
        reports {
            xml.required = true
            xml.outputLocation = callsReport
            html.required = false
            csv.required = false
        }
    }

tasks.register("uncalledMethods") {
    description = "Every method of the application's packages no test calls, written to build/uncalled-methods.txt"
    dependsOn(testsCalls)
    val report = callsReport
    val out = layout.buildDirectory.file("uncalled-methods.txt")
    inputs.file(report)
    outputs.file(out)
    doLast {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        // The report names JaCoCo's DTD, not to be fetched
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        val doc = factory.newDocumentBuilder().parse(report.get().asFile)
        val uncalled = ArrayList<String>()
        val classes = doc.getElementsByTagName("class")
        for (c in 0 until classes.length) {
            val cls = classes.item(c) as org.w3c.dom.Element
            val methods = cls.getElementsByTagName("method")
            for (m in 0 until methods.length) {
                val method = methods.item(m) as org.w3c.dom.Element
                val counters = method.getElementsByTagName("counter")
                val called =
                    (0 until counters.length)
                        .map { counters.item(it) as org.w3c.dom.Element }
                        .first { it.getAttribute("type") == "METHOD" }
                        .getAttribute("covered") != "0"
                if (!called)
                    uncalled +=
                        "${cls.getAttribute("name").replace('/', '.')}.${method.getAttribute("name")}${method.getAttribute("desc")}"
            }
        }
        out.get().asFile.writeText(uncalled.sorted().joinToString("\n", postfix = "\n"))
        logger.lifecycle("{} methods no test calls: {}", uncalled.size, out.get().asFile)
    }
}
