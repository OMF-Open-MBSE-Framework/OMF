/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils

object BlockMerger {

    fun merge(selectedBlocks: List<Class>): Class {
        require(selectedBlocks.size >= 2) { "At least two blocks are required to merge." }
        require(selectedBlocks.all { MergeSupport.isMergeableBlock(it) }) {
            "All selected classifiers must be blocks or block-derived types."
        }
        val target = selectedBlocks.first()
        val project = OMFUtils.getProject()
            ?: throw IllegalStateException("No open project")
        val sources = selectedBlocks.drop(1)

        val takenNames = target.ownedElement
            .mapNotNull { (it as? NamedElement)?.name }
            .toMutableSet()

        sources.forEach { source ->
            MergeSupport.retypeTypedBy(project, source, target)
            source.ownedElement.toList().forEach { owned ->
                MergeSupport.reparentWithUniqueName(owned, target, takenNames)
            }
            MergeSupport.removeElement(source)
        }
        return target
    }
}
