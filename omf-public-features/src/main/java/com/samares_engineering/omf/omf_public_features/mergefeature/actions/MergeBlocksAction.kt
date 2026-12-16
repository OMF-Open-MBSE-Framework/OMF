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
import com.samares_engineering.omf.omf_public_features.mergefeature.BlockMerger
import com.samares_engineering.omf.omf_public_features.mergefeature.MergeSupport

@BrowserAction
@DiagramAction
@DeactivateListener
@MDAction(actionName = "Merge Blocks", category = "OMF.Merge")
class MergeBlocksAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean {
        if (selectedElements.size < 2) return false
        val owner = selectedElements.first().owner
        return owner != null &&
            selectedElements.all { it is Class && MergeSupport.isMergeableBlock(it) } &&
            selectedElements.all { it.owner == owner }
    }

    override fun actionToPerform(selectedElements: List<Element>) {
        val blocks = selectedElements.map { it as Class }
        ProgressStatusRunner.runWithProgressStatus(
            { BlockMerger.merge(blocks) },
            "Merging blocks",
            false,
            0,
        )
    }
}
