package io.github.vlsergey.recommend4me.scenario

import io.cucumber.java.BeforeAll
import io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME
import io.cucumber.spring.CucumberContextConfiguration
import io.github.vlsergey.recommend4me.BaseTest
import io.github.vlsergey.recommend4me.TestDataFolder
import org.junit.platform.suite.api.ConfigurationParameter
import org.junit.platform.suite.api.IncludeEngines
import org.junit.platform.suite.api.SelectClasspathResource
import org.junit.platform.suite.api.Suite

/**
 * THE SCENARIOS OF THE APPLICATION WRITTEN IN GHERKIN (owner, 2026-11-30: "the scenario tests on cucumber"): every
 * `.feature` of `src/test/resources/features`, its steps those of the classes of this package — by the entity they are
 * of, as the application's —, run by JUnit Platform as every test is — a scenario tagged `@ci` in CI alone, as a class
 * tagged so.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.vlsergey.recommend4me.scenario")
class Scenarios

/**
 * The application the scenarios run in: the one of every test ([BaseTest]), started once in a process of the tests and
 * shared — a scenario reads what it wrote by keys of its own. Its data folder emptied before the first scenario, once
 * in a process, as before the first class of tests.
 */
@CucumberContextConfiguration class ScenarioApplication : BaseTest()

/** The data folder of the scenarios' application emptied before the first scenario, once in a process. */
object ScenarioData {
    @JvmStatic @BeforeAll fun cleaned() = TestDataFolder.clean(ScenarioApplication::class.java)
}
