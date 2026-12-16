package com.samares_engineering.omf.omf_example_plugin.test.suites.batches

import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes.T1_ActionKeyStroke
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes.T2_StateActionLiveSelection
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes.T3_ProjectOptionListener
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes.T4_NotificationBeforeMainFrame
import com.samares_engineering.omf.omf_test_framework.templates.batches.ATestBatch
import org.junit.runner.RunWith
import org.junit.runners.Suite

/**
 * OMF framework behaviour that used to fail silently. Needs no project: each test creates and closes its own.
 * Run it alone with `./gradlew runTestsNoLog -PtestBatches=FrameworkFixesBatch`.
 */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    T1_ActionKeyStroke::class,
    T2_StateActionLiveSelection::class,
    T3_ProjectOptionListener::class,
    T4_NotificationBeforeMainFrame::class,
)
class FrameworkFixesBatch : ATestBatch() {
    override fun initVariable() = Unit
    override fun startBatch() = Unit
    override fun endBatch(shallSaveModel: Boolean) = Unit
}
