/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.reverseitemflow;

import com.nomagic.magicdraw.commands.Command;
import com.nomagic.magicdraw.core.Project;
import com.nomagic.magicdraw.sysml.informationflows.managerdialog.actions.compartmentupdate.ShowConveyedInformationInCompartmentsCommand;
import com.nomagic.magicdraw.uml.symbols.DiagramPresentationElement;
import com.nomagic.magicdraw.uml.symbols.PresentationElement;
import com.nomagic.magicdraw.uml.symbols.paths.ConnectorView;
import com.nomagic.uml2.ext.magicdraw.auxiliaryconstructs.mdinformationflows.InformationFlow;
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdinternalstructures.Connector;
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Re-shows realized item flows on connector symbols (second editing session), mirroring SysML's
 * {@code ShowConveyedInformationInCompartmentsCommand} path.
 */
public final class RealizedItemFlowDiagramDisplay {

    private RealizedItemFlowDiagramDisplay() {
    }

    public static void redisplayOnActiveDiagram(Collection<Connector> connectors, Collection<InformationFlow> itemFlows) {
        Project project = OMFUtils.getProject();
        if (project == null || connectors == null || connectors.isEmpty() || itemFlows == null || itemFlows.isEmpty()) {
            return;
        }
        DiagramPresentationElement diagram = project.getActiveDiagram();
        if (diagram == null) {
            return;
        }

        List<Command> commands = new ArrayList<>();
        Set<PresentationElement> connectorViews = new LinkedHashSet<>();
        for (Connector connector : connectors) {
            PresentationElement connectorView = diagram.findPresentationElement(connector, ConnectorView.class);
            if (connectorView == null) {
                continue;
            }
            connectorViews.add(connectorView);
            for (InformationFlow itemFlow : itemFlows) {
                if (!itemFlow.getRealizingConnector().contains(connector)) {
                    continue;
                }
                commands.add(new ShowConveyedInformationInCompartmentsCommand(connectorView, itemFlow));
            }
        }
        for (Command command : commands) {
            command.execute();
        }
        connectorViews.forEach(PresentationElement::updateLater);
    }
}
