package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.samares_engineering.omf.omf_example_plugin.OMFExamplePlugin
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerRunner
import com.samares_engineering.omf.omf_test_framework.templates.AbstractTestCase
import com.samares_engineering.omf.omf_test_framework.utils.TestHelper
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.swing.SwingUtilities

/**
 * Base class for MCP functional tests. The framework normally runs `testAction()` inside a MagicDraw session, which
 * would make every MCP write tool refuse to run ("another session is already open"), so `test()` is overridden to
 * run the action outside any session. Tests talk to the server exactly like an external agent: over HTTP.
 */
abstract class AMcpTestCase : AbstractTestCase() {

    protected lateinit var runner: McpServerRunner
    protected lateinit var client: McpTestClient

    override fun initOptions() {}
    override fun reInitEnvOptions() {}

    @Test
    override fun test() {
        assertFalse("MCP tests must not run on the EDT: tool bodies are dispatched to it", SwingUtilities.isEventDispatchThread())
        closeSession()
        runner = mcpRunner()
        client = McpTestClient(runner.url())
        testAction()
        verifyResults()
    }

    /** The MCP feature of the plugin under test, started if the MagicDraw startup hook did not fire (command-line mode). */
    private fun mcpRunner(): McpServerRunner {
        val plugin = TestHelper.findTestedPluginInstance(OMFExamplePlugin::class.java)
        val feature = plugin.getFeatureByName(McpServerFeature.NAME)
            .orElseThrow { AssertionError("Feature '${McpServerFeature.NAME}' is not registered in the plugin under test") }
            as McpServerFeature
        val runner = feature.runner
        if (!runner.isRunning()) runner.start(feature.getEnvOptionsHelper().port, "")
        assertTrue("The MCP server did not start", runner.isRunning())
        return runner
    }

    protected fun handshake() {
        val response = client.initialize()
        assertEquals("initialize must succeed: ${response.body()}", 200, response.statusCode())
        assertNotNull("initialize must return an Mcp-Session-Id header", client.sessionId)
    }
}

/** Handshake, tool discovery and read tools against the loaded init project. */
class T1_McpHandshakeAndRead : AMcpTestCase() {

    override fun initVariables() {
        name = "[MCP] Handshake, tools/list and read tools"
        testCaseID = "T1_McpHandshakeAndRead"
        testPackageName = "2.Create a block in a single user action"
        setOracleNeeded(false)
    }

    override fun testAction() {
        handshake()
        val tools = client.listToolNames()
        listOf("get_status", "get_root", "get_element", "get_children", "find_elements", "create_element", "update_element", "delete_element", "undo", "get_env_options", "set_env_option", "list_omf_features", "open_project", "close_project")
            .forEach { assertTrue("tools/list must contain $it, got $tools", it in tools) }

        val status = client.callTool("get_status")
        assertFalse(status.text, status.isError)
        assertEquals(true, status.json.getValue("projectOpen").jsonPrimitive.booleanOrNull)
        assertEquals(initProject.name, status.json.getValue("projectName").jsonPrimitive.content)

        val root = client.callTool("get_root")
        assertEquals(initProject.primaryModel.id, root.json.getValue("id").jsonPrimitive.content)

        val children = client.callTool("get_children", """{"id":"${initProject.primaryModel.id}","limit":10}""")
        assertTrue("root must own elements", children.json.getValue("total").jsonPrimitive.int > 0)
        assertTrue("page must respect limit", children.json.getValue("items").jsonArray.size <= 10)

        val found = client.callTool("find_elements", """{"metaclass":"Package","name":"${testPackageName}"}""")
        assertFalse(found.text, found.isError)
        val names = found.json.getValue("items").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        assertTrue("find_elements must find the test package, got $names", testPackageName in names)

        val bogus = client.callTool("get_element", """{"id":"no-such-id"}""")
        assertTrue("unknown id must be reported as a tool error", bogus.isError)
    }

    override fun verifyResults() {}
}

/** Create, update, read back and delete elements through the write tools; checks the live model after each step. */
class T2_McpEditModel : AMcpTestCase() {

