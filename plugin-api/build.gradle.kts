plugins {
    id("recommend4me.kotlin")
    `java-library`
    `java-test-fixtures`
}

dependencies {
    api(project(":libs:matrix"))
    // The optimiser the scorers and the suggesters fit their weights with
    api(project(":libs:optim"))
    api(libs.jooq)
    // The pages the sources read, and the helpers of PageText
    api(libs.jsoup)
    // How a plugin asks a site by the application's RestClient (SiteHttp.kt): the application carries Spring's web, the
    // plugins compile against it
    compileOnly(platform(libs.spring.boot.bom))
    compileOnly(libs.spring.web)
    // The log a long work tells its progress in (LoggedProgress): the application carries the logger
    compileOnly(libs.slf4j.api)

    // The check of a plugin's translations reads its JSON files
    testFixturesImplementation(platform(libs.spring.boot.bom))
    testFixturesImplementation(libs.jackson.kotlin)
}

base.archivesName = "recommend4me-plugin-api"
