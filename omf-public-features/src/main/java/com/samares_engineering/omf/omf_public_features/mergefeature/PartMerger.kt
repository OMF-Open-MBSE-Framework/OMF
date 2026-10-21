/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property

object PartMerger {

    fun merge(selectedParts: List<Property>): Property {
        require(selectedParts.size >= 2) { "At least two parts are required to merge." }
        val survivor = selectedParts.first()
        val duplicates = selectedParts.drop(1)

        val blockTypes = selectedParts.mapNotNull { it.type as? Class }
            .filter { MergeSupport.isMergeableBlock(it) }
        if (blockTypes.size >= 2) {
            val mergedBlock = BlockMerger.merge(blockTypes)
            selectedParts.forEach { it.type = mergedBlock }
        }

        duplicates.forEach { part ->
            MergeSupport.rewirePartConnectors(part, survivor)
            MergeSupport.removeElement(part)
        }
        return survivor
    }
}
