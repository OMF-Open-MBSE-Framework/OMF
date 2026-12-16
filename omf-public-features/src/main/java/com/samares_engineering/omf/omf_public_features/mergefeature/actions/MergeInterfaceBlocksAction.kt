/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature.actions

import com.nomagic.ui.ProgressStatusRunner
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DeactivateListener
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DiagramAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile
import com.samares_engineering.omf.omf_public_features.mergefeature.InterfaceBlockMerger

@BrowserAction
@DiagramAction
@DeactivateListener
@MDAction(actionName = "Merge Interface Blocks", category = "OMF.Merge")
class MergeInterfaceBlocksAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean {
        if (selectedElements.size < 2) return false
        val owner = selectedElements.first().owner
        return owner != null &&
            selectedElements.all { it is Class && Profile._getSysml().interfaceBlock().`is`(it) } &&
            selectedElements.all { it.owner == owner }
    }

    override fun actionToPerform(selectedElements: List<Element>) {
        val blocks = selectedElements.map { it as Class }
        val project = OMFUtils.getProject() ?: return
        ProgressStatusRunner.runWithProgressStatus(
            { InterfaceBlockMerger.mergeSelection(project, blocks) },
            "Merging interface blocks",
            false,
            0,
        )
    }
}
