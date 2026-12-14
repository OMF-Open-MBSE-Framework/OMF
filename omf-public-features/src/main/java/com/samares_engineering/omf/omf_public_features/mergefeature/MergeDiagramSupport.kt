/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.magicdraw.uml.symbols.DiagramPresentationElement
import com.nomagic.magicdraw.uml.symbols.PresentationElement
import com.nomagic.magicdraw.uml.symbols.shapes.PartView
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdinternalstructures.Connector
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.samares_engineering.omf.omf_core_framework.utils.utils.diagrams.InternalDiagramManagement

internal object MergeDiagramSupport {

    fun refreshAfterPortMerge(
        diagram: DiagramPresentationElement?,
        removedPorts: List<Port>,
        survivor: Port,
        refactoredConnectors: Collection<Connector>,
    ) {
        if (diagram == null) return
        val hostPart = findHostPartView(diagram, survivor) ?: return

        removedPorts.forEach { port ->
            InternalDiagramManagement.deleteRepresentationElement(port, diagram)
        }
        refactoredConnectors.forEach { connector ->
            InternalDiagramManagement.deleteRepresentationElement(connector, diagram)
        }

        val displayed = InternalDiagramManagement.refreshSinglePort(
            survivor,
            hostPart.element as Property,
            diagram.diagram,
        )
        displayed.addAll(InternalDiagramManagement.displayAllNestedPortRecursively(survivor, diagram))
        InternalDiagramManagement.displayPath(displayed)
    }

    private fun findHostPartView(diagram: DiagramPresentationElement, port: Port): PresentationElement? {
        val blockOwner = port.owner
        return diagram.presentationElements
            .filterIsInstance<PartView>()
            .firstOrNull { partView ->
                (partView.element as? Property)?.type == blockOwner
            }
    }
}
