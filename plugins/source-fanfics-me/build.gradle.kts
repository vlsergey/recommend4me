plugins {
    id("recommend4me.addon")
    // The pages of the site saved, of its own tests and of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    // The site asked by RestClient (SiteHttp): the application carries Spring's web
    compileOnly(libs.spring.web)
    testImplementation(libs.spring.web)
    testImplementation(testFixtures(project(":plugin-api")))
}
