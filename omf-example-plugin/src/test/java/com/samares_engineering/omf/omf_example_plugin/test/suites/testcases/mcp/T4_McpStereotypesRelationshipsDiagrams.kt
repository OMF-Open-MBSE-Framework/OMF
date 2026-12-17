package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp

import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Diagram
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.util.Base64

/** Stereotype/tag, relationship, diagram, move, clone and redo tools, checked against the live model. */
class T4_McpStereotypesRelationshipsDiagrams : AMcpTestCase() {

    override fun initVariables() {
        name = "[MCP] stereotypes, tags, relationships, diagrams, move/clone"
        testCaseID = "T4_McpStereotypesRelationshipsDiagrams"
        testPackageName = "2.Create a block in a single user action"
        setOracleNeeded(false)
    }

    override fun testAction() {
        handshake()
        val owner = findTestPackage()
        val pkgId = create("""{"type":"Package","ownerId":"${owner.id}","name":"MCP T4"}""")
        val blockId = create("""{"type":"Block","ownerId":"$pkgId","name":"B1"}""")
        val reqId = create("""{"type":"Class","ownerId":"$pkgId","name":"R1","stereotype":"Requirement"}""")

        // --- stereotypes and tags
        val profiles = client.callTool("list_profiles")
        assertFalse(profiles.text, profiles.isError)
        assertTrue("SysML profile expected", profiles.json.getValue("items").jsonArray.any { it.jsonObject.getValue("name").jsonPrimitive.content == "SysML" })

        val stereotypes = client.callTool("list_stereotypes", """{"profile":"SysML","name":"requirement"}""")
        val requirement = stereotypes.json.getValue("items").jsonArray.map { it.jsonObject }
            .first { it.getValue("name").jsonPrimitive.content == "Requirement" }
        val tagNames = requirement.getValue("tags").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        assertTrue("Requirement must expose Id and Text tags, got $tagNames", "Id" in tagNames && "Text" in tagNames)

        val setId = client.callTool("set_tag_value", """{"id":"$reqId","stereotype":"Requirement","tag":"Id","value":"REQ-42"}""")
        assertFalse(setId.text, setId.isError)
        val reqElement = element(reqId)
        val reqStereotype = reqElement.appliedStereotype.first { it.name == "Requirement" }
        assertEquals(listOf("REQ-42"), StereotypesHelper.getStereotypePropertyValueAsString(reqElement, reqStereotype, "Id"))

        val tags = client.callTool("get_tag_values", """{"id":"$reqId","stereotype":"Requirement"}""")
        val idTag = tags.json.getValue("stereotypes").jsonArray.first().jsonObject.getValue("tags").jsonArray.map { it.jsonObject }
            .first { it.getValue("name").jsonPrimitive.content == "Id" }
        assertEquals("REQ-42", idTag.getValue("values").jsonArray.first().jsonPrimitive.content)

        val applied = client.callTool("apply_stereotype", """{"id":"$blockId","stereotype":"Requirement"}""")
        assertFalse(applied.text, applied.isError)
        assertTrue(element(blockId).appliedStereotype.any { it.name == "Requirement" })
        val removed = client.callTool("remove_stereotype", """{"id":"$blockId","stereotype":"Requirement"}""")
        assertFalse(removed.text, removed.isError)
        assertFalse(element(blockId).appliedStereotype.any { it.name == "Requirement" })

        val badApply = client.callTool("apply_stereotype", """{"id":"$pkgId","stereotype":"Block"}""")
        assertTrue("Block cannot be applied to a Package", badApply.isError)

        // --- relationships
        val satisfy = client.callTool("create_relationship", """{"type":"Satisfy","sourceId":"$blockId","targetId":"$reqId"}""")
        assertFalse(satisfy.text, satisfy.isError)
        val satisfyId = satisfy.json.getValue("id").jsonPrimitive.content
        assertEquals("Abstraction", satisfy.json.getValue("metaclass").jsonPrimitive.content)
        assertTrue(satisfy.json.getValue("stereotypes").jsonArray.any { it.jsonPrimitive.content == "Satisfy" })
        assertEquals(blockId, satisfy.json.getValue("source").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content)
        assertEquals(reqId, satisfy.json.getValue("target").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content)

        val outgoing = client.callTool("get_relationships", """{"id":"$blockId","direction":"outgoing"}""")
        assertEquals(1, outgoing.json.getValue("count").jsonPrimitive.int)
        val incoming = client.callTool("get_relationships", """{"id":"$reqId","direction":"incoming"}""")
        assertEquals(satisfyId, incoming.json.getValue("items").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content)

        val block2Id = create("""{"type":"Block","ownerId":"$pkgId","name":"B2"}""")
        val generalization = client.callTool("create_relationship", """{"type":"Generalization","sourceId":"$block2Id","targetId":"$blockId"}""")
        assertFalse(generalization.text, generalization.isError)
        assertEquals(block2Id, element(generalization.json.getValue("id").jsonPrimitive.content).owner?.id)

        val badType = client.callTool("create_relationship", """{"type":"Teleport","sourceId":"$blockId","targetId":"$reqId"}""")
        assertTrue(badType.isError)

        // --- diagrams
        val created = client.callTool("create_diagram", """{"type":"SysML Block Definition Diagram","ownerId":"$pkgId","name":"T4 bdd"}""")
        assertFalse(created.text, created.isError)
        val diagramId = created.json.getValue("id").jsonPrimitive.content
        assertTrue(element(diagramId) is Diagram)
        assertEquals("T4 bdd", (element(diagramId) as NamedElement).name)

        val listed = client.callTool("list_diagrams", """{"scopeId":"$pkgId"}""")
        assertEquals(1, listed.json.getValue("count").jsonPrimitive.int)

        val added = client.callTool("add_to_diagram", """{"diagramId":"$diagramId","elementIds":["$blockId","$reqId","$satisfyId"],"layout":true}""")
        assertFalse(added.text, added.isError)
        assertEquals(3, added.json.getValue("added").jsonArray.size)
        val again = client.callTool("add_to_diagram", """{"diagramId":"$diagramId","elementIds":["$blockId"]}""")
        assertEquals(1, again.json.getValue("skipped").jsonArray.size)

        val details = client.callTool("get_diagram", """{"id":"$diagramId"}""")
        val symbols = details.json.getValue("symbols").jsonArray.map { it.jsonObject }
        assertTrue("path for the satisfy link expected", symbols.any { it.getValue("elementId").jsonPrimitive.content == satisfyId && it.getValue("kind").jsonPrimitive.content == "path" })

        val image = client.callTool("export_diagram_image", """{"id":"$diagramId","maxWidth":400}""")
        assertFalse(image.text, image.isError)
        assertNotNull("image content expected", image.imageBase64)
        val png = Base64.getDecoder().decode(image.imageBase64)
        assertEquals("PNG signature", 0x89.toByte(), png[0])
        assertTrue(image.json.getValue("width").jsonPrimitive.int in 1..400)

        // --- move, clone, redo
        val movePkgId = create("""{"type":"Package","ownerId":"$pkgId","name":"moved here"}""")
        val moved = client.callTool("move_element", """{"id":"$block2Id","newOwnerId":"$movePkgId"}""")
        assertFalse(moved.text, moved.isError)
        assertEquals(movePkgId, element(block2Id).owner?.id)
        assertTrue(client.callTool("move_element", """{"id":"$pkgId","newOwnerId":"$movePkgId"}""").isError)

        val clone = client.callTool("clone_element", """{"id":"$blockId"}""")
        assertFalse(clone.text, clone.isError)
        val cloneId = clone.json.getValue("copy").jsonObject.getValue("id").jsonPrimitive.content
        assertTrue(cloneId != blockId)
        assertEquals(pkgId, element(cloneId).owner?.id)
        assertTrue(element(cloneId).appliedStereotype.any { it.name == "Block" })

        assertFalse(client.callTool("undo").isError)
        assertNull("clone must be undone", initProject.getElementByID(cloneId))
        assertFalse(client.callTool("redo").isError)
        assertNotNull("clone must be back after redo", initProject.getElementByID(cloneId))

        val deleted = client.callTool("delete_element", """{"id":"$pkgId"}""")
        assertFalse(deleted.text, deleted.isError)
        assertNull(initProject.getElementByID(pkgId))
    }

    override fun verifyResults() {}

    private fun create(arguments: String): String {
        val result = client.callTool("create_element", arguments)
        assertFalse(result.text, result.isError)
        return result.json.getValue("id").jsonPrimitive.content
    }

    private fun element(id: String): Element = initProject.getElementByID(id) as Element
}
