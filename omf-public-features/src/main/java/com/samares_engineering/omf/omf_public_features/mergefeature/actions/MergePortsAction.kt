/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature.actions

import com.nomagic.magicdraw.uml2.Connectors
import com.nomagic.ui.ProgressStatusRunner
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DeactivateListener
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DiagramAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile
import com.samares_engineering.omf.omf_public_features.mergefeature.MergeDiagramSupport
import com.samares_engineering.omf.omf_public_features.mergefeature.PortMerger

@BrowserAction
@DiagramAction
@DeactivateListener
@MDAction(actionName = "Merge Ports", category = "OMF.Merge")
class MergePortsAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean {
        if (selectedElements.size < 2) return false
        val owner = selectedElements.first().owner
        val blockOwner = owner != null && Profile._getSysml().block().`is`(owner)
        return blockOwner &&
            selectedElements.all { it is Port } &&
            selectedElements.all { it.owner == owner } &&
            owner!!.ownedElement.containsAll(selectedElements)
    }

    override fun actionToPerform(selectedElements: List<Element>) {
        val ports = selectedElements.map { it as Port }
        ProgressStatusRunner.runWithProgressStatus(
            {
                val result = PortMerger.merge(ports)
                val connectors = ports.flatMap { Connectors.collectConnectors(it) }.distinct()
                MergeDiagramSupport.refreshAfterPortMerge(
                    OMFUtils.getActiveDiagram(),
                    result.removedPorts,
                    result.survivor,
                    connectors,
                )
            },
            "Merging ports",
            false,
            0,
        )
    }
}
