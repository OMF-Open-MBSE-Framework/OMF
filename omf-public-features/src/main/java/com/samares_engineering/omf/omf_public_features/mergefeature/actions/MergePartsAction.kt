/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature.actions

import com.nomagic.ui.ProgressStatusRunner
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DeactivateListener
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DiagramAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile
import com.samares_engineering.omf.omf_public_features.mergefeature.PartMerger

@BrowserAction
@DiagramAction
@DeactivateListener
@MDAction(actionName = "Merge Parts", category = "OMF.Merge")
class MergePartsAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean {
        if (selectedElements.size < 2) return false
        val owner = selectedElements.first().owner
        val blockOwner = owner != null && Profile._getSysml().block().`is`(owner)
        return blockOwner &&
            selectedElements.all { Profile._getSysmlAdditionalStereotypes().partProperty().`is`(it) } &&
            selectedElements.all { it.owner == owner } &&
            owner!!.ownedElement.containsAll(selectedElements)
    }

    override fun actionToPerform(selectedElements: List<Element>) {
        val parts = selectedElements.map { it as Property }
        ProgressStatusRunner.runWithProgressStatus(
            { PartMerger.merge(parts) },
            "Merging parts",
            false,
            0,
        )
    }
}
