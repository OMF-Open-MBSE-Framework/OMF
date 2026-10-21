/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.utils.utils.diagrams

import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.openapi.uml.PresentationElementsManager
import com.nomagic.magicdraw.sysml.util.SysMLConstants
import com.nomagic.magicdraw.uml.symbols.DiagramPresentationElement
import com.nomagic.magicdraw.uml.symbols.PresentationElement
import com.nomagic.magicdraw.uml.symbols.shapes.DiagramFrameView
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Diagram
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Relationship
import com.nomagic.uml2.ext.magicdraw.statemachines.mdbehaviorstatemachines.Pseudostate
import com.nomagic.uml2.ext.magicdraw.statemachines.mdbehaviorstatemachines.State
import com.nomagic.uml2.ext.magicdraw.statemachines.mdbehaviorstatemachines.StateMachine
import com.samares_engineering.omf.omf_core_framework.utils.factory.SysMLDiagramFactory
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile

/**
 * Displays diagram symbols and relationship paths.
 * Quick layout is [layout], and must run after the MagicDraw session that created those symbols
 * has closed. Inside the same session, layout runs on shapes only and the paths appear afterwards.
 */
object DiagramPresenter {

    fun display(diagram: Diagram): Map<String, Any?> {
        val project = Project.getProject(diagram)
            ?: throw IllegalStateException("Diagram is not attached to a project")
        val diagramPe = project.getDiagram(diagram)
            ?: throw IllegalStateException("No presentation for diagram ${diagram.humanName}")
        val layout = LayoutManager(diagramPe)
        val type = diagramPe.diagramType?.type
        when (type) {
            SysMLConstants.SYSML_INTERNAL_BLOCK_DIAGRAM -> presentInternalBlock(diagram, layout)
            SysMLConstants.SYSML_STATE_MACHINE_DIAGRAM -> presentStateMachine(diagram, diagramPe, layout)
            else -> throw IllegalArgumentException(
                "diagram.present supports SysML Internal Block Diagram and SysML State Machine Diagram, got $type"
            )
        }
        val displayed = layout.allDisplayedElements.mapNotNull { it }
        if (displayed.isNotEmpty()) {
            layout.displayAllPaths(displayed)
        }
        return linkedMapOf(
            "diagramId" to diagram.getID(),
            "diagramName" to diagram.humanName,
            "diagramType" to type,
            "displayed" to displayed.size
        )
    }

    fun layout(diagram: Diagram): Boolean {
        SysMLDiagramFactory.open(diagram)
        val project = Project.getProject(diagram)
            ?: throw IllegalStateException("Diagram is not attached to a project")
        val diagramPe = project.getDiagram(diagram)
            ?: throw IllegalStateException("No presentation for diagram ${diagram.humanName}")
        LayoutManager(diagramPe).applyQuickLayout()
        return true
    }

    private fun presentInternalBlock(diagram: Diagram, layout: LayoutManager) {
        val block = diagram.owner as? Class
            ?: throw IllegalArgumentException(
                "IBD owner must be a block, got ${diagram.owner?.javaClass?.simpleName}"
            )
        val partStereotype = Profile._getSysmlAdditionalStereotypes().partProperty()
        for (property in block.ownedAttribute) {
            if (!partStereotype.`is`(property)) continue
            layout.refreshPart(property)
            val type = property.type
            if (type is Class) {
                layout.refreshAllPorts(type, property)
            }
        }
        layout.refreshAllPorts(block, null)
    }

    private fun presentStateMachine(
        diagram: Diagram,
        diagramPe: DiagramPresentationElement,
        layout: LayoutManager
    ) {
        val stateMachine = diagram.owner as? StateMachine
            ?: throw IllegalArgumentException(
                "State machine diagram owner must be a StateMachine, got ${diagram.owner?.javaClass?.simpleName}"
            )
        val frame = diagramPe.findPresentationElement(diagram, DiagramFrameView::class.java) ?: diagramPe
        for (region in stateMachine.region) {
            for (element in region.ownedElement) {
                if (element is Relationship) continue
                if (element !is State && element !is Pseudostate) continue
                rememberShape(element, frame, diagramPe, layout)
            }
        }
    }

    private fun rememberShape(
        element: Element,
        parent: PresentationElement,
        diagramPe: DiagramPresentationElement,
        layout: LayoutManager
    ) {
        val existing = diagramPe.findPresentationElement(element, PresentationElement::class.java)
        if (existing != null) {
            layout.allDisplayedElements.add(existing)
            return
        }
        val created = PresentationElementsManager.getInstance().createShapeElement(element, parent)
        layout.allDisplayedElements.add(created)
    }
}
