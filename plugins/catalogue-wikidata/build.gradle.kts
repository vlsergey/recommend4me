plugins {
    id("recommend4me.addon")
    // Wikidata's answers saved, of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    compileOnly(libs.jackson.kotlin)
    // Wikidata asked by RestClient (SiteHttp): the application carries Spring's web
    compileOnly(libs.spring.web)
    testImplementation(libs.spring.web)
    testImplementation(libs.jackson.kotlin)
    testImplementation(testFixtures(project(":plugin-api")))
}
