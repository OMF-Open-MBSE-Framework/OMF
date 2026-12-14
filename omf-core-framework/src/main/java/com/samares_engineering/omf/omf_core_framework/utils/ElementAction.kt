/*******************************************************************************
 * @copyright Copyright (c) 2022-2023 Samares-Engineering
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès, Clément Mezerette, Hugo Stinson
 * @since 0.0.0
 */
package com.samares_engineering.omf.omf_core_framework.utils

import com.nomagic.magicdraw.ui.dialogs.specifications.SpecificationDialogManager
import com.nomagic.magicdraw.uml.actions.SelectInContainmentTreeAction
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element

class ElementAction(var element: Element?) {
    fun selectInBrowser() {
        val target = element ?: return
        SelectInContainmentTreeAction.selectInBrowser(target)
    }

    /**
     * MagicDraw's containment tree is lazy. A detached [com.nomagic.magicdraw.ui.browser.Node]
     * is registered in the browser map and its path is not a row, so [setSelectedNodes] clears
     * the highlight. [SelectInContainmentTreeAction] unlocks the tree and selects the real path.
     * Call this outside a UML session: a session keeps node updates locked, so the last parent
     * (the one that must open to show the target) stays collapsed until a later call.
     */
    fun selectManyInBrowser(elements: List<Element>) {
        if (elements.isEmpty()) return
        SelectInContainmentTreeAction.selectInBrowser(elements)
    }

    fun openSpecification() {
        if (element == null) return
        SpecificationDialogManager.getManager().editSpecification(element)
    }
}
