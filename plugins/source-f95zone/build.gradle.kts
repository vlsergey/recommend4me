plugins {
    id("recommend4me.addon")
    // The pages of the site saved, of its own tests and of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    compileOnly(libs.jackson.kotlin)
    // The site asked by the application's RestClient (SiteClient): the application carries Spring's web
    compileOnly(libs.spring.web)
    testImplementation(libs.spring.web)
    testImplementation(libs.jackson.kotlin)
    testImplementation(testFixtures(project(":plugin-api")))
    // The plugin's own tables in a database of memory
    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.h2)
    testImplementation(libs.jooq)
}
