package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.magicdraw.copypaste.CopyPasting
import com.nomagic.uml2.ext.jmi.helpers.CoreHelper
import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.samares_engineering.omf.omf_core_framework.errors.cancelsession.UndoManager
import com.samares_engineering.omf.omf_core_framework.factory.SysMLFactory
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Write tools. Each runs in its own MagicDraw session (see McpToolSupport.modelTool with write = true). */
object ElementEditTools {

    fun register(server: Server) {
        server.modelTool(
            name = "create_element",
            description = "Create an element under an owner. type: Block, InterfaceBlock, ConstraintBlock, Package, " +
                "Class, PartProperty, ValueProperty, ProxyPort, Activity, Signal, or any UML metaclass name " +
                "(e.g. Comment, Dependency). Optional name and stereotype (by name). Returns the new element summary.",
            schema = toolSchema {
                string("type", "Element type to create (see description)", required = true)
                string("ownerId", "Id of the owner element (package, block...)", required = true)
                string("name", "Name of the new element")
                string("stereotype", "Name of a stereotype to apply after creation")
            },
            write = true,
        ) { args ->
            val type = args.requiredString("type")
            val owner = McpModel.requireElement(args.requiredString("ownerId"))
            McpModel.ensureEditable(owner, "owner")
            val created = createElement(type, owner, args.optionalString("name"))
            args.optionalString("stereotype")?.let { StereotypesHelper.addStereotype(created, McpModel.findStereotype(it)) }
            ElementJson.summary(created)
        }

        server.modelTool(
            name = "update_element",
            description = "Rename an element and/or set its documentation. Returns the updated summary.",
            schema = toolSchema {
                string("id", "Id of the element to update", required = true)
                string("name", "New name (NamedElements only)")
                string("documentation", "New documentation text (replaces the existing one)")
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            McpModel.ensureEditable(element)
            val name = args.optionalString("name")
            val documentation = args.optionalString("documentation")
            if (name == null && documentation == null) throw McpToolException("Provide name and/or documentation.")
            if (name != null) {
                val named = element as? NamedElement ?: throw McpToolException("Element ${element.id} is not a NamedElement and cannot be renamed.")
                named.name = name
            }
            if (documentation != null) CoreHelper.setComment(element, documentation)
            ElementJson.summary(element)
        }

        server.modelTool(
            name = "move_element",
            description = "Move an element (with everything it owns) under a new owner. Fails when the target cannot " +
                "own this kind of element, or when either side is read-only or locked.",
            schema = toolSchema {
                string("id", "Id of the element to move", required = true)
                string("newOwnerId", "Id of the new owner", required = true)
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            val newOwner = McpModel.requireElement(args.requiredString("newOwnerId"))
            McpModel.ensureEditable(element)
            McpModel.ensureEditable(newOwner, "new owner")
            if (newOwner === element || isOwnedBy(newOwner, element)) {
                throw McpToolException("Cannot move an element into itself or into one of its owned elements.")
            }
            if (element.owner === newOwner) throw McpToolException("The element is already owned by ${newOwner.id}.")
            element.owner = newOwner
            if (element.owner !== newOwner) {
                throw McpToolException("MagicDraw refused to move '${ElementJson.nameOf(element)}' under '${ElementJson.nameOf(newOwner)}'.")
            }
            ElementJson.summary(element)
        }

        server.modelTool(
            name = "clone_element",
            description = "Deep copy an element (and everything it owns) into an owner (default: the same owner as " +
                "the original). Uses MagicDraw copy/paste, so references between copied elements are redirected to " +
                "the copies. Returns the summary of the copy.",
            schema = toolSchema {
                string("id", "Id of the element to copy", required = true)
                string("ownerId", "Id of the owner of the copy (default: owner of the original)")
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            val owner = args.optionalString("ownerId")?.let(McpModel::requireElement)
                ?: element.owner
                ?: throw McpToolException("The root model cannot be copied.")
            McpModel.ensureEditable(owner, "owner")
            val copies = CopyPasting.copyPasteElements(listOf(element), owner)
                .filterIsInstance<Element>()
            val copy = copies.firstOrNull { it.classType == element.classType && it.owner === owner }
                ?: copies.firstOrNull()
                ?: throw McpToolException("MagicDraw did not produce a copy of '${ElementJson.nameOf(element)}'.")
            buildJsonObject {
                put("originalId", element.id)
                put("copy", ElementJson.summary(copy))
                put("copiedCount", copies.size)
            }
        }

        server.modelTool(
            name = "delete_element",
            description = "Delete an element (and everything it owns) from the model. Undoable with undo.",
            schema = toolSchema { string("id", "Id of the element to delete", required = true) },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            McpModel.ensureEditable(element)
            val name = ElementJson.nameOf(element)
            val id = element.id
            SysMLFactory.getInstance().removeElement(element)
            buildJsonObject {
                put("deleted", true)
                put("id", id)
                put("name", name)
            }
        }

        server.modelTool(
            name = "undo",
            description = "Undo the last MagicDraw session of the active project. The last session may be a user " +
                "edit rather than one of your tool calls: tell the user before using it.",
        ) {
            UndoManager.undo(McpModel.requireProject())
            buildJsonObject { put("ok", true) }
        }

        server.modelTool(
            name = "redo",
            description = "Redo the last undone MagicDraw session of the active project.",
        ) {
            val project = McpModel.requireProject()
            if (project.commandHistory.commandForRedo == null) throw McpToolException("Nothing to redo.")
            UndoManager.redo(project)
            buildJsonObject { put("ok", true) }
        }
    }

    private fun isOwnedBy(element: Element, ancestor: Element): Boolean {
        var owner = element.owner
        while (owner != null) {
            if (owner === ancestor) return true
            owner = owner.owner
        }
        return false
    }

    private fun createElement(type: String, owner: Element, name: String?): Element {
        val factory = SysMLFactory.getInstance()
        val created: Element = when (type.lowercase()) {
            "block" -> factory.createBlock(owner)
            "interfaceblock" -> factory.createInterfaceBlock(owner)
            "constraintblock" -> factory.createConstraintBlock(owner)
            "package" -> factory.createPackage(owner)
            "class" -> factory.createClass(owner)
            "partproperty" -> factory.createPartProperty(owner)
            "valueproperty" -> factory.createValueProperty(owner)
            "proxyport" -> factory.createProxyPort(owner)
            "activity" -> factory.createActivity(owner)
            "signal" -> factory.createSignal(owner)
            else -> createByMetaclass(type, owner)
        }
        if (name != null) {
            (created as? NamedElement)?.name = name
        }
        return created
    }

    internal fun createByMetaclass(metaclass: String, owner: Element?): Element {
        val elementsFactory = McpModel.requireProject().elementsFactory
        val method = runCatching { elementsFactory.javaClass.getMethod("create${metaclass}Instance") }.getOrNull()
            ?: throw McpToolException(
                "Unknown element type '$metaclass'. Use Block, Package, Class, PartProperty... or a UML metaclass name."
            )
        val element = method.invoke(elementsFactory) as? Element
            ?: throw McpToolException("Factory did not return an element for '$metaclass'.")
        if (owner != null) element.owner = owner
        return element
    }
}
