plugins {
    id("recommend4me.kotlin")
    `java-library`
    // What the plugins' tests of their graphs share: the memory of a run measured and checked (RunMemoryRecord)
    `java-test-fixtures`
}

dependencies {
    // The nets on the CPU or, asked for at launch, on an NVIDIA card: the GPU build runs on the CPU
    // too. The CUDA libraries its provider asks for are fetched by tools/fetch-cuda.ps1: a change of
    // this version may ask for another CUDA, named in that script
    api(libs.onnxruntime.gpu)
    // The products' library on the card, opened of the runtime's CUDA libraries ([CardSource])
    api(project(":libs:matrix"))
    compileOnly(platform(libs.spring.boot.bom))
    compileOnly(libs.spring.boot.autoconfigure)
    compileOnly(libs.slf4j.api)
    testFixturesImplementation(platform(libs.spring.boot.bom))
    testFixturesImplementation(libs.kotlin.test)
    // A plugin started in a context of Spring as the application starts it (PluginStart)
    testFixturesImplementation(libs.spring.boot.autoconfigure)
}

base.archivesName = "recommend4me-onnx"

// A process of its own for every class of tests: one breaks the card's context for the rest of its process on purpose
// (CardResetTest), and the card's tests after it in the same process would find no card
tasks.withType<Test>().configureEach { forkEvery = 1 }
