/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal;

import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine.SimulationSignalEngine;

public interface SimulationSignalAction {
    boolean matches(SimulationSignalEvent event);

    void process(SimulationSignalEvent event);

    boolean isActivated();

    void setActivated(boolean activated);

    String getId();

    boolean isBlocking();

    void setSimulationSignalEngine(SimulationSignalEngine engine);

    SimulationSignalEngine getSimulationSignalEngine();
}
