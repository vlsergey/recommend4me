plugins { id("recommend4me.kotlin") }

base.archivesName = "recommend4me-plugin-check"

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.jackson.kotlin)
}
