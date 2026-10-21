/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

/**
 * Stéréotypes de Class considérés comme des blocs fusionnables en plus de SysML Block /
 * ConstraintBlock (dérivés inclus via [com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper]).
 */
object MergeBlocksConfig {
    var additionalBlockStereotypeNames: MutableList<String> = mutableListOf(
        "Logical Component",
        "Physical Component",
    )
}
