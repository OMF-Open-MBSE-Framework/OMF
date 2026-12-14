/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.utils.factory

import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.openapi.uml.ModelElementsManager
import com.nomagic.magicdraw.sysml.util.SysMLConstants
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Diagram
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Namespace

object SysMLDiagramFactory {

    fun list(): List<String> = SysMLConstants.SYSML_DIAGRAMS

    fun create(type: String, owner: Element, name: String?): Diagram {
        val diagramType = type.trim()
        if (!list().any { it.equals(diagramType, ignoreCase = true) }) {
            throw IllegalArgumentException(
                "Unknown SysML diagram type '$diagramType'. Use diagram.list for supported types."
            )
        }
        val resolvedType = list().first { it.equals(diagramType, ignoreCase = true) }
        val namespace = owner as? Namespace
            ?: throw IllegalArgumentException("Diagram owner must be a Namespace, got ${owner.javaClass.simpleName}")
        val diagram = ModelElementsManager.getInstance().createDiagram(resolvedType, namespace)
        if (!name.isNullOrBlank() && diagram is NamedElement) {
            diagram.name = name
        }
        open(diagram)
        return diagram
    }

    fun open(diagram: Diagram) {
        val project = Project.getProject(diagram)
            ?: throw IllegalStateException("Diagram is not attached to a project")
        val presentation = project.getDiagram(diagram)
            ?: throw IllegalStateException("No presentation for diagram ${diagram.humanName}")
        presentation.open()
    }
}
