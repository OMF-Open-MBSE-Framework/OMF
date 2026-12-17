package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.nomagic.uml2.ext.jmi.helpers.CoreHelper
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.eclipse.emf.ecore.EAttribute
import org.eclipse.emf.ecore.EObject
import org.eclipse.emf.ecore.EReference

/**
 * Element -> JSON conventions shared by all tools.
 *
 * - `id` is the MagicDraw element id ([Element.getID]) and is the only handle an agent should keep.
 * - `summary` is cheap and used in lists; `detail` adds documentation and, on demand, raw EMF attributes.
 */
object ElementJson {
    const val DEFAULT_MAX_DOCUMENTATION = 2000

    fun summary(element: Element): JsonObject = buildJsonObject { putSummary(element) }

    fun detail(
        element: Element,
        includeAttributes: Boolean = false,
        maxDocumentation: Int = DEFAULT_MAX_DOCUMENTATION,
    ): JsonObject = buildJsonObject {
        putSummary(element)
        val documentation = CoreHelper.getComment(element) ?: ""
        val truncated = documentation.length > maxDocumentation
        put("documentation", if (truncated) documentation.substring(0, maxDocumentation) else documentation)
        put("documentationTruncated", truncated)
        if (includeAttributes) putJsonObject("attributes") { putAttributes(element) }
    }

    fun page(items: List<JsonObject>, total: Int, offset: Int, limit: Int): JsonObject = buildJsonObject {
        putJsonArray("items") { items.forEach { add(it) } }
        put("total", total)
        put("offset", offset)
        put("limit", limit)
        val next = offset + items.size
        if (next < total) put("nextOffset", next) else put("nextOffset", JsonNull)
    }

    fun nameOf(element: Element): String = (element as? NamedElement)?.name ?: ""

    private fun JsonObjectBuilder.putSummary(element: Element) {
        put("id", element.id)
        put("name", nameOf(element))
        put("metaclass", element.classType.simpleName)
        put("humanType", element.humanType)
        put("qualifiedName", (element as? NamedElement)?.qualifiedName ?: "")
        val owner = element.owner
        if (owner != null) put("ownerId", owner.id) else put("ownerId", JsonNull)
        putJsonArray("stereotypes") { element.appliedStereotype.forEach { add(it.name ?: "") } }
        put("editable", element.isEditable)
        put("ownedCount", element.ownedElement.size)
    }

    /** Raw EMF attributes plus single-valued references, for agents that need more than the summary. */
    private fun JsonObjectBuilder.putAttributes(element: Element) {
        val eObject = element as? EObject ?: return
        for (feature in eObject.eClass().eAllStructuralFeatures) {
            if (feature.isDerived) continue
            val value = runCatching { eObject.eGet(feature) }.getOrNull() ?: continue
            when {
                feature is EAttribute && !feature.isMany -> put(feature.name, value.toString())
                feature is EReference && !feature.isMany && value is Element ->
                    putJsonObject(feature.name) {
                        put("id", value.id)
                        put("name", nameOf(value))
                    }
            }
        }
    }
}
