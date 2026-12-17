package com.samares_engineering.omf.omf_example_plugin.test.suites.batches

import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp.T1_McpHandshakeAndRead
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp.T2_McpEditModel
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp.T3_McpBearerToken
import com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp.T4_McpStereotypesRelationshipsDiagrams
import com.samares_engineering.omf.omf_test_framework.templates.batches.ATestBatchLocal
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Functional tests of the MCP server feature, run over HTTP against the loaded local test project. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    T1_McpHandshakeAndRead::class,
    T2_McpEditModel::class,
    T3_McpBearerToken::class,
    T4_McpStereotypesRelationshipsDiagrams::class,
)
class LocalMcpBatch : ATestBatchLocal() {
    override fun initVariable() {
        initZipProject = "init_publicFeatures_Test.mdzip"
        oracleZipProject = "oracle_publicFeatures_Test.mdzip"
    }
}
