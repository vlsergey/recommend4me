plugins {
    id("recommend4me.addon")
    // The pages of the site saved, of its own tests and of the scenarios of the application
    `java-test-fixtures`
}

dependencies {
    testImplementation(testFixtures(project(":plugin-api")))
}
