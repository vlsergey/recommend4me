plugins {
    id("recommend4me.addon")
}

dependencies {
    compileOnly(libs.jackson.kotlin)
    testImplementation(libs.jackson.kotlin)
    testImplementation(testFixtures(project(":plugin-api")))
    // The plugin's own tables in a database of memory
    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.h2)
    testImplementation(libs.jooq)
}