    override fun initVariables() {
        name = "[MCP] create_element / update_element / delete_element"
        testCaseID = "T2_McpEditModel"
        testPackageName = "2.Create a block in a single user action"
        setOracleNeeded(false)
    }

    override fun testAction() {
        handshake()
        val owner = findTestPackage()

        val pkg = client.callTool("create_element", """{"type":"Package","ownerId":"${owner.id}","name":"MCP Test"}""")
        assertFalse(pkg.text, pkg.isError)
        val pkgId = pkg.json.getValue("id").jsonPrimitive.content
        assertEquals("MCP Test", (initProject.getElementByID(pkgId) as NamedElement).name)

        val block = client.callTool("create_element", """{"type":"Block","ownerId":"$pkgId","name":"McpBlock"}""")
        assertFalse(block.text, block.isError)
        val blockId = block.json.getValue("id").jsonPrimitive.content
        assertEquals("Class", block.json.getValue("metaclass").jsonPrimitive.content)
        assertTrue("Block stereotype expected", block.json.getValue("stereotypes").jsonArray.any { it.jsonPrimitive.content == "Block" })

        val requirement = client.callTool("create_element", """{"type":"Class","ownerId":"$pkgId","name":"R1","stereotype":"Requirement"}""")
        assertFalse(requirement.text, requirement.isError)

        val updated = client.callTool("update_element", """{"id":"$blockId","name":"McpBlock2","documentation":"doc from MCP"}""")
        assertFalse(updated.text, updated.isError)
        assertEquals("McpBlock2", (initProject.getElementByID(blockId) as NamedElement).name)

        val detail = client.callTool("get_element", """{"id":"$blockId","includeAttributes":true}""")
        assertEquals("doc from MCP", detail.json.getValue("documentation").jsonPrimitive.content)
        assertTrue("attributes expected", detail.json.containsKey("attributes"))

        val badStereotype = client.callTool("create_element", """{"type":"Class","ownerId":"$pkgId","stereotype":"NoSuchStereotype"}""")
        assertTrue("unknown stereotype must fail", badStereotype.isError)
        val children = client.callTool("get_children", """{"id":"$pkgId"}""")
        assertEquals("the failed creation must have been rolled back", 2, children.json.getValue("total").jsonPrimitive.int)

        val deleted = client.callTool("delete_element", """{"id":"$pkgId"}""")
        assertFalse(deleted.text, deleted.isError)
        assertNull("package must be gone from the model", initProject.getElementByID(pkgId))
        assertNull("owned block must be gone too", initProject.getElementByID(blockId))
    }

    override fun verifyResults() {}
}

/** Requests without the configured bearer token are rejected; the right token passes. */
class T3_McpBearerToken : AMcpTestCase() {

    override fun initVariables() {
        name = "[MCP] bearer token"
        testCaseID = "T3_McpBearerToken"
        testPackageName = "2.Create a block in a single user action"
        setOracleNeeded(false)
    }

    override fun testAction() {
        val port = runner.url().substringAfterLast(':').substringBefore('/').toInt()
        runner.stop()
        runner.start(port, SECRET)
        assertTrue("server must restart with a token", runner.isRunning())
        try {
            val anonymous = McpTestClient(runner.url())
            assertEquals(401, anonymous.initialize().statusCode())

            val wrong = McpTestClient(runner.url(), "wrong-token")
            assertEquals(401, wrong.initialize().statusCode())

            val authenticated = McpTestClient(runner.url(), SECRET)
            assertEquals(200, authenticated.initialize().statusCode())
            assertTrue("get_status" in authenticated.listToolNames())
            assertEquals(
                "a session obtained with the token must not be usable without it",
                401,
                authenticated.post("""{"jsonrpc":"2.0","id":99,"method":"tools/list","params":{}}""", tokenOverride = null).statusCode(),
            )
        } finally {
            runner.stop()
            runner.start(port, "")
        }
        assertTrue("server must be back without a token", runner.isRunning())
    }

    override fun verifyResults() {}

    companion object {
        private const val SECRET = "functional-test-secret"
    }
}
