/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.reverseitemflow.actions;

import com.nomagic.magicdraw.uml2.Elements;
import com.nomagic.uml2.ext.magicdraw.auxiliaryconstructs.mdinformationflows.InformationFlow;
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element;
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement;
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdinternalstructures.Connector;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DeactivateListener;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DiagramAction;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction;
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile;
import com.samares_engineering.omf.omf_public_features.reverseitemflow.RealizedItemFlowDiagramDisplay;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@DiagramAction
@BrowserAction
@DeactivateListener
@MDAction(actionName = "Reverse Item Flows", category = "")
public class ReverseItemFlowsAction extends ElementUIAction {

    @Override
    public boolean checkAvailability(List<Element> selectedElements) {
        if (selectedElements == null || selectedElements.isEmpty()) {
            return false;
        }
        return selectedElements.stream().allMatch(Connector.class::isInstance)
                && selectedElements.stream()
                .map(Connector.class::cast)
                .anyMatch(connector -> !realizedItemFlows(connector).isEmpty());
    }

    @Override
    public void executeDiagramAction(List<Element> selectedElements) {
        runModelThenDiagramRefresh(selectedElements);
    }

    @Override
    public void executeBrowserAction(List<Element> selectedElements) {
        runModelThenDiagramRefresh(selectedElements);
    }

    @Override
    public void executeMenuAction(List<Element> selectedElements) {
        runModelThenDiagramRefresh(selectedElements);
    }

    @Override
    public void actionToPerform(List<Element> selectedElements) {
        runModelThenDiagramRefresh(selectedElements);
    }

    private void runModelThenDiagramRefresh(List<Element> selectedElements) {
        List<Connector> connectors = selectedConnectors(selectedElements);
        Set<InformationFlow> reversedFlows = new LinkedHashSet<>();
        executeAUIActionWithinBarrier(() -> reverseItemFlows(connectors, reversedFlows));
        executeAUIActionWithinBarrier(() ->
                RealizedItemFlowDiagramDisplay.redisplayOnActiveDiagram(connectors, reversedFlows));
    }

    private static List<Connector> selectedConnectors(List<Element> selectedElements) {
        return selectedElements.stream()
                .filter(Connector.class::isInstance)
                .map(Connector.class::cast)
                .collect(Collectors.toList());
    }

    private void reverseItemFlows(List<Connector> connectors, Collection<InformationFlow> reversedFlows) {
        connectors.stream()
                .flatMap(connector -> realizedItemFlows(connector).stream())
                .distinct()
                .forEach(itemFlow -> {
                    reverse(itemFlow);
                    reversedFlows.add(itemFlow);
                });
    }

    private static List<InformationFlow> realizedItemFlows(Connector connector) {
        if (!connector.has_informationFlowOfRealizingConnector()) {
            return List.of();
        }
        return connector.get_informationFlowOfRealizingConnector().stream()
                .filter(Profile._getSysml().itemFlow()::is)
                .collect(Collectors.toList());
    }

    /**
     * Same approach as SysML's built-in "change information flow direction" solver:
     * swap client/supplier on the directed relationship so realizing connectors stay linked.
     */
    private void reverse(InformationFlow itemFlow) {
        if (itemFlow.hasSource() && itemFlow.hasTarget()) {
            Element formerTarget = itemFlow.getTarget().iterator().next();
            Element formerSource = itemFlow.getSource().iterator().next();
            Elements.setClientElement(itemFlow, formerTarget);
            Elements.setSupplierElement(itemFlow, formerSource);
            return;
        }
        reverseInformationEndsPreservingRealization(itemFlow);
    }

    /**
     * Fallback when source/target ends are empty but information ends are still populated
     * (legacy projects). Re-attach realizing connectors after swapping ends.
     */
    private static void reverseInformationEndsPreservingRealization(InformationFlow itemFlow) {
        Collection<Connector> realizingConnectors = new ArrayList<>(itemFlow.getRealizingConnector());
        Collection<NamedElement> sources = new ArrayList<>(itemFlow.getInformationSource());
        Collection<NamedElement> targets = new ArrayList<>(itemFlow.getInformationTarget());
        itemFlow.getInformationSource().clear();
        itemFlow.getInformationTarget().clear();
        itemFlow.getInformationSource().addAll(targets);
        itemFlow.getInformationTarget().addAll(sources);
        if (!realizingConnectors.isEmpty()) {
            itemFlow.getRealizingConnector().clear();
            itemFlow.getRealizingConnector().addAll(realizingConnectors);
        }
    }
}
