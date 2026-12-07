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
 * reached written to build/uncalled-methods.txt — but the classes of the card's work (OnCard), which no test without a
 * card reaches and the methods only they call, the classes of the package of the migrations of the databases (`db`,
 * owner, 2026-12-03: they run on an older database alone, never on one a test makes of the schema; told by the package
 * alone, what a migration needs of the application's kept there as a copy of its own), what Kotlin writes of a data
 * class of its own (its components, its copy), and the static initializer of a class that makes its log alone, run the
 * first time it logs: either a scenario no test makes, or dead. Run after every module's
 * tests, every one of them asked for: `gradlew test uncalledMethods -PallTests --continue` (CI sets CI for -PallTests).
 * Brought to nought (2026-12-03), it fails the build by any method of the list once every test ran — in CI, or of
 * -PallTests; of some tests alone it lists what they did not call and fails nothing.
 */
evaluationDependsOnChildren()

val modules = subprojects.filter { it.plugins.hasPlugin("jacoco") }

/** The report of what the tests called, as one: what [uncalledMethods] reads. */
val callsReport = layout.buildDirectory.file("reports/jacoco/testsCalls.xml")

/** The classes of the generated code: none of it is the application's to call. */
val generated = listOf("io/github/vlsergey/recommend4me/database/*/**", "io/github/vlsergey/recommend4me/api/**")

val testsCalls =
    tasks.register<JacocoReport>("testsCalls") {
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

/**
 * The annotations of a class no test reaches: of the video card's work (OnCard, libs/matrix), which no test without a
 * card reaches; of what no test can run (NotForTests: the launcher, the stop).
 */
val unreachedMarks =
    listOf("Lio/github/vlsergey/recommend4me/matrix/OnCard;", "Lio/github/vlsergey/recommend4me/launcher/NotForTests;")

/** The package of the migrations of the databases, the application's (`db/<kind>`) and the plugins' (`db/<plugin>`). */
val MIGRATIONS = "db/"

/** An accessor of a property: what Jackson calls of a class kept as JSON. */
val accessor = Regex("(get|set|is)[A-Z].*")

/** Whether every test runs: in CI (GitHub sets CI), or asked for by -PallTests — the list of the uncalled is whole. */
val everyTest = System.getenv("CI") != null || hasProperty("allTests")

tasks.register("uncalledMethods") {
    description = "Every method of the application's packages no test calls, written to build/uncalled-methods.txt"
    dependsOn(testsCalls)
    // The classes kept as JSON, as deadMethods finds them: their accessors are Jackson's to call
    dependsOn("deadMethods")
    val json = layout.buildDirectory.file("stored-as-json.txt")
    val logs = layout.buildDirectory.file("log-only-initializers.txt")
    val card = layout.buildDirectory.file("card-only-methods.txt")
    val report = callsReport
    val out = layout.buildDirectory.file("uncalled-methods.txt")
    val classes = modules.map { m -> m.the<SourceSetContainer>()["main"].output.classesDirs }
    inputs.file(report)
    inputs.file(json)
    inputs.file(logs)
    inputs.file(card)
    outputs.file(out)
    doLast {
        val keptAsJson = json.get().asFile.readLines().filter { it.isNotBlank() }.toSet()
        val logOnly = logs.get().asFile.readLines().filter { it.isNotBlank() }.toSet()
        val cardOnly = card.get().asFile.readLines().filter { it.isNotBlank() }.toSet()
        // The classes of the card's work and of what no test can run, and every class nested in them: their own file
        // names the annotation
        val annotated =
            classes
                .flatMap { dirs -> dirs.files.filter { it.isDirectory } }
                .flatMap { dir ->
                    dir.walk()
                        .filter { it.isFile && it.extension == "class" }
                        .filter { file -> String(file.readBytes(), Charsets.ISO_8859_1).let { b -> unreachedMarks.any { it in b } } }
                        .map { it.relativeTo(dir).invariantSeparatorsPath.removeSuffix(".class") }
                }
                .toSet()
        fun unreached(name: String): Boolean =
            generateSequence(name) { n -> n.substringBeforeLast('$', "").takeIf { it.isNotEmpty() } }.any {
                it in annotated
            }
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        // The report names JaCoCo's DTD, not to be fetched
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        val doc = factory.newDocumentBuilder().parse(report.get().asFile)
        val uncalled = ArrayList<String>()
        val reported = doc.getElementsByTagName("class")
        for (c in 0 until reported.length) {
            val cls = reported.item(c) as org.w3c.dom.Element
            // What no test reaches - the card's work, the launcher -; a migration, which runs on an older database alone
            val name = cls.getAttribute("name")
            if (unreached(name) || name.startsWith(MIGRATIONS)) continue
            val methods = cls.getElementsByTagName("method")
            for (m in 0 until methods.length) {
                val method = methods.item(m) as org.w3c.dom.Element
                val counters = method.getElementsByTagName("counter")
                val called =
                    (0 until counters.length)
                        .map { counters.item(it) as org.w3c.dom.Element }
                        .first { it.getAttribute("type") == "METHOD" }
                        .getAttribute("covered") != "0"
                // What Kotlin writes of a data class of its own — its components and its copy — is no method of ours
                val dataOwn = method.getAttribute("name").let { it.startsWith("component") || it.startsWith("copy") }
                // What Jackson reads and calls of a class kept as JSON (StoredAsJson): its accessors, its constructor
                val jsonOwn =
                    cls.getAttribute("name") in keptAsJson &&
                        method.getAttribute("name").let { it == "<init>" || accessor.matches(it) }
                // A static initializer making the class's log alone: run the first time it logs, no method of ours
                val logOwn = method.getAttribute("name") == "<clinit>" && cls.getAttribute("name") in logOnly
                // A method only the card's work calls, which runs where it runs alone
                val cardOwn = "$name.${method.getAttribute("name")}${method.getAttribute("desc")}" in cardOnly
                if (!called && !dataOwn && !jsonOwn && !logOwn && !cardOwn)
                    uncalled +=
                        "${cls.getAttribute("name").replace('/', '.')}.${method.getAttribute("name")}${method.getAttribute("desc")}"
            }
        }
        out.get().asFile.writeText(uncalled.sorted().joinToString("\n", postfix = "\n"))
        logger.lifecycle("{} methods no test calls: {}", uncalled.size, out.get().asFile)
        if (everyTest && uncalled.isNotEmpty())
            throw GradleException(
                "${uncalled.size} methods no test calls (${out.get().asFile}): a scenario of each, or it goes"
            )
    }
}

/*
 * THE METHODS NO CODE CALLS (owner, 2026-12-03: "a check of the dead code in the chain of the CI"): of every module's
 * compiled classes, those of no call, no handle and no override, read by DeadMethods — written to
 * build/dead-methods.txt, and the build failed by any: dead code is removed, never kept.
 */
tasks.register("deadMethods") {
    description = "Every method of the application's packages no code calls, written to build/dead-methods.txt; fails by any"
    group = "verification"
    val main = modules.map { m -> m.the<SourceSetContainer>()["main"] }
    main.forEach { dependsOn(it.output) }
    val classes = files(main.map { it.output.classesDirs })
    // The tests' calls count as calls: their classes read too, as the tests' fixtures'
    val tested = modules.flatMap { m -> m.the<SourceSetContainer>().filter { it.name != "main" } }
    tested.forEach { dependsOn(it.output) }
    val testClasses = files(tested.map { it.output.classesDirs })
    // The libraries' supertypes read of what the modules run with, as each module writes it
    val runs = modules.map { m -> m.tasks.named("runClasspath") }
    runs.forEach { dependsOn(it) }
    val libraries = files(runs.map { r -> r.map { it.outputs.files.singleFile } })
    val out = layout.buildDirectory.file("dead-methods.txt")
    // What nothing outside reads, told apart: a property to make private
    val inner = layout.buildDirectory.file("read-through-field.txt")
    // The classes kept as JSON, what the report of the methods no test calls leaves the accessors of
    val json = layout.buildDirectory.file("stored-as-json.txt")
    // The classes whose static initializer makes their log alone, what that report leaves out too
    val logs = layout.buildDirectory.file("log-only-initializers.txt")
    // The methods only the card's work calls: that report leaves them out as it leaves the card's work
    val card = layout.buildDirectory.file("card-only-methods.txt")
    inputs.files(classes)
    inputs.files(testClasses)
    inputs.files(libraries)
    outputs.file(out)
    outputs.file(inner)
    outputs.file(json)
    outputs.file(logs)
    outputs.file(card)
    doLast {
        // The generated: jOOQ's of every kind of database, in a package of its own under database, and OpenAPI's
        val jooq = "io/github/vlsergey/recommend4me/database/"
        val api = "io/github/vlsergey/recommend4me/api/"
        val check =
            DeadMethods(classes.files, testClasses.files, libraries.files.flatMap { f -> f.readLines().map(::File) }) {
                name ->
                name.startsWith(api) || (name.startsWith(jooq) && '/' in name.removePrefix(jooq))
            }
        val dead = check.find()
        out.get().asFile.writeText(dead.joinToString("\n", postfix = "\n"))
        json.get().asFile.writeText(check.storedAsJson.sorted().joinToString("\n", postfix = "\n"))
        logs.get().asFile.writeText(check.logOnly.sorted().joinToString("\n", postfix = "\n"))
        card.get().asFile.writeText(check.cardOnly.sorted().joinToString("\n", postfix = "\n"))
        inner.get().asFile.writeText(check.readThroughField.joinToString("\n", postfix = "\n"))
        if (dead.isNotEmpty())
            throw GradleException("${dead.size} methods no code calls (${out.get().asFile}):\n" + dead.joinToString("\n"))
        logger.lifecycle("No method of the application is dead")
    }
}

/*
 * THE MINUTE OF THE LOCAL TESTS (AGENTS.md; user, 2026-12-07: "a check that the tests run no more than a minute, so that
 * the long tests are not forgotten to be sent to GitHub"): of a local build — not CI, not -PallTests, which run every
 * test asked for — the time some module's tests ran, the modules' runs side by side counted once and the waits between
 * them not at all, is a minute at most. Past it the build fails, naming the slowest suites of the run: each tagged "ci"
 * (a feature's @ci, a class's @Tag("ci")) to run in CI alone, or made faster.
 */
val localMinuteMillis = 60_000L

/** Of every module's tests run in this build, when they began and ended, and where they wrote their results. */
class TestRun(val began: Long, val ended: Long, val results: File)

val testRuns = java.util.concurrent.ConcurrentLinkedQueue<TestRun>()

val localTestsMinute =
    tasks.register("localTestsMinute") {
        description = "Fails a local build whose tests ran more than a minute, naming the slowest suites"
        onlyIf { !everyTest && testRuns.isNotEmpty() }
        doLast {
            // The time some tests ran: the runs ordered by their beginnings, every overlap counted once
            var ran = 0L
            var end = Long.MIN_VALUE
            testRuns.sortedBy { it.began }.forEach { r ->
                if (r.ended > end) ran += r.ended - maxOf(r.began, end)
                end = maxOf(end, r.ended)
            }
            logger.lifecycle("The local tests ran ${ran / 1000} s of ${localMinuteMillis / 1000} s")
            if (ran <= localMinuteMillis) return@doLast
            val suite = Regex("""<testsuite name="([^"]*)"[^>]*? time="([\d.]+)"""")
            val slowest =
                testRuns
                    .flatMap { r ->
                        r.results.listFiles { f -> f.name.endsWith(".xml") && f.lastModified() >= r.began }.orEmpty()
                            .mapNotNull { f -> suite.find(f.useLines { it.take(3).joinToString(" ") }) }
                    }
                    .map { it.groupValues[2].toDouble() to it.groupValues[1] }
                    .sortedByDescending { it.first }
                    .take(15)
            throw GradleException(
                "The local tests ran ${ran / 1000} s, more than a minute: tag the slowest \"ci\" (@ci of a feature, " +
                    "@Tag(\"ci\") of a class) or make them faster:\n" +
                    slowest.joinToString("\n") { (time, name) -> "%6.1f s  %s".format(time, name) }
            )
        }
    }

subprojects {
    tasks.withType<Test>().configureEach {
        finalizedBy(localTestsMinute)
        val results = reports.junitXml.outputLocation
        var began = 0L
        doFirst { began = System.currentTimeMillis() }
        doLast { testRuns += TestRun(began, System.currentTimeMillis(), results.get().asFile) }
    }
}
