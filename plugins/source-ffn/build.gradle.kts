plugins {
    id("recommend4me.addon")
    // The pages of the site saved, of its own tests and of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    // The migrations of the source's file written in code (db/ffn): the application's Flyway runs them
    compileOnly(libs.flyway.core)
    testImplementation(testFixtures(project(":plugin-api")))
    // The plugin's own table of the fandoms in a database of memory
    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.h2)
}
