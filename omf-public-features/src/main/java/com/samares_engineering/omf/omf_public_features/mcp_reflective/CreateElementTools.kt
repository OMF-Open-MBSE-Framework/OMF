/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import com.dassault_systemes.modeler.foundation.model.ModelElementWrapperParameters
import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.ui.LocationInTool
import com.nomagic.magicdraw.uml.ElementCreationRegistry
import com.nomagic.magicdraw.uml.ElementWrapper
import com.nomagic.magicdraw.uml.ElementWrappersCollector
import com.nomagic.magicdraw.uml.actions.NewElementAction
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import java.util.Locale

/** MagicDraw Create Element menu semantics for MCP (via [ElementWrapper], not [SysMLFactory]). */
internal object CreateElementTools {

    const val OPERATION_LIST = "list"
    const val OPERATION_CREATE = "create"

    private val headlessWrapperParameters =
        ModelElementWrapperParameters().setAllowUI(false)

    fun listCatalogToolNames(): List<String> {
        val project = OMFUtils.getProject()
        val names = linkedSetOf(OPERATION_LIST, OPERATION_CREATE)
        if (project != null) {
            defaultOwner(project)?.let { owner ->
                names.addAll(listTypeNames(owner))
            }
        }
        return names.toList()
    }

    fun listTypeNames(owner: Element): List<String> =
        creatableWrappers(owner)
            .map { displayName(it) }
            .distinct()
            .sorted()

    fun create(
        @Suppress("UNUSED_PARAMETER") feature: MCPFeature,
        typeName: String,
        owner: Element,
        explicitName: String?
    ): Element =
        McpSessionExecutor.execute("MCP:create:$typeName") {
            val project = requireProject()
            val wrapper = findWrapper(owner, typeName)
            val created = wrapper.createInstance(project, owner, headlessWrapperParameters)
                ?: throw IllegalStateException(
                    "Could not create '$typeName' under ${owner.humanName}"
                )
            ElementCreationRegistry.getInstance(project).register(created, LocationInTool.unknown)
            if (!explicitName.isNullOrBlank() && created is NamedElement) {
                created.setName(explicitName)
            }
            created
        }

    fun defaultOwner(project: Project): Element? =
        project.primaryModel as? Element

    private fun requireProject(): Project =
        OMFUtils.getProject() ?: throw IllegalStateException("No project is open")

    private fun creatableWrappers(owner: Element): List<ElementWrapper> =
        ElementWrappersCollector.collectElementWrappers(owner)
            .filter { it.canBeCreatedIn(owner, headlessWrapperParameters) }

    private fun findWrapper(owner: Element, typeName: String): ElementWrapper {
        val trimmed = typeName.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Type name must not be blank")
        }
        val matches = creatableWrappers(owner).filter { wrapperMatches(it, trimmed) }
        if (matches.isEmpty()) {
            val available = listTypeNames(owner).joinToString(", ")
            throw IllegalArgumentException(
                "Unknown creatable type '$typeName' for owner ${owner.humanName}. " +
                    "Available: $available"
            )
        }
        if (matches.size > 1) {
            throw IllegalArgumentException(
                "Ambiguous type '$typeName' for owner ${owner.humanName}; " +
                    "use create/list to disambiguate"
            )
        }
        return matches.first()
    }

    private fun wrapperMatches(wrapper: ElementWrapper, typeName: String): Boolean {
        val lower = typeName.lowercase(Locale.ROOT)
        val candidates = listOfNotNull(
            displayName(wrapper),
            wrapper.metatypeName,
            wrapper.elementClass?.simpleName,
            wrapper.createIdentifier(),
            NewElementAction.createID(wrapper)
        )
        return candidates.any { it.equals(typeName, ignoreCase = true) || it.lowercase(Locale.ROOT) == lower }
    }

    private fun displayName(wrapper: ElementWrapper): String =
        wrapper.name?.takeIf { it.isNotBlank() } ?: wrapper.metatypeName
}
